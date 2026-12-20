package com.example.castplayer

import android.net.Uri
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.appcompat.app.AppCompatActivity
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer

class FastVideoActivity : AppCompatActivity(), SurfaceHolder.Callback {

    private lateinit var surfaceView: SurfaceView
    private var libVLC: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null

    // Replace with your video URL or local file path
    private val videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        surfaceView = SurfaceView(this)
        setContentView(surfaceView)
        surfaceView.holder.addCallback(this)

        // Ultra-low latency options
        val options = arrayListOf(
            "--vout=android-display",
            "--avcodec-hw=any",
            "--network-caching=150",
            "--file-caching=0",
            "--live-caching=150",
            "--clock-jitter=0",
            "--clock-synchro=0",
            "--no-sub-autodetect-file",
            "--no-osd",
            "--no-stats",
            "--fast-seek",
            "--drop-late-frames",
            "--skip-frames"
        )

        libVLC = LibVLC(this, options)
        mediaPlayer = MediaPlayer(libVLC)
    }

    private fun startPlayback() {
        val player = mediaPlayer ?: return
        val vout = player.vlcVout

        if (!vout.areViewsAttached()) {
            vout.setVideoView(surfaceView)
            vout.setWindowSize(surfaceView.width, surfaceView.height)
            vout.attachViews()
        }

        val media = Media(libVLC, Uri.parse(videoUrl)).apply {
            addOption(":network-caching=150")
            addOption(":codec=all")
        }

        player.media = media
        media.release()
        player.play()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        startPlayback()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        mediaPlayer?.vlcVout?.setWindowSize(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        mediaPlayer?.vlcVout?.detachViews()
    }

    override fun onStop() {
        super.onStop()
        mediaPlayer?.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaPlayer?.release()
        libVLC?.release()
    }
}