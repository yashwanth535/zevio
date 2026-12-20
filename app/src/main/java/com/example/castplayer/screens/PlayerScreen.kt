package com.example.castplayer.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.castplayer.data.MediaRepository
import com.example.castplayer.data.ResolvedMediaInfo
import com.example.castplayer.player.PlayerController
import com.example.castplayer.player.SubtitleAppearance
import com.example.castplayer.player.VideoPlaybackPreferences
import com.example.castplayer.screens.components.PlayerAccent
import com.example.castplayer.screens.components.PlayerControlsOverlay
import com.example.castplayer.ui.theme.CastOnSurfaceMuted
import com.example.castplayer.server.CastSessionManager
import com.example.castplayer.util.MediaUtils
import com.example.castplayer.ui.components.ZevioLoader
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import kotlin.math.abs
import kotlin.math.hypot

private const val CONTROLS_HIDE_DELAY_MS = 3000L
private const val HOLD_2X_DELAY_MS = 300L
private const val DOUBLE_TAP_WINDOW_MS = 220L

private enum class DragMode {
    NONE, SEEK, BRIGHTNESS, VOLUME
}

private val ASPECT_MODES = listOf(
    MediaPlayer.ScaleType.SURFACE_BEST_FIT to "Fit",
    MediaPlayer.ScaleType.SURFACE_FIT_SCREEN to "Crop to fill",
    MediaPlayer.ScaleType.SURFACE_FILL to "Fill",
    MediaPlayer.ScaleType.SURFACE_16_9 to "16:9",
    MediaPlayer.ScaleType.SURFACE_4_3 to "4:3",
    MediaPlayer.ScaleType.SURFACE_ORIGINAL to "Original"
)

