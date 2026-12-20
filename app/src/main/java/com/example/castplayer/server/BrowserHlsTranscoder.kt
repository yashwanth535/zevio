package com.example.castplayer.server

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Produces a rolling HLS stream with LibVLC's streaming output pipeline.
 * The source is decoded incrementally; it is never copied into an in-memory file.
 */
class BrowserHlsTranscoder(
    context: Context,
    private val sourceUri: Uri,
    private val outputDir: File
) {
    private val appContext = context.applicationContext
    private val started = AtomicBoolean(false)
    @Volatile private var libVlc: LibVLC? = null
    @Volatile private var player: MediaPlayer? = null
    @Volatile private var sourceDescriptor: ParcelFileDescriptor? = null
    @Volatile var failure: String? = null
        private set


    val playlist: File get() = File(outputDir, "playlist.m3u8")

    @Synchronized
    fun start() {
        if (!started.compareAndSet(false, true)) return
        try {
            outputDir.deleteRecursively()
            if (!outputDir.mkdirs() && !outputDir.isDirectory) {
                throw IllegalStateException("Cannot create browser stream cache")
            }
            val vlc = LibVLC(appContext, arrayListOf("--aout=dummy", "--no-video-title-show", "--network-caching=300", "--verbose=2"))
            val mediaPlayer = MediaPlayer(vlc)
            mediaPlayer.setEventListener { event ->
                when (event.type) {
                    MediaPlayer.Event.Opening -> Log.i(TAG, "Opening source for browser HLS")
                    MediaPlayer.Event.Playing -> Log.i(TAG, "LibVLC browser HLS output is playing")
                    MediaPlayer.Event.Buffering -> Log.d(TAG, "LibVLC HLS source buffering: ${event.buffering}%")
                    MediaPlayer.Event.EncounteredError -> {
                        failure = "LibVLC could not create browser HLS output. Check the LibVLC logs for sout/encoder errors."
                        Log.e(TAG, failure!!)
                    }
                    MediaPlayer.Event.EndReached -> Log.i(TAG, "LibVLC browser HLS source reached end")
                    else -> Unit
                }
            }
            val output = outputDir.absolutePath.replace("\\", "/").replace(" ", "\\ ")
            // The target case is usually H.264 video inside MKV with E-AC-3/AC-3
            // audio. Copy H.264 packets and only encode audio to AAC; this avoids
            // the expensive and often unsupported software video encoder on phones.
            val sout = ":sout=#transcode{vcodec=copy,acodec=mp4a,ab=160,channels=2,samplerate=44100}:std{access=livehttp{seglen=3,delsegs=false,numsegs=100000,index=$output/playlist.m3u8,index-url=segment-########.ts},mux=ts{use-key-frames},dst=$output/segment-########.ts}"
            Log.i(TAG, "Starting HLS sout; source=${sourceUri.scheme}, output=$output")
            val sourceMedia = if (sourceUri.scheme == "content") {
                val descriptor = appContext.contentResolver.openFileDescriptor(sourceUri, "r")
                    ?: throw IllegalStateException("Cannot open the selected video for server transcoding")
                sourceDescriptor = descriptor
                Media(vlc, descriptor.fileDescriptor)
            } else {
                Media(vlc, sourceUri)
            }
            val media = sourceMedia.apply {
                addOption(sout)
                addOption(":sout-keep")
                addOption(":no-sout-all")
            }
            mediaPlayer.media = media
            media.release()
            libVlc = vlc
            player = mediaPlayer
            mediaPlayer.play()
        } catch (error: Exception) {
            failure = error.message ?: "Could not start the browser transcoder."
            started.set(false)
            release()
            Log.e(TAG, "Browser HLS transcode failed to start", error)
        }
    }

    @Synchronized
    fun release() {
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        try { sourceDescriptor?.close() } catch (_: Exception) {}
        try { libVlc?.release() } catch (_: Exception) {}
        player = null
        sourceDescriptor = null
        libVlc = null
        try { outputDir.deleteRecursively() } catch (_: Exception) {}
    }

    companion object { private const val TAG = "BrowserHlsTranscoder" }
}
