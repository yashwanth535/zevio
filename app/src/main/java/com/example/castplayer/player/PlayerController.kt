package com.example.castplayer.player

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File

data class MediaTrackInfo(
    val id: Int,
    val name: String
)

class PlayerController(
    private val context: Context,
    private val sourceUri: Uri? = null,
    private val directFile: File? = null,
    private val initialPositionMs: Long = 0L,
    private val mutedByDefault: Boolean = false,
    private val subtitleOptions: List<String> = emptyList(),
    vlcOptions: ArrayList<String> = arrayListOf(
        "--avcodec-hw=any",
        "--network-caching=300",
        "--no-drop-late-frames",
        "--no-skip-frames"
    )
) {
    companion object {
        private const val TAG = "PlayerController"
    }

    constructor(context: Context, videoFile: File) : this(
        context = context,
        sourceUri = Uri.fromFile(videoFile),
        directFile = videoFile
    )

    private val libVLC = LibVLC(context, vlcOptions)
    private val player = MediaPlayer(libVLC)
    private var openPfd: ParcelFileDescriptor? = null
    private var preferredAudioTrack: MediaTrackInfo? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _currentTime = MutableStateFlow(initialPositionMs.coerceAtLeast(0L))
    val currentTime: StateFlow<Long> = _currentTime.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    private val _playbackRate = MutableStateFlow(1.0f)
    val playbackRate: StateFlow<Float> = _playbackRate.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<MediaTrackInfo>>(emptyList())
    val audioTracks: StateFlow<List<MediaTrackInfo>> = _audioTracks.asStateFlow()

    private val _selectedAudioTrack = MutableStateFlow(-1)
    val selectedAudioTrack: StateFlow<Int> = _selectedAudioTrack.asStateFlow()

    private val _subtitleTracks = MutableStateFlow<List<MediaTrackInfo>>(emptyList())
    val subtitleTracks: StateFlow<List<MediaTrackInfo>> = _subtitleTracks.asStateFlow()

    private val _selectedSubtitleTrack = MutableStateFlow(-1)
    val selectedSubtitleTrack: StateFlow<Int> = _selectedSubtitleTrack.asStateFlow()

    private var appliedInitialSeek = false

    init {
        if (mutedByDefault) {
            player.volume = 0
        }

        player.setEventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Playing -> {
                    _isPlaying.value = true
                    _isBuffering.value = false
                    _errorMessage.value = null
                    if (!appliedInitialSeek && initialPositionMs > 0L) {
                        appliedInitialSeek = true
                        player.time = initialPositionMs
                        _currentTime.value = initialPositionMs
                    }
                    refreshTracks()
                }
                MediaPlayer.Event.Paused -> {
                    _isPlaying.value = false
                }
                MediaPlayer.Event.Stopped -> {
                    _isPlaying.value = false
                    _isBuffering.value = false
                }
                MediaPlayer.Event.EndReached -> {
                    _isPlaying.value = false
                    _isBuffering.value = false
                }
                MediaPlayer.Event.Buffering -> {
                    _isBuffering.value = event.buffering < 100f && !_isPlaying.value
                }
                MediaPlayer.Event.EncounteredError -> {
                    _isPlaying.value = false
                    _isBuffering.value = false
                    _errorMessage.value = "Playback error: this format or source could not be opened."
                }
                MediaPlayer.Event.LengthChanged -> {
                    if (event.lengthChanged > 0L) {
                        _duration.value = event.lengthChanged
                    }
                    refreshTracks()
                }
                MediaPlayer.Event.TimeChanged -> {
                    _currentTime.value = event.timeChanged
                }
                MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESDeleted -> {
                    refreshTracks()
                }
            }
        }

        loadMedia()
    }

    private fun loadMedia() {
        try {
            val media: Media = when {
                directFile != null && directFile.exists() && directFile.canRead() -> {
                    Media(libVLC, directFile.absolutePath)
                }
                sourceUri != null && sourceUri.scheme == "content" -> {
                    val pfd = context.contentResolver.openFileDescriptor(sourceUri, "r")
                    if (pfd != null) {
                        openPfd = pfd
                        Media(libVLC, pfd.fileDescriptor)
                    } else {
                        Media(libVLC, sourceUri)
                    }
                }
                sourceUri != null -> {
                    Media(libVLC, sourceUri)
                }
                else -> {
                    _errorMessage.value = "No media source provided."
                    return
                }
            }

            if (mutedByDefault) {
                media.addOption(":no-audio")
            }
            subtitleOptions.forEach { option ->
                media.addOption(if (option.startsWith("--")) ":${option.removePrefix("--")}" else option)
            }

            player.media = media
            media.release()

            if (mutedByDefault) {
                player.volume = 0
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load media", e)
            _errorMessage.value = e.message ?: "Unable to open video source."
        }
    }

    fun attachVideoLayout(layout: VLCVideoLayout) {
        try {
            if (!player.vlcVout.areViewsAttached()) {
                player.attachViews(layout, null, false, false)
            }
            player.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
        } catch (e: Exception) {
            Log.e(TAG, "attachVideoLayout error", e)
        }
    }

    fun detachVideoLayout() {
        try {
            player.detachViews()
        } catch (e: Exception) {
            Log.e(TAG, "detachVideoLayout error", e)
        }
    }

    fun refreshTracks() {
        try {
            val audio = player.audioTracks?.map {
                MediaTrackInfo(it.id, it.name ?: "Audio ${it.id}")
            }.orEmpty()
            _audioTracks.value = audio
            val preferred = preferredAudioTrack?.let { wanted ->
                audio.firstOrNull { it.name.equals(wanted.name, ignoreCase = true) }
                    ?: audio.firstOrNull { it.id == wanted.id }
            }
            if (preferred != null && player.audioTrack != preferred.id) {
                player.audioTrack = preferred.id
            }
            _selectedAudioTrack.value = player.audioTrack

            val subs = player.spuTracks?.map {
                MediaTrackInfo(it.id, it.name ?: "Subtitle ${it.id}")
            }.orEmpty()
            _subtitleTracks.value = subs
            _selectedSubtitleTrack.value = player.spuTrack
        } catch (_: Exception) {
        }
    }

    fun selectAudioTrack(trackId: Int, trackName: String? = null) {
        if (trackName != null) preferredAudioTrack = MediaTrackInfo(trackId, trackName)
        player.audioTrack = trackId
        _selectedAudioTrack.value = trackId
    }

    fun selectSubtitleTrack(trackId: Int) {
        player.spuTrack = trackId
        _selectedSubtitleTrack.value = trackId
    }

    fun addExternalSubtitle(subtitleUri: Uri) {
        try {
            player.addSlave(IMedia.Slave.Type.Subtitle, subtitleUri, true)
            refreshTracks()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add external subtitle", e)
        }
    }

    fun setVideoScale(scaleType: MediaPlayer.ScaleType) {
        player.videoScale = scaleType
    }

    fun play() {
        if (!player.isPlaying) {
            player.play()
        }
    }

    fun pause() {
        if (player.isPlaying) {
            player.pause()
        }
    }

    fun togglePlayPause() {
        if (player.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    fun seekTo(timeMs: Long) {
        val duration = _duration.value
        val newTime = timeMs.coerceIn(
            0L,
            if (duration > 0L) duration else Long.MAX_VALUE
        )
        _currentTime.value = newTime
        player.time = newTime
    }

    fun skipForward(deltaMs: Long = 10_000L) {
        seekTo(_currentTime.value + deltaMs)
    }

    fun skipBackward(deltaMs: Long = 10_000L) {
        seekTo(_currentTime.value - deltaMs)
    }

    fun setPlaybackRate(rate: Float) {
        val clamped = rate.coerceIn(0.25f, 3.0f)
        player.rate = clamped
        _playbackRate.value = clamped
    }

    fun setVolume(volume: Float) {
        val targetVolume = (volume * 100).toInt().coerceIn(0, 100)
        player.volume = targetVolume
    }

    fun getVolume(): Float {
        return (player.volume.coerceIn(0, 100)) / 100f
    }

    fun release() {
        try {
            player.setEventListener(null)
            player.stop()
            player.detachViews()
            player.release()
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing MediaPlayer", e)
        }
        try {
            libVLC.release()
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing LibVLC", e)
        }
        try {
            openPfd?.close()
            openPfd = null
        } catch (_: Exception) {
        }
    }
}
