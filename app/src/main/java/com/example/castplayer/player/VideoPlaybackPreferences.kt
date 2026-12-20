package com.example.castplayer.player

import android.content.Context
import android.net.Uri
import java.security.MessageDigest

data class SavedAudioTrack(val id: Int, val name: String)
typealias SavedSubtitleTrack = SavedAudioTrack

object VideoPlaybackPreferences {
    private const val PREFS_NAME = "video_playback_preferences"

    private fun prefix(uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(uri.toString().toByteArray(Charsets.UTF_8))
        return "video_" + digest.take(12).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    fun loadAudioTrack(context: Context, uri: Uri): SavedAudioTrack? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = prefix(uri)
        if (!prefs.contains("$key.audio_id")) return null
        return SavedAudioTrack(
            id = prefs.getInt("$key.audio_id", -1),
            name = prefs.getString("$key.audio_name", "").orEmpty()
        )
    }

    fun saveAudioTrack(context: Context, uri: Uri, track: MediaTrackInfo) {
        val key = prefix(uri)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt("$key.audio_id", track.id)
            .putString("$key.audio_name", track.name)
            .apply()
    }

    fun loadSubtitleTrack(context: Context, uri: Uri): SavedSubtitleTrack? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = prefix(uri)
        if (!prefs.contains("$key.subtitle_id")) return null
        return SavedSubtitleTrack(
            id = prefs.getInt("$key.subtitle_id", -1),
            name = prefs.getString("$key.subtitle_name", "").orEmpty()
        )
    }

    fun saveSubtitleTrack(context: Context, uri: Uri, track: SavedSubtitleTrack) {
        val key = prefix(uri)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt("$key.subtitle_id", track.id)
            .putString("$key.subtitle_name", track.name)
            .apply()
    }

    fun loadAspectMode(context: Context, uri: Uri): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt("${prefix(uri)}.aspect", 0)

    fun saveAspectMode(context: Context, uri: Uri, index: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt("${prefix(uri)}.aspect", index.coerceAtLeast(0))
            .apply()
    }

    fun loadPositionMs(context: Context, uri: Uri): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("${prefix(uri)}.position_ms", 0L).coerceAtLeast(0L)

    fun savePositionMs(context: Context, uri: Uri, positionMs: Long, durationMs: Long = 0L) {
        // Start completed videos from the beginning when opened again.
        val positionToSave = if (durationMs > 0L && positionMs >= durationMs - 10_000L) 0L
        else positionMs.coerceAtLeast(0L)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putLong("${prefix(uri)}.position_ms", positionToSave)
            .apply()
    }
}
