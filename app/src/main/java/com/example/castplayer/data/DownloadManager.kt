package com.example.castplayer.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.libtorrent4j.SessionManager
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.AddTorrentParams
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.Priority
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicInteger
import java.io.RandomAccessFile

enum class DownloadState { QUEUED, DOWNLOADING, COMPLETED, FAILED }

data class DownloadItem(
    val id: String,
    val name: String,
    val source: String,
    val path: String,
    val torrent: Boolean,
    val state: DownloadState,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSecond: Long = 0L,
    val playableBytes: Long = 0L,
    val error: String? = null,
    val canPlay: Boolean = false
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    val playable: Boolean
        get() = state == DownloadState.COMPLETED || canPlay
}

object DownloadManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()
    private val jobs = ConcurrentHashMap<String, kotlinx.coroutines.Job>()
    private val torrentHandles = ConcurrentHashMap<String, TorrentHandle>()
    private val directProgress = ConcurrentHashMap<String, AtomicLong>()
    private val directSeekChunk = ConcurrentHashMap<String, AtomicInteger>()
    private val torrentSeekPiece = ConcurrentHashMap<String, AtomicInteger>()
    private val torrentVideoFileIndex = ConcurrentHashMap<String, AtomicInteger>()
    private val torrentSession by lazy { SessionManager().also { it.start(); it.startDht() } }
    @Volatile private var downloadDir: File? = null

    fun initialize(context: Context) {
        val dir = File(context.filesDir, "downloads").apply { mkdirs() }
        if (downloadDir == dir) return
        downloadDir = dir
        val existing = dir.walkTopDown().filter { it.isFile && !it.name.endsWith(".part") }.map { file ->
            DownloadItem(
                id = file.absolutePath,
                name = file.name,
                source = "",
                path = file.absolutePath,
                torrent = file.parentFile?.name == "torrents",
                state = DownloadState.COMPLETED,
                downloadedBytes = file.length(),
                totalBytes = file.length(),
                playableBytes = file.length()
            )
        }.toList()
        _items.value = (existing + _items.value.filter { it.state != DownloadState.COMPLETED })
            .distinctBy { it.id }
    }

    fun addDirect(link: String): String {
        val url = link.trim()
        require(url.startsWith("http://", true) || url.startsWith("https://", true)) {
            "Enter a valid HTTP or HTTPS download link."
        }
        val id = UUID.randomUUID().toString()
        val name = safeName(URLDecoder.decode(URL(url).path.substringAfterLast('/').ifBlank { "download-$id" }, "UTF-8"))
        val file = File(requireDownloadDir(), "$id-$name")
        addItem(DownloadItem(id, name, url, file.absolutePath, false, DownloadState.QUEUED))
        jobs[id] = scope.launch { downloadDirect(id, url, file) }
        return id
    }

    fun addMagnet(link: String): String {
        val magnet = link.trim()
        require(magnet.startsWith("magnet:?", true) && magnet.contains("xt=urn:btih:", true)) {
            "Paste a valid BitTorrent magnet link."
        }
        val id = UUID.randomUUID().toString()
        val dir = File(requireDownloadDir(), "torrents/$id").apply { mkdirs() }
        addItem(DownloadItem(id, "Fetching torrent metadata…", magnet, dir.absolutePath, true, DownloadState.QUEUED))
        jobs[id] = scope.launch { downloadTorrent(id, magnet, dir) }
        return id
    }

    fun cancel(id: String) {
        val item = _items.value.firstOrNull { it.id == id }
        if (item?.state == DownloadState.COMPLETED) return
        jobs.remove(id)?.cancel()
        torrentHandles.remove(id)?.let { runCatching { torrentSession.remove(it) } }
        directProgress.remove(id)
        directSeekChunk.remove(id)
        torrentSeekPiece.remove(id)
        torrentVideoFileIndex.remove(id)
        item?.let {
            val path = File(it.path)
            if (path.isDirectory) path.deleteRecursively() else path.delete()
            File(it.path + ".part").delete()
        }
        _items.update { current -> current.filterNot { it.id == id && it.state != DownloadState.COMPLETED } }
    }

    fun prioritizeSeek(id: String, positionMs: Long, durationMs: Long) {
        val item = _items.value.firstOrNull { it.id == id } ?: return
        if (durationMs <= 0L || item.totalBytes <= 0L) return
        val ratio = (positionMs.toDouble() / durationMs).coerceIn(0.0, 1.0)
        if (item.torrent) {
            val handle = torrentHandles[id] ?: return
            val info = handle.torrentFile() ?: return
            val storage = info.files()
            val fileName = File(item.path).name
            val fileIndex = torrentVideoFileIndex[id]?.get() ?: (0 until storage.numFiles()).firstOrNull {
                File(storage.filePath(it)).name == fileName
            } ?: return
            val fileStart = storage.fileOffset(fileIndex)
            val fileEnd = fileStart + storage.fileSize(fileIndex)
            val targetByte = fileStart + (storage.fileSize(fileIndex) * ratio).toLong()
            val firstVideoPiece = (fileStart / info.pieceLength()).toInt()
            val lastVideoPiece = ((fileEnd - 1L) / info.pieceLength()).toInt()
            val piece = (targetByte / info.pieceLength()).toInt().coerceIn(firstVideoPiece, lastVideoPiece)
            val old = torrentSeekPiece.put(id, AtomicInteger(piece))?.get()
            if (old != null && old != piece) handle.resetPieceDeadline(old)
            for (offset in -2..2) {
                val wanted = piece + offset
                if (wanted in firstVideoPiece..lastVideoPiece) handle.setPieceDeadline(wanted, (kotlin.math.abs(offset) * 250))
            }
        } else {
            val chunks = ((item.totalBytes + CHUNK_BYTES - 1) / CHUNK_BYTES).toInt()
            if (chunks > 0) directSeekChunk[id]?.set(((item.totalBytes * ratio) / CHUNK_BYTES).toInt().coerceIn(0, chunks - 1))
        }
    }

    private suspend fun downloadDirect(id: String, url: String, target: File) {
        val part = File(target.parentFile, target.name + ".part")
        try {
            update(id) { it.copy(state = DownloadState.DOWNLOADING) }
            val startedAt = System.currentTimeMillis()
            var length = -1L
            var supportsRanges = false
            var disposition: String? = null
            val head = URL(url).openConnection() as HttpURLConnection
            try {
                head.instanceFollowRedirects = true
                head.requestMethod = "HEAD"
                head.connectTimeout = 15_000
                head.readTimeout = 15_000
                if (head.responseCode in 200..299) {
                    length = head.contentLengthLong
                    supportsRanges = head.getHeaderField("Accept-Ranges")?.contains("bytes", true) == true
                    disposition = head.getHeaderField("Content-Disposition")
                }
            } catch (_: Exception) {
                // Some hosts reject HEAD, so fall back to a one-byte range probe.
            } finally { head.disconnect() }
            if (length <= 0L || !supportsRanges) {
                val probe = URL(url).openConnection() as HttpURLConnection
                try {
                    probe.instanceFollowRedirects = true
                    probe.connectTimeout = 15_000
                    probe.readTimeout = 15_000
                    probe.setRequestProperty("Range", "bytes=0-0")
                    val code = probe.responseCode
                    val contentRange = probe.getHeaderField("Content-Range")
                    if (code == HttpURLConnection.HTTP_PARTIAL && contentRange != null) {
                        length = contentRange.substringAfterLast('/').toLongOrNull() ?: length
                        supportsRanges = length > 0L
                    } else if (length <= 0L) {
                        length = probe.contentLengthLong
                    }
                    if (disposition == null) disposition = probe.getHeaderField("Content-Disposition")
                    runCatching { probe.inputStream.use { it.read() } }
                } finally { probe.disconnect() }
            }
            val serverName = disposition?.let { Regex("filename\\*?=(?:UTF-8''|\")?([^\";]+)", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }
                ?.let { safeName(URLDecoder.decode(it, "UTF-8")) }
            val finalTarget = if (!serverName.isNullOrBlank()) File(target.parentFile, "${id.take(8)}-$serverName") else target
            update(id) { it.copy(name = finalTarget.name, path = finalTarget.absolutePath, totalBytes = length) }
            part.parentFile?.mkdirs()
            directProgress[id] = AtomicLong(0L)

            if (supportsRanges && length > CHUNK_BYTES * 2) {
                val chunks = ((length + CHUNK_BYTES - 1) / CHUNK_BYTES).toInt()
                val lastUiUpdate = AtomicLong(0L)
                val complete = BooleanArray(chunks)
                val pendingChunks = (0 until chunks).toMutableList()
                directSeekChunk[id] = AtomicInteger(0)
                update(id) { it.copy(path = part.absolutePath) }
                RandomAccessFile(part, "rw").use { raf -> raf.setLength(length) }
                coroutineScope {
                    List(RANGE_WORKERS) {
                        async(Dispatchers.IO) {
                            while (true) {
                                val index = synchronized(pendingChunks) {
                                    if (pendingChunks.isEmpty()) -1 else {
                                        val priority = directSeekChunk[id]?.get() ?: 0
                                        val selected = pendingChunks.indices.minByOrNull { queued ->
                                            val candidate = pendingChunks[queued]
                                            when (candidate) {
                                                0 -> Int.MIN_VALUE
                                                chunks - 1 -> Int.MIN_VALUE + 1
                                                else -> kotlin.math.abs(candidate - priority)
                                            }
                                        } ?: -1
                                        if (selected >= 0) pendingChunks.removeAt(selected) else -1
                                    }
                                }
                                if (index < 0) break
                                val start = index.toLong() * CHUNK_BYTES
                                val end = minOf(length - 1, start + CHUNK_BYTES - 1)
                                fetchRange(url, part, start, end) { count ->
                                    directProgress[id]?.addAndGet(count.toLong())
                                    val current = directProgress[id]?.get() ?: 0L
                                    val now = System.currentTimeMillis()
                                    if (now - lastUiUpdate.get() >= 250L) {
                                        lastUiUpdate.set(now)
                                        val speed = current * 1000L / (now - startedAt).coerceAtLeast(1L)
                                        update(id) { it.copy(downloadedBytes = current, speedBytesPerSecond = speed) }
                                    }
                                }
                                synchronized(complete) { complete[index] = true }
                                val current = directProgress[id]?.get() ?: 0L
                val contiguous = contiguousBytes(complete, length)
                val playable = if (complete.last()) contiguous else 0L
                val playReady = playable >= minOf(8L * 1024L * 1024L, length)
                update(id) { it.copy(downloadedBytes = current, playableBytes = playable, canPlay = playReady) }
                            }
                        }
                    }.awaitAll()
                }
            } else {
                update(id) { it.copy(path = part.absolutePath) }
                downloadSequential(url, part, length) { done, playable ->
                    val speed = done * 1000L / (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                    val readyBytes = if (length > 0L && done >= length) playable else 0L
                    update(id) { it.copy(downloadedBytes = done, totalBytes = length, playableBytes = readyBytes, speedBytesPerSecond = speed, canPlay = readyBytes > 0L) }
                }
            }
            if (finalTarget.exists()) finalTarget.delete()
            if (!part.renameTo(finalTarget)) throw IllegalStateException("Could not finalize downloaded file")
            val size = finalTarget.length()
            update(id) { it.copy(name = finalTarget.name, path = finalTarget.absolutePath, state = DownloadState.COMPLETED, downloadedBytes = size, totalBytes = size, playableBytes = size, speedBytesPerSecond = 0L, canPlay = true) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            update(id) { it.copy(state = DownloadState.FAILED, error = e.message ?: "Download failed", speedBytesPerSecond = 0L) }
        } finally {
            directProgress.remove(id)
            directSeekChunk.remove(id)
            jobs.remove(id)
        }
    }

    private suspend fun fetchRange(url: String, file: File, start: Long, end: Long, onBytes: (Int) -> Unit) {
        repeat(3) { attempt ->
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = true
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("Range", "bytes=$start-$end")
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_PARTIAL) throw IllegalStateException("Server does not support ranged downloads (HTTP $code)")
                RandomAccessFile(file, "rw").use { raf ->
                    raf.seek(start)
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(128 * 1024)
                        var received = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            raf.write(buffer, 0, n)
                            received += n
                            onBytes(n)
                        }
                        if (received != end - start + 1) throw IllegalStateException("Incomplete range received")
                    }
                }
                return
            } catch (e: Exception) {
                if (attempt == 2) throw e
                delay(250L * (attempt + 1))
            } finally {
                connection.disconnect()
            }
        }
    }

    private suspend fun downloadSequential(url: String, file: File, expected: Long, onProgress: (Long, Long) -> Unit) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = true
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.connect()
            if (connection.responseCode !in 200..299) throw IllegalStateException("Download failed (HTTP ${connection.responseCode})")
            var total = 0L
            connection.inputStream.use { input ->
                file.outputStream().buffered(128 * 1024).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    var n: Int
                    var lastUpdate = System.currentTimeMillis()
                    var lastBytes = 0L
                    while (input.read(buffer).also { n = it } >= 0) {
                        output.write(buffer, 0, n)
                        total += n
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate >= 400) {
                            onProgress(total, total)
                            updateFromSpeed(total - lastBytes, now - lastUpdate)
                            lastBytes = total
                            lastUpdate = now
                        }
                    }
                }
            }
            if (expected > 0 && total != expected) throw IllegalStateException("The download ended before the file was complete")
            onProgress(total, total)
        } finally { connection.disconnect() }
    }

    private fun updateFromSpeed(bytes: Long, millis: Long) { /* speed is updated by polling UI snapshots */ }

    private suspend fun downloadTorrent(id: String, magnet: String, saveDir: File) {
        try {
            update(id) { it.copy(state = DownloadState.DOWNLOADING) }
            val hash = AddTorrentParams.parseMagnetUri(magnet).infoHashes.best
            val session = torrentSession
            // Sequential mode competes with piece deadlines, so it can leave
            // the selected video header/index waiting behind unrelated files.
            session.download(magnet, saveDir, TorrentFlags.AUTO_MANAGED)
            val handle = withTimeoutFind(session, hash)
            torrentHandles[id] = handle
            var metadata = handle.torrentFile()
            repeat(90) {
                if (metadata == null) {
                    delay(500L)
                    metadata = handle.torrentFile()
                }
            }
            val info = metadata ?: throw IllegalStateException("Torrent metadata is unavailable")
            val files = info.files()
            val videoIndex = (0 until files.numFiles()).firstOrNull {
                File(files.filePath(it)).extension.lowercase() in VIDEO_EXTENSIONS
            } ?: throw IllegalStateException("This torrent does not contain a supported video file")
            torrentVideoFileIndex[id] = AtomicInteger(videoIndex)
            val filePriorities = Priority.array(Priority.IGNORE, files.numFiles())
            filePriorities[videoIndex] = Priority.TOP_PRIORITY
            handle.prioritizeFiles(filePriorities)

            val pieceLength = info.pieceLength().toLong()
            val videoStart = files.fileOffset(videoIndex)
            val videoSize = files.fileSize(videoIndex)
            if (videoSize <= 0L) throw IllegalStateException("The torrent video file is empty")
            val videoEnd = videoStart + videoSize
            val firstVideoPiece = (videoStart / pieceLength).toInt()
            val lastVideoPiece = ((videoEnd - 1L) / pieceLength).toInt()
            val initialBufferBytes = minOf(8L * 1024L * 1024L, videoSize)
            val initialEndPiece = minOf(
                lastVideoPiece,
                ((videoStart + initialBufferBytes - 1L) / pieceLength).toInt()
            )
            for (piece in firstVideoPiece..initialEndPiece) handle.setPieceDeadline(piece, 0)
            // MP4/MOV containers can keep their index at the end of the file.
            handle.setPieceDeadline(lastVideoPiece, 0)
            val videoFile = File(saveDir, files.filePath(videoIndex))

            while (!Thread.currentThread().isInterrupted) {
                val status = handle.status()
                val total = status.totalWanted()
                val done = status.totalWantedDone()
                var contiguousVideoBytes = 0L
                for (piece in firstVideoPiece..lastVideoPiece) {
                    if (!handle.havePiece(piece)) break
                    val pieceStart = piece.toLong() * pieceLength
                    val videoPieceStart = maxOf(videoStart, pieceStart)
                    val videoPieceEnd = minOf(videoEnd, pieceStart + pieceLength)
                    contiguousVideoBytes += (videoPieceEnd - videoPieceStart).coerceAtLeast(0L)
                }
                val headPiecesReady = contiguousVideoBytes >= initialBufferBytes
                val tailPieceReady = handle.havePiece(lastVideoPiece)
                val playableBytes = if (headPiecesReady && tailPieceReady) {
                    minOf(contiguousVideoBytes, 8L * 1024L * 1024L)
                } else 0L
                val video = videoFile.takeIf { it.exists() }
                update(id) { item ->
                    item.copy(
                        name = status.name().ifBlank { item.name },
                        path = video?.absolutePath ?: item.path,
                        downloadedBytes = done,
                        totalBytes = if (total > 0L) total else videoSize,
                        speedBytesPerSecond = status.downloadRate().toLong(),
                        playableBytes = playableBytes,
                        canPlay = headPiecesReady && tailPieceReady && video?.exists() == true
                    )
                }
                if (status.isSeeding() || status.isFinished()) {
                    update(id) { it.copy(state = DownloadState.COMPLETED, speedBytesPerSecond = 0L, playableBytes = it.totalBytes) }
                    handle.pause()
                    break
                }
                delay(800)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            update(id) { it.copy(state = DownloadState.FAILED, error = e.message ?: "Torrent download failed") }
        } finally {
            jobs.remove(id)
            torrentHandles.remove(id)
            torrentSeekPiece.remove(id)
            torrentVideoFileIndex.remove(id)
        }
    }

    private suspend fun withTimeoutFind(session: SessionManager, hash: Sha1Hash) = withContextIO {
        repeat(90) {
            session.find(hash)?.let { return@withContextIO it }
            Thread.sleep(500)
        }
        throw IllegalStateException("Torrent metadata timed out. Check the magnet link and try again.")
    }

    private suspend fun <T> withContextIO(block: () -> T): T = kotlinx.coroutines.withContext(Dispatchers.IO) { block() }

    private fun contiguousBytes(chunks: BooleanArray, length: Long): Long {
        var complete = 0L
        for (index in chunks.indices) {
            if (!chunks[index]) break
            complete = minOf(length, (index + 1L) * CHUNK_BYTES)
        }
        return complete
    }

    private fun addItem(item: DownloadItem) { _items.update { it + item } }
    private fun update(id: String, transform: (DownloadItem) -> DownloadItem) {
        _items.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }
    private fun requireDownloadDir() = downloadDir ?: throw IllegalStateException("Downloads are not initialized")
    private fun safeName(value: String): String = value.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(120).ifBlank { "download.bin" }

    private const val CHUNK_BYTES = 4L * 1024L * 1024L
    private const val RANGE_WORKERS = 6
    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "3gp", "mpg", "mpeg")
}
