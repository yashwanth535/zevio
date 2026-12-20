package com.example.castplayer

import com.example.castplayer.util.ByteRangeResult
import com.example.castplayer.util.MediaUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaUtilsTest {

    @Test
    fun parseByteRange_handlesOpenBoundedAndSuffixRanges() {
        assertEquals(
            ByteRangeResult.Valid(0L, 999L),
            MediaUtils.parseByteRange("bytes=0-", 1000L)
        )
        assertEquals(
            ByteRangeResult.Valid(100L, 249L),
            MediaUtils.parseByteRange("bytes=100-249", 1000L)
        )
        assertEquals(
            ByteRangeResult.Valid(900L, 999L),
            MediaUtils.parseByteRange("bytes=900-5000", 1000L)
        )
        assertEquals(
            ByteRangeResult.Valid(750L, 999L),
            MediaUtils.parseByteRange("bytes=-250", 1000L)
        )
        assertEquals(
            ByteRangeResult.Valid(0L, 999L),
            MediaUtils.parseByteRange("bytes=-2000", 1000L)
        )
    }

    @Test
    fun parseByteRange_rejectsUnsatisfiableAndMalformedRanges() {
        assertEquals(ByteRangeResult.Unsatisfiable, MediaUtils.parseByteRange("bytes=1000-", 1000L))
        assertEquals(ByteRangeResult.Unsatisfiable, MediaUtils.parseByteRange("bytes=500-200", 1000L))
        assertEquals(ByteRangeResult.Unsatisfiable, MediaUtils.parseByteRange("bytes=-0", 1000L))
        assertNull(MediaUtils.parseByteRange(null, 1000L))
        assertNull(MediaUtils.parseByteRange("items=0-10", 1000L))
    }

    @Test
    fun detectMimeType_recognizesContainersAndFallsBackCleanly() {
        assertEquals("video/mp4", MediaUtils.detectMimeType("movie.mp4"))
        assertEquals("video/x-matroska", MediaUtils.detectMimeType("episode.MKV"))
        assertEquals("video/webm", MediaUtils.detectMimeType("clip.webm"))
        assertEquals("video/quicktime", MediaUtils.detectMimeType("phone.mov"))
        assertEquals("video/x-msvideo", MediaUtils.detectMimeType("old.avi"))
        assertEquals("video/mp4", MediaUtils.detectMimeType("unknown", "application/octet-stream"))
        assertEquals("video/3gpp", MediaUtils.detectMimeType("unknown", "video/3gpp"))
    }

    @Test
    fun convertSrtToVtt_convertsTimestampsAndPreservesExistingVtt() {
        val srt = """
            1
            00:00:01,250 --> 00:00:04,500
            Hello CastPlayer!

            2
            0:01:10,000 --> 0:01:12,000
            Second line
        """.trimIndent()

        val vtt = MediaUtils.convertSrtToVtt(srt)
        assertTrue(vtt.startsWith("WEBVTT\n\n"))
        assertTrue(vtt.contains("00:00:01.250 --> 00:00:04.500"))
        assertTrue(vtt.contains("00:01:10.000 --> 00:01:12.000"))
        assertTrue(vtt.contains("Hello CastPlayer!"))
        assertFalse(vtt.contains("\n1\n"))

        val alreadyVtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi"
        assertTrue(MediaUtils.convertSrtToVtt(alreadyVtt).startsWith("WEBVTT"))
    }

    @Test
    fun formattingAndEscapingWorkAsExpected() {
        assertEquals("0:00", MediaUtils.formatDuration(0L))
        assertEquals("1:05", MediaUtils.formatDuration(65_000L))
        assertEquals("1:01:05", MediaUtils.formatDuration(3_665_000L))
        assertEquals("1.50 GB", MediaUtils.formatFileSize((1.5 * 1024 * 1024 * 1024).toLong()))
        assertEquals("a\\\"b\\nc", MediaUtils.escapeJson("a\"b\nc"))
    }
}
