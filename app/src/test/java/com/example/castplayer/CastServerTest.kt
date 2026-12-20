package com.example.castplayer

import com.example.castplayer.server.CastMediaController
import com.example.castplayer.server.CastServer
import com.example.castplayer.server.FileStreamSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private class FakeCastController : CastMediaController {
    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying

    private val _currentTime = MutableStateFlow(0L)
    override val currentTime: StateFlow<Long> = _currentTime

    private val _duration = MutableStateFlow(120_000L)
    override val duration: StateFlow<Long> = _duration

    private val _playbackRate = MutableStateFlow(1.0f)
    override val playbackRate: StateFlow<Float> = _playbackRate

    override fun play() {
        _isPlaying.value = true
    }

    override fun pause() {
        _isPlaying.value = false
    }

    override fun seekTo(timeMs: Long) {
        _currentTime.value = timeMs
    }

    override fun setPlaybackRate(rate: Float) {
        _playbackRate.value = rate
    }
}

class CastServerTest {

    private lateinit var tempFile: File
    private lateinit var payload: ByteArray
    private lateinit var server: CastServer
    private var port: Int = 0

    @Before
    fun setUp() {
        payload = ByteArray(256) { idx -> idx.toByte() }
        tempFile = File.createTempFile("cast_test_", ".mp4").apply {
            writeBytes(payload)
            deleteOnExit()
        }
        val controller = FakeCastController()
        val (started, boundPort) = CastServer.startWithFallback(
            streamSource = FileStreamSource(tempFile, title = "Sample.mp4"),
            controller = controller,
            preferredPort = 18080,
            maxAttempts = 20
        )
        server = started
        port = boundPort
    }

    @After
    fun tearDown() {
        server.stopServer()
        tempFile.delete()
    }

    @Test
    fun rootAndApiEndpointsServeExpectedResponses() {
        val htmlConn = (URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection)
        assertEquals(200, htmlConn.responseCode)
        val html = htmlConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue(html.contains("CastPlayer"))
        htmlConn.disconnect()

        val infoConn = (URL("http://127.0.0.1:$port/api/info").openConnection() as HttpURLConnection)
        assertEquals(200, infoConn.responseCode)
        val infoJson = infoConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue(infoJson.contains("\"title\":\"Sample.mp4\""))
        assertTrue(infoJson.contains("\"sizeBytes\":256"))
        infoConn.disconnect()

        val stateConn = (URL("http://127.0.0.1:$port/api/state").openConnection() as HttpURLConnection)
        assertEquals(200, stateConn.responseCode)
        val stateJson = stateConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue(stateJson.contains("\"duration\":120000"))
        stateConn.disconnect()
    }

    @Test
    fun videoEndpointSupportsFullRangeHeadAndUnsatisfiableRequests() {
        // Full GET
        val fullConn = (URL("http://127.0.0.1:$port/video").openConnection() as HttpURLConnection)
        assertEquals(200, fullConn.responseCode)
        assertEquals("bytes", fullConn.getHeaderField("Accept-Ranges"))
        val fullBytes = fullConn.inputStream.use { it.readBytes() }
        assertArrayEquals(payload, fullBytes)
        fullConn.disconnect()

        // Partial Range GET
        val rangeConn = (URL("http://127.0.0.1:$port/video").openConnection() as HttpURLConnection).apply {
            setRequestProperty("Range", "bytes=10-29")
        }
        assertEquals(206, rangeConn.responseCode)
        assertEquals("bytes 10-29/256", rangeConn.getHeaderField("Content-Range"))
        val slice = rangeConn.inputStream.use { it.readBytes() }
        assertArrayEquals(payload.copyOfRange(10, 30), slice)
        rangeConn.disconnect()

        // HEAD request
        val headConn = (URL("http://127.0.0.1:$port/video").openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
        }
        assertEquals(200, headConn.responseCode)
        assertEquals("256", headConn.getHeaderField("Content-Length"))
        headConn.disconnect()

        // Out-of-bounds Range
        val badConn = (URL("http://127.0.0.1:$port/video").openConnection() as HttpURLConnection).apply {
            setRequestProperty("Range", "bytes=999-")
        }
        assertEquals(416, badConn.responseCode)
        assertEquals("bytes */256", badConn.getHeaderField("Content-Range"))
        badConn.disconnect()
    }

    @Test
    fun subtitleEndpointReflectsDynamicSubtitleUpdates() {
        val missingConn = (URL("http://127.0.0.1:$port/subtitle").openConnection() as HttpURLConnection)
        assertEquals(404, missingConn.responseCode)
        missingConn.disconnect()

        server.updateSubtitleVtt("WEBVTT\n\n00:00:00.000 --> 00:00:02.000\nTest")
        val vttConn = (URL("http://127.0.0.1:$port/subtitle").openConnection() as HttpURLConnection)
        assertEquals(200, vttConn.responseCode)
        val vttBody = vttConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue(vttBody.contains("WEBVTT"))
        vttConn.disconnect()
    }
}