private val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@Composable
fun PlayerScreen(
    videoUri: Uri,
    onBack: () -> Unit,
    onCastClick: (positionMs: Long) -> Unit,
    onSeekCommitted: ((positionMs: Long, durationMs: Long) -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    // Landscape + Immersive fullscreen bars
    DisposableEffect(Unit) {
        val originalOrientation = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            activity?.requestedOrientation =
                originalOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (window != null) {
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    var resolvedInfo by remember(videoUri) { mutableStateOf<ResolvedMediaInfo?>(null) }

    LaunchedEffect(videoUri) {
        resolvedInfo = MediaRepository(context).resolveMediaInfo(videoUri)
    }

    val mediaInfo = resolvedInfo
    if (mediaInfo == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            ZevioLoader(size = 76.dp)
        }
        return
    }

    var subtitleAppearance by remember(videoUri) { mutableStateOf(SubtitleAppearance.load(context)) }
    var externalSubtitleUri by remember(videoUri) { mutableStateOf<Uri?>(null) }
    var resumePositionMs by remember(videoUri) {
        mutableLongStateOf(VideoPlaybackPreferences.loadPositionMs(context, videoUri))
    }
    var shouldResumeAfterAppearanceChange by remember(videoUri) { mutableStateOf(true) }
    val controller = remember(mediaInfo.uri, subtitleAppearance) {
        PlayerController(
            context = context,
            sourceUri = mediaInfo.uri,
            directFile = mediaInfo.directFile,
            initialPositionMs = resumePositionMs,
            // sub-text-scale is a LibVLC instance option; keep it out of the
            // per-media options so changing subtitle appearance won't interfere
            // with track discovery/selection on media reload.
            subtitleOptions = subtitleAppearance.vlcOptions().filterNot {
                it.startsWith("--sub-text-scale=")
            },
            vlcOptions = arrayListOf(
                "--avcodec-hw=any",
                "--network-caching=300",
                "--no-drop-late-frames",
                "--no-skip-frames"
            ).apply { addAll(subtitleAppearance.vlcOptions()) }
        )
    }

    DisposableEffect(controller) {
        mediaInfo.sidecarSubtitleFile?.let { subFile ->
            controller.addExternalSubtitle(Uri.fromFile(subFile))
        }
        externalSubtitleUri?.let(controller::addExternalSubtitle)
        if (shouldResumeAfterAppearanceChange) controller.play()
        onDispose {
            VideoPlaybackPreferences.savePositionMs(
                context,
                videoUri,
                controller.currentTime.value,
                controller.duration.value
            )
            controller.release()
        }
    }

    val isPlaying by controller.isPlaying.collectAsState()
    val isBuffering by controller.isBuffering.collectAsState()
    val currentTime by controller.currentTime.collectAsState()
    val duration by controller.duration.collectAsState()
    val playbackRate by controller.playbackRate.collectAsState()
    val errorMessage by controller.errorMessage.collectAsState()
    val audioTracks by controller.audioTracks.collectAsState()
    val selectedAudioTrack by controller.selectedAudioTrack.collectAsState()
    var savedAudioTrack by remember(videoUri) {
        mutableStateOf(VideoPlaybackPreferences.loadAudioTrack(context, videoUri))
    }
    val subtitleTracks by controller.subtitleTracks.collectAsState()
    val selectedSubtitleTrack by controller.selectedSubtitleTrack.collectAsState()
    var savedSubtitleTrack by remember(videoUri) {
        mutableStateOf(VideoPlaybackPreferences.loadSubtitleTrack(context, videoUri))
    }
    val castStatus by CastSessionManager.status.collectAsState()

    // Keep screen on while actively playing
    LaunchedEffect(isPlaying) {
        val window = activity?.window ?: return@LaunchedEffect
        if (isPlaying) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(controller, audioTracks, savedAudioTrack) {
        val saved = savedAudioTrack ?: return@LaunchedEffect
        val matchingTrack = audioTracks.firstOrNull { it.name.equals(saved.name, ignoreCase = true) }
            ?: audioTracks.firstOrNull { it.id == saved.id }
        if (matchingTrack != null && matchingTrack.id != selectedAudioTrack) {
            controller.selectAudioTrack(matchingTrack.id, matchingTrack.name)
        }
    }

    LaunchedEffect(controller, subtitleTracks, savedSubtitleTrack) {
        val saved = savedSubtitleTrack ?: return@LaunchedEffect
        if (saved.id == -1) {
            if (selectedSubtitleTrack != -1) controller.selectSubtitleTrack(-1)
            return@LaunchedEffect
        }
        val matchingTrack = subtitleTracks.firstOrNull { it.id == saved.id }
            ?: subtitleTracks.firstOrNull { it.name.equals(saved.name, ignoreCase = true) }
        if (matchingTrack != null && matchingTrack.id != selectedSubtitleTrack) {
            controller.selectSubtitleTrack(matchingTrack.id)
        }
    }

    val haptics = LocalHapticFeedback.current
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isUserSeeking by remember { mutableStateOf(false) }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var aspectIndex by remember(videoUri) {
        mutableIntStateOf(VideoPlaybackPreferences.loadAspectMode(context, videoUri).coerceIn(0, ASPECT_MODES.lastIndex))
    }
    LaunchedEffect(controller, aspectIndex) {
        controller.setVideoScale(ASPECT_MODES[aspectIndex].first)
    }
    var rightPanel by remember { mutableStateOf<String?>(null) }
    var editingSubtitleAppearance by remember(videoUri) { mutableStateOf(SubtitleAppearance.load(context)) }
    LaunchedEffect(controller, videoUri) {
        while (true) {
            VideoPlaybackPreferences.savePositionMs(
                context,
                videoUri,
                controller.currentTime.value,
                controller.duration.value
            )
            delay(2_000L)
        }
    }
    LaunchedEffect(editingSubtitleAppearance, subtitleAppearance) {
        val pendingAppearance = editingSubtitleAppearance
        if (pendingAppearance == subtitleAppearance) return@LaunchedEffect

        // LibVLC 3 exposes these appearance values as startup options, so apply
        // once the user pauses briefly instead of rebuilding the player for
        // every slider tick.
        delay(550L)
        if (pendingAppearance != editingSubtitleAppearance) return@LaunchedEffect

        val position = controller.currentTime.value
        resumePositionMs = position
        VideoPlaybackPreferences.savePositionMs(context, videoUri, position, controller.duration.value)
        shouldResumeAfterAppearanceChange = controller.isPlaying.value

        val activeAudio = controller.audioTracks.value.firstOrNull {
            it.id == controller.selectedAudioTrack.value
        }
        activeAudio?.let { track ->
            VideoPlaybackPreferences.saveAudioTrack(context, videoUri, track)
            savedAudioTrack = com.example.castplayer.player.SavedAudioTrack(track.id, track.name)
            controller.selectAudioTrack(track.id, track.name)
        }
        val activeSubtitleId = controller.selectedSubtitleTrack.value
        val activeSubtitle = if (activeSubtitleId == -1) {
            com.example.castplayer.player.SavedSubtitleTrack(-1, "Off")
        } else controller.subtitleTracks.value.firstOrNull { it.id == activeSubtitleId }?.let {
            com.example.castplayer.player.SavedSubtitleTrack(it.id, it.name)
        }
        activeSubtitle?.let { track ->
            VideoPlaybackPreferences.saveSubtitleTrack(context, videoUri, track)
            savedSubtitleTrack = track
        }

        pendingAppearance.save(context)
        subtitleAppearance = pendingAppearance
    }
    var isHold2xActive by remember { mutableStateOf(false) }
    var rateBeforeHold by remember { mutableFloatStateOf(1.0f) }

    var hudBadgeText by remember { mutableStateOf<String?>(null) }
    var hudIcon by remember { mutableStateOf<androidx.compose.ui.graphics.vector.ImageVector?>(null) }
    var interactionNonce by remember { mutableIntStateOf(0) }

    var containerWidthPx by remember { mutableFloatStateOf(1f) }
    var containerHeightPx by remember { mutableFloatStateOf(1f) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestDuration by rememberUpdatedState(duration)
    val latestControlsVisible by rememberUpdatedState(controlsVisible)
    val latestWidthPx by rememberUpdatedState(containerWidthPx)
    val latestHeightPx by rememberUpdatedState(containerHeightPx)

    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { subUri ->
        if (subUri != null) {
            externalSubtitleUri = subUri
            controller.addExternalSubtitle(subUri)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, interactionNonce, rightPanel) {
        if (controlsVisible && isPlaying && rightPanel == null) {
            delay(CONTROLS_HIDE_DELAY_MS)
            controlsVisible = false
        }
    }

    LaunchedEffect(hudBadgeText) {
        if (hudBadgeText != null) {
            delay(900)
            hudBadgeText = null
            hudIcon = null
        }
    }

    fun bumpControls() {
        controlsVisible = true
        interactionNonce++
    }

    val displayedPosition = if (isUserSeeking) seekPreviewMs else currentTime

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { size ->
                containerWidthPx = size.width.toFloat().coerceAtLeast(1f)
                containerHeightPx = size.height.toFloat().coerceAtLeast(1f)
            }
    ) {
        key(controller) {
            AndroidView(
                factory = { ctx ->
                    VLCVideoLayout(ctx).apply {
                        controller.attachVideoLayout(this)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Gesture capture layer (keyed only on controller & isLocked so playback ticks never cancel touches)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(controller, isLocked) {
                    val touchSlop = viewConfiguration.touchSlop
                    coroutineScope {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position
                            var dragMode = DragMode.NONE
                            var dragAccumulatedX = 0f
                            var dragAccumulatedY = 0f
                            var dragStartPosMs = controller.currentTime.value
                            val currentBright = activity?.window?.attributes?.screenBrightness ?: -1f
                            val dragStartBrightness = if (currentBright < 0f) 0.5f else currentBright
                            val dragStartVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            var movedPastSlop = false
                            var holdTriggered = false

                            val holdJob = launch {
                                delay(HOLD_2X_DELAY_MS)
                                if (!isLocked && latestIsPlaying && !movedPastSlop) {
                                    rateBeforeHold = controller.playbackRate.value
                                    holdTriggered = true
                                    isHold2xActive = true
                                    controller.setPlaybackRate(2.0f)
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val activeChange = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()

                                    if (activeChange == null || !activeChange.pressed) {
                                        break
                                    }

                                    val totalDx = activeChange.position.x - downPos.x
                                    val totalDy = activeChange.position.y - downPos.y

                                    if (!movedPastSlop && hypot(totalDx, totalDy) > touchSlop) {
                                        movedPastSlop = true
                                        holdJob.cancel()
                                        if (!isLocked && !isHold2xActive) {
                                            dragMode = if (abs(totalDx) > abs(totalDy)) {
                                                isUserSeeking = true
                                                DragMode.SEEK
                                            } else if (downPos.x < latestWidthPx * 0.5f) {
                                                DragMode.BRIGHTNESS
                                            } else {
                                                DragMode.VOLUME
                                            }
                                            dragStartPosMs = controller.currentTime.value
                                        }
                                    }

                                    if (dragMode != DragMode.NONE && !isLocked) {
                                        val delta = activeChange.positionChange()
                                        dragAccumulatedX += delta.x
                                        dragAccumulatedY += delta.y
                                        activeChange.consume()

                                        when (dragMode) {
                                            DragMode.SEEK -> {
                                                val deltaMs = ((dragAccumulatedX / latestWidthPx) * 90_000f).toLong()
                                                val maxDur = if (latestDuration > 0L) latestDuration else Long.MAX_VALUE
                                                val target = (dragStartPosMs + deltaMs).coerceIn(0L, maxDur)
                                                seekPreviewMs = target
                                                hudBadgeText = MediaUtils.formatDuration(target)
                                                hudIcon = null
                                            }
                                            DragMode.BRIGHTNESS -> {
                                                val deltaBright = -dragAccumulatedY / (latestHeightPx * 0.7f)
                                                val next = (dragStartBrightness + deltaBright).coerceIn(0.05f, 1f)
                                                activity?.window?.let { win ->
                                                    val lp = win.attributes
                                                    lp.screenBrightness = next
                                                    win.attributes = lp
                                                }
                                                hudBadgeText = "${(next * 100).toInt()}%"
                                                hudIcon = Icons.Filled.BrightnessHigh
                                            }
                                            DragMode.VOLUME -> {
                                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                                val deltaSteps = ((-dragAccumulatedY / (latestHeightPx * 0.65f)) * maxVol).toInt()
                                                val nextVol = (dragStartVolume + deltaSteps).coerceIn(0, maxVol)
                                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                                val pct = ((nextVol.toFloat() / maxVol) * 100).toInt()
                                                hudBadgeText = "$pct%"
                                                hudIcon = Icons.AutoMirrored.Filled.VolumeUp
                                            }
                                            DragMode.NONE -> {}
                                        }
                                    }
                                }
                            } finally {
                                holdJob.cancel()
                                if (holdTriggered) {
                                    isHold2xActive = false
                                    controller.setPlaybackRate(rateBeforeHold)
                                }
                            }

                            if (dragMode == DragMode.SEEK) {
                                controller.seekTo(seekPreviewMs)
                                onSeekCommitted?.invoke(seekPreviewMs, controller.duration.value)
                                isUserSeeking = false
                                return@awaitEachGesture
                            }

                            if (movedPastSlop || holdTriggered || dragMode != DragMode.NONE) {
                                return@awaitEachGesture
                            }

                            // Quick tap (neither hold-2x nor drag)
                            if (isLocked) {
                                bumpControls()
                                return@awaitEachGesture
                            }

                            // Toggle immediately if hidden so touching video feels instant,
                            // or wait briefly for double-tap when visible / seeking.
                            val secondDown = withTimeoutOrNull(DOUBLE_TAP_WINDOW_MS) {
                                awaitFirstDown(requireUnconsumed = false)
                            }

                            if (secondDown == null) {
                                controlsVisible = !latestControlsVisible
                                if (controlsVisible) interactionNonce++
                            } else {
                                // Consume up of the second tap
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    if (!ev.changes.any { it.pressed }) break
                                }
                                val tapX = secondDown.position.x
                                if (tapX < latestWidthPx * 0.4f) {
                                    controller.skipBackward(10_000L)
                                    hudBadgeText = "-10s"
                                    hudIcon = null
                                } else if (tapX > latestWidthPx * 0.6f) {
                                    controller.skipForward(10_000L)
                                    hudBadgeText = "+10s"
                                    hudIcon = null
                                } else {
                                    controller.togglePlayPause()
                                }
                                bumpControls()
                            }
                        }
                    }
                }
        )

        // Buffering Spinner
        AnimatedVisibility(
            visible = isBuffering && errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            ZevioLoader(size = 76.dp)
        }

        // Persistent Hold-to-2x Pill
        AnimatedVisibility(
            visible = isHold2xActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "2x Speed",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.Filled.FastForward,
                    contentDescription = null,
                    tint = PlayerAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Gesture Feedback HUD
        AnimatedVisibility(
            visible = hudBadgeText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 74.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                hudIcon?.let { icon ->
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = PlayerAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = hudBadgeText.orEmpty(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Error Overlay
        AnimatedVisibility(
            visible = errorMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xE6181A22))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = errorMessage.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onBack) {
                    Text("Go Back", color = PlayerAccent)
                }
            }
        }

        PlayerControlsOverlay(
            visible = controlsVisible,
            isLoading = isBuffering && duration == 0L,
            isLocked = isLocked,
            isPlaying = isPlaying,
            isCasting = castStatus.isRunning && castStatus.videoUri == videoUri,
            title = mediaInfo.title,
            currentPositionMs = displayedPosition,
            totalDurationMs = duration,
            onBack = onBack,
            onCastClick = {
                val pos = controller.currentTime.value
                controller.pause()
                onCastClick(pos)
            },
            onTogglePlayPause = { controller.togglePlayPause() },
            onRewind10 = { controller.skipBackward(10_000L) },
            onForward10 = { controller.skipForward(10_000L) },
            onSeekPreview = { preview ->
                isUserSeeking = true
                seekPreviewMs = preview
            },
            onSeekCommit = {
                controller.seekTo(seekPreviewMs)
                onSeekCommitted?.invoke(seekPreviewMs, duration)
                isUserSeeking = false
            },
            onOpenCrop = { rightPanel = "crop" },
            onOpenSettings = {
                editingSubtitleAppearance = subtitleAppearance
                rightPanel = "settings"
            },
            onOpenAudioTracks = {
                controller.refreshTracks()
                rightPanel = "audio"
            },
            onOpenSubtitles = {
                controller.refreshTracks()
                rightPanel = "subtitles"
            },
            onEnterMiniPlayer = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runCatching {
                        activity?.enterPictureInPictureMode(
                            PictureInPictureParams.Builder()
                                .setAspectRatio(Rational(16, 9))
                                .build()
                        )
                    }
                }
            },
            onToggleLock = {
                isLocked = !isLocked
            },
            onUserInteraction = { bumpControls() }
        )

        if (rightPanel != null) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable { rightPanel = null }
            )
            AnimatedVisibility(
                visible = rightPanel != null,
                enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(280)) + fadeIn(tween(220)),
                exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(220)) + fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.48f)
                        .widthIn(min = 280.dp, max = 380.dp)
                        .clip(RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp))
                        .background(
                            Brush.horizontalGradient(listOf(Color(0xF51C1C20), Color(0xEE101012)))
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp))
                        .padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = when (rightPanel) {
                                    "audio" -> "AUDIO TRACKS"
                                    "subtitles" -> "SUBTITLES"
                                    "crop" -> "CROP / FRAME"
                                    else -> "PLAYER SETTINGS"
                                },
                                color = PlayerAccent,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                letterSpacing = 1.6.sp
                            )
                            Text("ZEVIO  •  CONFIGURATION", color = CastOnSurfaceMuted, fontSize = 10.sp, letterSpacing = 1.sp)
                        }
                        IconButton(onClick = { rightPanel = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close panel", tint = Color.White)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.14f)))
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    ) {
                        when (rightPanel) {
                            "audio" -> {
                                if (audioTracks.isEmpty()) {
                                    Text("Default audio track", color = CastOnSurfaceMuted, modifier = Modifier.padding(vertical = 14.dp))
                                } else audioTracks.forEach { track ->
                                    TrackRow(track.name, track.id == selectedAudioTrack) {
                                        controller.selectAudioTrack(track.id, track.name)
                                        VideoPlaybackPreferences.saveAudioTrack(context, videoUri, track)
                                        savedAudioTrack = com.example.castplayer.player.SavedAudioTrack(track.id, track.name)
                                    }
                                }
                            }
                            "subtitles" -> {
                                TrackRow("Off", selectedSubtitleTrack == -1) {
                                    controller.selectSubtitleTrack(-1)
                                    val off = com.example.castplayer.player.SavedSubtitleTrack(-1, "Off")
                                    VideoPlaybackPreferences.saveSubtitleTrack(context, videoUri, off)
                                    savedSubtitleTrack = off
                                }
                                subtitleTracks.filter { it.id != -1 }.forEach { track ->
                                    TrackRow(track.name, track.id == selectedSubtitleTrack) {
                                        controller.selectSubtitleTrack(track.id)
                                        val selected = com.example.castplayer.player.SavedSubtitleTrack(track.id, track.name)
                                        VideoPlaybackPreferences.saveSubtitleTrack(context, videoUri, selected)
                                        savedSubtitleTrack = selected
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = { subtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "*/*")) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Load subtitle file")
                                }
                            }
                            "crop" -> ASPECT_MODES.forEachIndexed { index, (scale, label) ->
                                TrackRow(label, aspectIndex == index) {
                                    aspectIndex = index
                                    controller.setVideoScale(scale)
                                    VideoPlaybackPreferences.saveAspectMode(context, videoUri, index)
                                    rightPanel = null
                                }
                            }
                            "settings" -> {
                                Text("PLAYBACK SPEED", color = PlayerAccent, fontSize = 11.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    PLAYBACK_SPEEDS.forEach { speed ->
                                        TextButton(
                                            onClick = { controller.setPlaybackRate(speed) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("${speed}×", color = if (kotlin.math.abs(playbackRate - speed) < 0.05f) PlayerAccent else Color.White, fontSize = 11.sp)
                                        }
                                    }
                                }
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.14f)).padding(top = 10.dp))
                                Text("SUBTITLE APPEARANCE", color = PlayerAccent, fontSize = 11.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 16.dp))
                                Text(
                                    "Changes preview automatically after a short pause. Playback resumes where it stopped.",
                                    color = CastOnSurfaceMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)
                                )
                                Text(
                                    "Sample subtitle · Zevio",
                                    color = Color(0xFF000000L or editingSubtitleAppearance.color.toLong()),
                                    fontSize = (editingSubtitleAppearance.size * 3.2f).sp,
                                    fontWeight = if (editingSubtitleAppearance.bold) FontWeight.Bold else FontWeight.Normal,
                                    fontStyle = if (editingSubtitleAppearance.italic) FontStyle.Italic else FontStyle.Normal,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.4f)).padding(12.dp)
                                )
                                PanelSlider("Subtitle size", "${editingSubtitleAppearance.size}", editingSubtitleAppearance.size.toFloat(), 1f..10f, 8) {
                                    editingSubtitleAppearance = editingSubtitleAppearance.copy(size = it.toInt())
                                }
                                Text("TEXT COLOUR", color = CastOnSurfaceMuted, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                                    listOf(0xFFFFFF, 0xFFFF00, 0x00FFFF, 0x00FF00).forEach { color ->
                                        val colorValue = Color(0xFF000000L or color.toLong())
                                        Box(
                                            Modifier.size(34.dp).clip(CircleShape).background(colorValue)
                                                .border(if (editingSubtitleAppearance.color == color) 2.dp else 1.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                                                .clickable { editingSubtitleAppearance = editingSubtitleAppearance.copy(color = color) }
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Bold", Modifier.weight(1f), color = Color.White)
                                    Checkbox(checked = editingSubtitleAppearance.bold, onCheckedChange = { editingSubtitleAppearance = editingSubtitleAppearance.copy(bold = it) })
                                    Text("Italic", color = Color.White)
                                    Checkbox(checked = editingSubtitleAppearance.italic, onCheckedChange = { editingSubtitleAppearance = editingSubtitleAppearance.copy(italic = it) })
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Black stroke", Modifier.weight(1f), color = Color.White)
                                    Checkbox(
                                        checked = editingSubtitleAppearance.outline > 0,
                                        onCheckedChange = { enabled ->
                                            editingSubtitleAppearance = editingSubtitleAppearance.copy(
                                                outline = if (enabled) editingSubtitleAppearance.outline.coerceAtLeast(1) else 0
                                            )
                                        }
                                    )
                                }
                                PanelSlider("Outline", "${editingSubtitleAppearance.outline}", editingSubtitleAppearance.outline.toFloat(), 0f..8f, 7) {
                                    editingSubtitleAppearance = editingSubtitleAppearance.copy(outline = it.toInt())
                                }
                                Text("STROKE COLOUR", color = CastOnSurfaceMuted, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                                    listOf(0x000000, 0xFFFFFF, 0xFF0000, 0x0000FF).forEach { color ->
                                        val colorValue = Color(0xFF000000L or color.toLong())
                                        Box(
                                            Modifier.size(34.dp).clip(CircleShape).background(colorValue)
                                                .border(if (editingSubtitleAppearance.outlineColor == color) 2.dp else 1.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                                                .clickable { editingSubtitleAppearance = editingSubtitleAppearance.copy(outlineColor = color) }
                                        )
                                    }
                                }
                                PanelSlider("Subtitle bottom offset · px", "${editingSubtitleAppearance.bottomMargin}", editingSubtitleAppearance.bottomMargin.toFloat(), 0f..500f, 49) {
                                    editingSubtitleAppearance = editingSubtitleAppearance.copy(bottomMargin = it.toInt())
                                }
                                Text("VIDEO IMAGE", color = PlayerAccent, fontSize = 11.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 18.dp))
                                Text(
                                    "100 is the normal image level.",
                                    color = CastOnSurfaceMuted,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                                PanelSlider("Brightness", "${editingSubtitleAppearance.brightness}%", editingSubtitleAppearance.brightness.toFloat(), 0f..200f, 39) {
                                    editingSubtitleAppearance = editingSubtitleAppearance.copy(brightness = it.toInt())
                                }
                                PanelSlider("Contrast", "${editingSubtitleAppearance.contrast}%", editingSubtitleAppearance.contrast.toFloat(), 0f..200f, 39) {
                                    editingSubtitleAppearance = editingSubtitleAppearance.copy(contrast = it.toInt())
                                }
                            }
                        }
                    }
                    if (rightPanel == "settings") {
                        TextButton(
                            onClick = {
                                val defaults = SubtitleAppearance()
                                resumePositionMs = controller.currentTime.value
                                VideoPlaybackPreferences.savePositionMs(context, videoUri, resumePositionMs, controller.duration.value)
                                shouldResumeAfterAppearanceChange = isPlaying
                                controller.audioTracks.value.firstOrNull { it.id == controller.selectedAudioTrack.value }?.let { track ->
                                    VideoPlaybackPreferences.saveAudioTrack(context, videoUri, track)
                                    savedAudioTrack = com.example.castplayer.player.SavedAudioTrack(track.id, track.name)
                                }
                                val subtitleId = controller.selectedSubtitleTrack.value
                                val selectedSubtitle = if (subtitleId == -1) {
                                    com.example.castplayer.player.SavedSubtitleTrack(-1, "Off")
                                } else controller.subtitleTracks.value.firstOrNull { it.id == subtitleId }?.let {
                                    com.example.castplayer.player.SavedSubtitleTrack(it.id, it.name)
                                }
                                selectedSubtitle?.let {
                                    VideoPlaybackPreferences.saveSubtitleTrack(context, videoUri, it)
                                    savedSubtitleTrack = it
                                }
                                subtitleAppearance = defaults
                                editingSubtitleAppearance = defaults
                                defaults.save(context)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Reset appearance to defaults", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelSlider(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(valueLabel, color = CastOnSurfaceMuted, fontSize = 11.sp)
        }
        Slider(
            value = value.coerceIn(valueRange),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = PlayerAccent,
                activeTrackColor = PlayerAccent,
                inactiveTrackColor = Color.White.copy(alpha = 0.18f)
            )
        )
    }
}

@Composable
private fun TrackRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (selected) PlayerAccent else Color.White,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "Selected",
                tint = PlayerAccent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
