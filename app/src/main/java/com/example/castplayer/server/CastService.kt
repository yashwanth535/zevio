package com.example.castplayer.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.castplayer.MainActivity
import com.example.castplayer.R
import com.example.castplayer.data.MediaRepository
import com.example.castplayer.player.PlayerController
import com.example.castplayer.util.MediaUtils
import com.example.castplayer.util.NetworkUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object CastSessionManager {
    private val _status = MutableStateFlow(CastSessionStatus())
    val status: StateFlow<CastSessionStatus> = _status.asStateFlow()

    @Volatile
    internal var activeController: PlayerController? = null

    @Volatile
    internal var activeServer: CastServer? = null

    @Volatile
    private var activeService: CastService? = null

    internal fun attachService(service: CastService) {
        activeService = service
    }

    internal fun detachService(service: CastService) {
        if (activeService === service) {
            activeService = null
        }
    }

    internal fun updateStatus(transform: (CastSessionStatus) -> CastSessionStatus) {
        _status.update(transform)
    }

    fun startCasting(context: Context, videoUri: Uri, startPositionMs: Long = 0L) {
        val intent = Intent(context, CastService::class.java).apply {
            action = CastService.ACTION_START
            putExtra(CastService.EXTRA_VIDEO_URI, videoUri.toString())
            putExtra(CastService.EXTRA_START_POSITION_MS, startPositionMs)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopCasting(context: Context) {
        val intent = Intent(context, CastService::class.java).apply {
            action = CastService.ACTION_STOP
        }
        context.startService(intent)
    }

    fun togglePlayPause() {
        activeController?.togglePlayPause()
    }

    fun play() {
        activeController?.play()
    }

    fun pause() {
        activeController?.pause()
    }

    fun seekTo(timeMs: Long) {
        activeController?.seekTo(timeMs)
        activeServer?.broadcastState(forceSync = true)
    }

    fun skipForward(deltaMs: Long = 10_000L) {
        activeController?.skipForward(deltaMs)
        activeServer?.broadcastState(forceSync = true)
    }

    fun skipBackward(deltaMs: Long = 10_000L) {
        activeController?.skipBackward(deltaMs)
        activeServer?.broadcastState(forceSync = true)
    }

    fun setPlaybackRate(rate: Float) {
        activeController?.setPlaybackRate(rate)
        activeServer?.broadcastState(forceSync = false)
    }

    fun refreshNetworkInfo() {
        val endpoints = NetworkUtils.getLocalNetworkEndpoints()
        val primaryIp = endpoints.firstOrNull()?.ipAddress ?: "127.0.0.1"
        _status.update {
            it.copy(
                endpoints = endpoints,
                primaryIp = primaryIp
            )
        }
    }

    suspend fun loadSubtitle(context: Context, subtitleUri: Uri) = withContext(Dispatchers.IO) {
        try {
            val rawText = context.contentResolver.openInputStream(subtitleUri)?.bufferedReader()?.use {
                it.readText()
            } ?: return@withContext

            val vtt = MediaUtils.convertSrtToVtt(rawText)
            val subName = resolveSubtitleName(context, subtitleUri)
            activeServer?.updateSubtitleVtt(vtt)
            _status.update {
                it.copy(hasSubtitle = true, subtitleName = subName)
            }
        } catch (e: Exception) {
            Log.e("CastSessionManager", "Failed to load subtitle", e)
        }
    }

    fun clearSubtitle() {
        activeServer?.updateSubtitleVtt(null)
        _status.update {
            it.copy(hasSubtitle = false, subtitleName = null)
        }
    }

    private fun resolveSubtitleName(context: Context, uri: Uri): String {
        if (uri.scheme == "content") {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                }
            }
        }
        return uri.lastPathSegment ?: "External Subtitles"
    }
}

class CastService : Service() {

    companion object {
        private const val TAG = "CastService"
        private const val CHANNEL_ID = "cast_playback_channel"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.example.castplayer.action.START_CAST"
        const val ACTION_STOP = "com.example.castplayer.action.STOP_CAST"
        const val ACTION_TOGGLE_PLAY = "com.example.castplayer.action.TOGGLE_PLAY"
        const val EXTRA_VIDEO_URI = "extra_video_uri"
        const val EXTRA_START_POSITION_MS = "extra_start_position_ms"
    }

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var collectorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        CastSessionManager.attachService(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCastingInternal()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PLAY -> {
                CastSessionManager.togglePlayPause()
                updateNotification()
                return START_STICKY
            }
            ACTION_START -> {
                val uriStr = intent.getStringExtra(EXTRA_VIDEO_URI)
                val startPos = intent.getLongExtra(EXTRA_START_POSITION_MS, 0L)
                if (uriStr.isNullOrBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat(buildNotification("Starting Cast Server...", false))
                startCastingInternal(Uri.parse(uriStr), startPos)
            }
        }
        return START_STICKY
    }

