package com.example.castplayer.server

import android.content.Context
import android.net.Uri
import com.example.castplayer.player.PlayerController
import com.example.castplayer.util.ByteRangeResult
import com.example.castplayer.util.MediaUtils
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoWSD
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.BindException
import java.util.concurrent.CopyOnWriteArrayList

interface CastMediaController {
    val isPlaying: StateFlow<Boolean>
    val currentTime: StateFlow<Long>
    val duration: StateFlow<Long>
    val playbackRate: StateFlow<Float>

    fun play()
    fun pause()
    fun seekTo(timeMs: Long)
    fun setPlaybackRate(rate: Float)
}

class PlayerControllerCastAdapter(
    private val playerController: PlayerController
) : CastMediaController {
    override val isPlaying: StateFlow<Boolean> = playerController.isPlaying
    override val currentTime: StateFlow<Long> = playerController.currentTime
    override val duration: StateFlow<Long> = playerController.duration
    override val playbackRate: StateFlow<Float> = playerController.playbackRate

    override fun play() = playerController.play()
    override fun pause() = playerController.pause()
    override fun seekTo(timeMs: Long) = playerController.seekTo(timeMs)
    override fun setPlaybackRate(rate: Float) = playerController.setPlaybackRate(rate)
}

class CastServer(
    private val streamSource: StreamSource,
    private val controller: CastMediaController,
    private val browserTranscoder: BrowserHlsTranscoder?,
    port: Int = 8080,
    initialSubtitleVtt: String? = null
) : NanoWSD(port) {

    constructor(
        videoFile: File,
        controller: PlayerController,
        port: Int = 8080
    ) : this(
        streamSource = FileStreamSource(videoFile),
        controller = PlayerControllerCastAdapter(controller),
        browserTranscoder = null,
        port = port
    )

    private val sockets = CopyOnWriteArrayList<CastWebSocket>()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val broadcastLock = Any()

    @Volatile
    private var subtitleVtt: String? = initialSubtitleVtt

    @Volatile
    private var lastBroadcastTimeMs: Long = -1L

    @Volatile
    private var lastBroadcastTimestamp: Long = 0L

    private val _connectedClients = MutableStateFlow(0)
    val connectedClients: StateFlow<Int> = _connectedClients.asStateFlow()

    init {
        if (!streamSource.isBrowserCompatible) {
            // Start before the browser asks for the manifest. This keeps the
            // HLS timeline continuous and avoids a first-request seek tearing
            // down LibVLC's live output.
            browserTranscoder?.start()
        }
        scope.launch {
            controller.isPlaying.collect {
                broadcastState(forceSync = true)
            }
        }
        scope.launch {
            controller.duration.collect {
                broadcastState(forceSync = false)
            }
        }
        scope.launch {
            controller.playbackRate.collect {
                broadcastState(forceSync = false)
            }
        }
        scope.launch {
            controller.currentTime.collect { timeMs ->
                val now = System.currentTimeMillis()
                val jumped = kotlin.math.abs(timeMs - lastBroadcastTimeMs) > 1500L
                val intervalElapsed = (now - lastBroadcastTimestamp) >= 950L
                if (jumped || intervalElapsed) {
                    broadcastState(forceSync = jumped)
                }
            }
        }
    }

    fun updateSubtitleVtt(vttContent: String?) {
        subtitleVtt = vttContent
        broadcastState(forceSync = false)
    }

    override fun openWebSocket(handshake: IHTTPSession): WebSocket {
        return CastWebSocket(handshake)
    }

    override fun serve(session: IHTTPSession): Response {
        if (isWebsocketRequested(session)) {
            return super.serve(session)
        }

        val uri = session.uri
        return when (uri) {
            "/" -> newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", CastHtml.page)
            "/video" -> serveVideo(session)
            "/browser/playlist.m3u8" -> serveBrowserPlaylist()
            "/subtitle" -> serveSubtitle()
            "/api/info" -> serveInfo()
            "/api/state" -> serveState()
            else -> if (uri.startsWith("/browser/segment-") && uri.endsWith(".ts")) {
                serveBrowserSegment(uri)
            } else {
                newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not Found")
            }
        }
    }

    fun currentPlaybackState(forceSync: Boolean = false): CastPlaybackState {
        return CastPlaybackState(
            playing = controller.isPlaying.value,
            timeMs = controller.currentTime.value,
            durationMs = controller.duration.value,
            rate = controller.playbackRate.value,
            title = streamSource.title,
            mimeType = streamSource.mimeType,
            hasSubtitle = !subtitleVtt.isNullOrBlank(),
            connectedClients = sockets.size,
            forceSync = forceSync,
            browserCompatible = streamSource.isBrowserCompatible,
            streamUrl = streamSource.remoteUrl ?: "/video"
        )
    }

    fun broadcastState(forceSync: Boolean = false) {
        val state = currentPlaybackState(forceSync = forceSync)
        lastBroadcastTimeMs = state.timeMs
        lastBroadcastTimestamp = System.currentTimeMillis()

        if (sockets.isEmpty()) return
        val json = state.toJson()

        synchronized(broadcastLock) {
            for (socket in sockets) {
                try {
                    if (socket.isOpen) {
                        socket.send(json)
                    }
                } catch (_: Exception) {
                    sockets.remove(socket)
                    _connectedClients.value = sockets.size
                }
            }
        }
    }

    fun stopServer() {
        browserTranscoder?.release()
        scope.cancel()
        for (socket in sockets) {
            try {
                socket.close(WebSocketFrame.CloseCode.GoingAway, "Server stopped", false)
            } catch (_: Exception) {
            }
        }
        sockets.clear()
        _connectedClients.value = 0
        stop()
    }

    private fun serveInfo(): Response {
        val safeTitle = MediaUtils.escapeJson(streamSource.title)
        val safeMime = MediaUtils.escapeJson(streamSource.mimeType)
        val safeUrl = MediaUtils.escapeJson(streamSource.remoteUrl ?: "/video")
        val browserUrl = if (!streamSource.isBrowserCompatible && browserTranscoder != null) "/browser/playlist.m3u8" else streamSource.remoteUrl ?: "/video"
        val safeBrowserUrl = MediaUtils.escapeJson(browserUrl)
        val json = """
            {"title":"$safeTitle","mimeType":"$safeMime","sizeBytes":${streamSource.lengthBytes},"durationMs":${controller.duration.value},"hasSubtitle":${!subtitleVtt.isNullOrBlank()},"browserCompatible":${streamSource.isBrowserCompatible},"streamUrl":"$safeUrl","browserStreamUrl":"$safeBrowserUrl"}
        """.trimIndent()
        return newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", json).apply {
            addHeader("Access-Control-Allow-Origin", "*")
            addHeader("Cache-Control", "no-store")
        }
    }

    private fun serveBrowserPlaylist(): Response {
        val transcoder = browserTranscoder ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Browser transcoding unavailable")
        transcoder.start()
        val deadline = System.currentTimeMillis() + 15_000L
        while ((!transcoder.playlist.isFile || transcoder.playlist.length() == 0L) && transcoder.failure == null && System.currentTimeMillis() < deadline) {
            try { Thread.sleep(100) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); break }
        }
        if (!transcoder.playlist.isFile) {
            val message = transcoder.failure ?: "Transcoder is starting; retry shortly."
            return newFixedLengthResponse(Response.Status.SERVICE_UNAVAILABLE, "text/plain; charset=utf-8", message)
        }
        return newFixedLengthResponse(
            Response.Status.OK, "application/vnd.apple.mpegurl",
            java.io.FileInputStream(transcoder.playlist), transcoder.playlist.length()
        ).apply {
            addHeader("Access-Control-Allow-Origin", "*")
            addHeader("Cache-Control", "no-cache, no-store")
        }
    }

    private fun serveBrowserSegment(uri: String): Response {
        val transcoder = browserTranscoder ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Browser transcoding unavailable")
        val name = uri.substringAfterLast('/')
        if (!name.matches(Regex("segment-[0-9]{8}\\.ts"))) return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Invalid segment")
        val file = java.io.File(transcoder.playlist.parentFile, name)
        if (!file.isFile) return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Segment is not ready")
        return newFixedLengthResponse(Response.Status.OK, "video/mp2t", java.io.FileInputStream(file), file.length()).apply {
            addHeader("Access-Control-Allow-Origin", "*")
            addHeader("Cache-Control", "no-store")
        }
    }

    private fun serveState(): Response {
        return newFixedLengthResponse(
            Response.Status.OK,
            "application/json; charset=utf-8",
            currentPlaybackState(forceSync = false).toJson()
        ).apply {
            addHeader("Access-Control-Allow-Origin", "*")
            addHeader("Cache-Control", "no-store")
        }
    }

    private fun serveSubtitle(): Response {
        val vtt = subtitleVtt
        if (vtt.isNullOrBlank()) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "No subtitle loaded")
        }
        return newFixedLengthResponse(Response.Status.OK, "text/vtt; charset=utf-8", vtt).apply {
            addHeader("Access-Control-Allow-Origin", "*")
            addHeader("Cache-Control", "no-store")
        }
    }

    private fun serveVideo(session: IHTTPSession, source: StreamSource = streamSource): Response {
        val remote = source.remoteUrl
        if (!remote.isNullOrBlank()) {
            return newFixedLengthResponse(Response.Status.REDIRECT, "text/plain", "").apply {
                addHeader("Location", remote)
                addHeader("Access-Control-Allow-Origin", "*")
            }
        }

        val fileLength = source.lengthBytes
        if (fileLength <= 0L) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Video unavailable")
        }

        val isHead = session.method == Method.HEAD
        val rangeHeader = session.headers["range"]
        val mime = source.mimeType

        if (rangeHeader.isNullOrBlank()) {
            val stream = if (isHead) ByteArray(0).inputStream() else source.openStream(0L, fileLength)
            val length = if (isHead) 0L else fileLength
            return newFixedLengthResponse(Response.Status.OK, mime, stream, length).apply {
                addHeader("Accept-Ranges", "bytes")
                addHeader("Content-Length", fileLength.toString())
                addHeader("Access-Control-Allow-Origin", "*")
                addHeader("Cache-Control", "no-store")
            }
        }

        return when (val parsed = MediaUtils.parseByteRange(rangeHeader, fileLength)) {
            null -> {
                val stream = if (isHead) ByteArray(0).inputStream() else source.openStream(0L, fileLength)
                val length = if (isHead) 0L else fileLength
                newFixedLengthResponse(Response.Status.OK, mime, stream, length).apply {
                    addHeader("Accept-Ranges", "bytes")
                    addHeader("Content-Length", fileLength.toString())
                    addHeader("Access-Control-Allow-Origin", "*")
                }
            }
            is ByteRangeResult.Unsatisfiable -> {
                newFixedLengthResponse(
                    Response.Status.RANGE_NOT_SATISFIABLE,
                    "text/plain",
                    "Requested Range Not Satisfiable"
                ).apply {
                    addHeader("Content-Range", "bytes */$fileLength")
                    addHeader("Accept-Ranges", "bytes")
                    addHeader("Access-Control-Allow-Origin", "*")
                }
            }
            is ByteRangeResult.Valid -> {
                val contentLength = parsed.contentLength
                val stream = if (isHead) {
                    ByteArray(0).inputStream()
                } else {
                    source.openStream(parsed.start, contentLength)
                }
                val responseLength = if (isHead) 0L else contentLength
                newFixedLengthResponse(
                    Response.Status.PARTIAL_CONTENT,
                    mime,
                    stream,
                    responseLength
                ).apply {
                    addHeader("Accept-Ranges", "bytes")
                    addHeader("Content-Range", "bytes ${parsed.start}-${parsed.end}/$fileLength")
                    addHeader("Content-Length", contentLength.toString())
                    addHeader("Access-Control-Allow-Origin", "*")
                    addHeader("Cache-Control", "no-store")
                }
            }
        }
    }

    inner class CastWebSocket(handshake: IHTTPSession) : WebSocket(handshake) {
        override fun onOpen() {
            sockets.add(this)
            _connectedClients.value = sockets.size
            broadcastState(forceSync = true)
        }

        override fun onClose(
            code: WebSocketFrame.CloseCode?,
            reason: String?,
            initiatedByRemote: Boolean
        ) {
            sockets.remove(this)
            _connectedClients.value = sockets.size
        }

        override fun onMessage(message: WebSocketFrame) {
            val text = message.textPayload?.trim() ?: return
            when {
                text == "play" -> {
                    controller.play()
                    broadcastState(forceSync = true)
                }
                text == "pause" -> {
                    controller.pause()
                    broadcastState(forceSync = true)
                }
                text.startsWith("seek:") -> {
                    val timeMs = text.substringAfter("seek:").toLongOrNull() ?: return
                    controller.seekTo(timeMs)
                    broadcastState(forceSync = true)
                }
                text.startsWith("rate:") -> {
                    val rate = text.substringAfter("rate:").toFloatOrNull() ?: return
                    controller.setPlaybackRate(rate)
                    broadcastState(forceSync = false)
                }
            }
        }

        override fun onException(exception: IOException?) {
            sockets.remove(this)
            _connectedClients.value = sockets.size
        }

        override fun onPong(pong: WebSocketFrame?) {}
    }

    companion object {
        fun startWithFallback(
            context: Context,
            sourceUri: Uri,
            streamSource: StreamSource,
            controller: CastMediaController,
            subtitleVtt: String? = null,
            preferredPort: Int = 8080,
            maxAttempts: Int = 10
        ): Pair<CastServer, Int> {
            var lastError: Exception? = null
            for (offset in 0 until maxAttempts) {
                val port = preferredPort + offset
                val server = CastServer(
                    streamSource = streamSource,
                    controller = controller,
                    browserTranscoder = BrowserHlsTranscoder(
                        context,
                        sourceUri,
                        File(context.cacheDir, "zevio-browser-hls-$port")
                    ),
                    port = port,
                    initialSubtitleVtt = subtitleVtt
                )
                try {
                    server.start(SOCKET_READ_TIMEOUT, false)
                    val actualPort = server.listeningPort.takeIf { it > 0 } ?: port
                    return server to actualPort
                } catch (e: BindException) {
                    lastError = e
                    server.stopServer()
                } catch (e: IOException) {
                    lastError = e
                    server.stopServer()
                }
            }
            throw lastError ?: IOException("Unable to bind CastServer port")
        }
    }
}