    private fun startCastingInternal(videoUri: Uri, startPositionMs: Long) {
        serviceScope.launch {
            teardownServerAndPlayer()
            acquireLocks()

            CastSessionManager.updateStatus {
                it.copy(
                    isRunning = false,
                    videoUri = videoUri,
                    errorMessage = null
                )
            }

            try {
                val repo = MediaRepository(applicationContext)
                val mediaInfo = repo.resolveMediaInfo(videoUri)

                val streamSource: StreamSource = when {
                    mediaInfo.isRemoteUrl -> RemoteStreamSource(
                        remoteUrl = videoUri.toString(),
                        title = mediaInfo.title,
                        mimeType = mediaInfo.mimeType
                    )
                    mediaInfo.directFile != null -> FileStreamSource(
                        file = mediaInfo.directFile,
                        title = mediaInfo.title,
                        mimeType = mediaInfo.mimeType
                    )
                    else -> UriStreamSource(
                        context = applicationContext,
                        uri = videoUri,
                        title = mediaInfo.title,
                        mimeType = mediaInfo.mimeType,
                        lengthBytes = mediaInfo.sizeBytes
                    )
                }

                val initialVtt = withContext(Dispatchers.IO) {
                    mediaInfo.sidecarSubtitleFile?.let { subFile ->
                        try {
                            MediaUtils.convertSrtToVtt(subFile.readText())
                        } catch (_: Exception) {
                            null
                        }
                    }
                }

                val controller = PlayerController(
                    context = applicationContext,
                    sourceUri = videoUri,
                    directFile = mediaInfo.directFile,
                    initialPositionMs = startPositionMs,
                    mutedByDefault = true
                )

                val (server, boundPort) = withContext(Dispatchers.IO) {
                    CastServer.startWithFallback(
                        context = applicationContext,
                        sourceUri = videoUri,
                        streamSource = streamSource,
                        controller = PlayerControllerCastAdapter(controller),
                        subtitleVtt = initialVtt
                    )
                }

                CastSessionManager.activeController = controller
                CastSessionManager.activeServer = server

                val endpoints = NetworkUtils.getLocalNetworkEndpoints()
                val primaryIp = endpoints.firstOrNull()?.ipAddress ?: "127.0.0.1"

                CastSessionManager.updateStatus {
                    CastSessionStatus(
                        isRunning = true,
                        port = boundPort,
                        endpoints = endpoints,
                        primaryIp = primaryIp,
                        videoTitle = mediaInfo.title,
                        videoUri = videoUri,
                        isPlaying = false,
                        currentTimeMs = startPositionMs,
                        durationMs = 0L,
                        playbackRate = 1.0f,
                        connectedClients = 0,
                        hasSubtitle = initialVtt != null,
                        subtitleName = mediaInfo.sidecarSubtitleFile?.name,
                        browserCompatible = streamSource.isBrowserCompatible,
                        errorMessage = null
                    )
                }

                observeControllerAndServer(controller, server)
                updateNotification()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start cast session", e)
                releaseLocks()
                CastSessionManager.updateStatus {
                    it.copy(
                        isRunning = false,
                        errorMessage = e.message ?: "Unable to start cast server."
                    )
                }
                ServiceCompat.stopForeground(this@CastService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun observeControllerAndServer(controller: PlayerController, server: CastServer) {
        collectorJob?.cancel()
        collectorJob = serviceScope.launch {
            launch {
                controller.isPlaying.collect { playing ->
                    CastSessionManager.updateStatus { it.copy(isPlaying = playing) }
                    updateNotification()
                }
            }
            launch {
                controller.currentTime.collect { timeMs ->
                    CastSessionManager.updateStatus { it.copy(currentTimeMs = timeMs) }
                }
            }
            launch {
                controller.duration.collect { durMs ->
                    CastSessionManager.updateStatus { it.copy(durationMs = durMs) }
                }
            }
            launch {
                controller.playbackRate.collect { rate ->
                    CastSessionManager.updateStatus { it.copy(playbackRate = rate) }
                }
            }
            launch {
                controller.errorMessage.collect { err ->
                    if (err != null) {
                        CastSessionManager.updateStatus { it.copy(errorMessage = err) }
                    }
                }
            }
            launch {
                server.connectedClients.collect { count ->
                    CastSessionManager.updateStatus { it.copy(connectedClients = count) }
                    updateNotification()
                }
            }
        }
    }

    private fun stopCastingInternal() {
        teardownServerAndPlayer()
        releaseLocks()
        CastSessionManager.updateStatus {
            CastSessionStatus(isRunning = false)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun teardownServerAndPlayer() {
        collectorJob?.cancel()
        collectorJob = null

        CastSessionManager.activeServer?.let { server ->
            try {
                server.stopServer()
            } catch (_: Exception) {
            }
        }
        CastSessionManager.activeServer = null

        CastSessionManager.activeController?.let { controller ->
            try {
                controller.release()
            } catch (_: Exception) {
            }
        }
        CastSessionManager.activeController = null
    }

    private fun acquireLocks() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CastPlayer::ServerWakeLock")
                wakeLock?.setReferenceCounted(false)
                wakeLock?.acquire(4 * 60 * 60 * 1000L)
            }
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                val lockType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(lockType, "CastPlayer::WifiLock").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseLocks() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
            wakeLock = null
        } catch (_: Exception) {
        }
        try {
            if (wifiLock?.isHeld == true) wifiLock?.release()
            wifiLock = null
        } catch (_: Exception) {
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Zevio Streaming Server",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the local casting web server running in the background"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification() {
        val snapshot = CastSessionManager.status.value
        val subtitle = if (snapshot.isRunning) {
            val clientsText = if (snapshot.connectedClients > 0) {
                " • ${snapshot.connectedClients} device(s)"
            } else {
                ""
            }
            "${snapshot.primaryUrl}$clientsText"
        } else {
            "Preparing stream..."
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(subtitle, snapshot.isPlaying, snapshot.videoTitle))
    }

    private fun buildNotification(
        contentText: String,
        isPlaying: Boolean,
        title: String = ""
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, CastService::class.java).apply {
            action = ACTION_TOGGLE_PLAY
        }
        val togglePending = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, CastService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val displayTitle = title.ifBlank { "Zevio" }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Casting: $displayTitle")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pause" else "Play",
                togglePending
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                stopPending
            )
            .build()
    }

    override fun onDestroy() {
        teardownServerAndPlayer()
        releaseLocks()
        CastSessionManager.detachService(this)
        serviceScope.cancel()
        super.onDestroy()
    }
}
