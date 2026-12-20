package com.example.castplayer.server

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.castplayer.util.MediaUtils
import com.example.castplayer.util.NetworkEndpoint
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile

interface StreamSource {
    val title: String
    val mimeType: String
    val lengthBytes: Long
    val remoteUrl: String? get() = null
    val isBrowserCompatible: Boolean
        get() = MediaUtils.isBrowserLikelyCompatible(mimeType, title)

    fun openStream(startByte: Long, length: Long): InputStream
}

class FileStreamSource(
    private val file: File,
    override val title: String = file.name,
    override val mimeType: String = MediaUtils.detectMimeType(file.name)
) : StreamSource {
    override val lengthBytes: Long
        get() = file.length()

    override fun openStream(startByte: Long, length: Long): InputStream {
        val raf = RandomAccessFile(file, "r")
        raf.seek(startByte)
        return BoundedRandomAccessStream(raf, length)
    }
}

class UriStreamSource(
    private val context: Context,
    private val uri: Uri,
    override val title: String,
    override val mimeType: String,
    override val lengthBytes: Long
) : StreamSource {

    override fun openStream(startByte: Long, length: Long): InputStream {
        val pfd: ParcelFileDescriptor? = try {
            context.contentResolver.openFileDescriptor(uri, "r")
        } catch (_: Exception) {
            null
        }

        if (pfd != null) {
            val fis = FileInputStream(pfd.fileDescriptor)
            return try {
                if (startByte > 0L) {
                    fis.channel.position(startByte)
                }
                BoundedChannelStream(fis, pfd, length)
            } catch (_: Exception) {
                // Non-seekable descriptor fallback: close and fall back to InputStream skip
                try { fis.close() } catch (_: Exception) {}
                try { pfd.close() } catch (_: Exception) {}
                openSequentialFallback(startByte, length)
            }
        }

        return openSequentialFallback(startByte, length)
    }

    private fun openSequentialFallback(startByte: Long, length: Long): InputStream {
        val raw = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open stream for $uri")
        var remainingToSkip = startByte
        val skipBuf = ByteArray(16 * 1024)
        while (remainingToSkip > 0L) {
            val skipped = raw.skip(remainingToSkip)
            if (skipped > 0L) {
                remainingToSkip -= skipped
            } else {
                val read = raw.read(skipBuf, 0, minOf(skipBuf.size.toLong(), remainingToSkip).toInt())
                if (read == -1) break
                remainingToSkip -= read
            }
        }
        return BoundedInputStreamWrapper(raw, length)
    }
}

class RemoteStreamSource(
    override val remoteUrl: String,
    override val title: String,
    override val mimeType: String = MediaUtils.detectMimeType(remoteUrl)
) : StreamSource {
    override val lengthBytes: Long = -1L

    override fun openStream(startByte: Long, length: Long): InputStream {
        return ByteArray(0).inputStream()
    }
}

private class BoundedRandomAccessStream(
    private val raf: RandomAccessFile,
    private var remaining: Long
) : InputStream() {

    override fun read(): Int {
        if (remaining <= 0L) return -1
        return try {
            val b = raf.read()
            if (b != -1) remaining--
            b
        } catch (_: Exception) {
            -1
        }
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (remaining <= 0L) return -1
        val toRead = minOf(len.toLong(), remaining).toInt()
        return try {
            val read = raf.read(b, off, toRead)
            if (read != -1) remaining -= read
            read
        } catch (_: Exception) {
            -1
        }
    }

    override fun close() {
        try {
            raf.close()
        } catch (_: Exception) {
        }
    }
}

private class BoundedChannelStream(
    private val fis: FileInputStream,
    private val pfd: ParcelFileDescriptor,
    private var remaining: Long
) : InputStream() {

    override fun read(): Int {
        if (remaining <= 0L) return -1
        return try {
            val b = fis.read()
            if (b != -1) remaining--
            b
        } catch (_: Exception) {
            -1
        }
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (remaining <= 0L) return -1
        val toRead = minOf(len.toLong(), remaining).toInt()
        return try {
            val read = fis.read(b, off, toRead)
            if (read != -1) remaining -= read
            read
        } catch (_: Exception) {
            -1
        }
    }

    override fun close() {
        try {
            fis.close()
        } catch (_: Exception) {
        }
        try {
            pfd.close()
        } catch (_: Exception) {
        }
    }
}

private class BoundedInputStreamWrapper(
    private val delegate: InputStream,
    private var remaining: Long
) : InputStream() {

    override fun read(): Int {
        if (remaining <= 0L) return -1
        return try {
            val b = delegate.read()
            if (b != -1) remaining--
            b
        } catch (_: Exception) {
            -1
        }
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (remaining <= 0L) return -1
        val toRead = minOf(len.toLong(), remaining).toInt()
        return try {
            val read = delegate.read(b, off, toRead)
            if (read != -1) remaining -= read
            read
        } catch (_: Exception) {
            -1
        }
    }

    override fun close() {
        try {
            delegate.close()
        } catch (_: Exception) {
        }
    }
}

data class CastPlaybackState(
    val playing: Boolean = false,
    val timeMs: Long = 0L,
    val durationMs: Long = 0L,
    val rate: Float = 1.0f,
    val title: String = "",
    val mimeType: String = "video/mp4",
    val hasSubtitle: Boolean = false,
    val connectedClients: Int = 0,
    val forceSync: Boolean = false,
    val browserCompatible: Boolean = true,
    val streamUrl: String = "/video"
) {
    fun toJson(): String {
        val safeTitle = MediaUtils.escapeJson(title)
        val safeMime = MediaUtils.escapeJson(mimeType)
        val safeUrl = MediaUtils.escapeJson(streamUrl)
        return """{"playing":$playing,"time":$timeMs,"duration":$durationMs,"rate":$rate,"title":"$safeTitle","mimeType":"$safeMime","hasSubtitle":$hasSubtitle,"clients":$connectedClients,"forceSync":$forceSync,"browserCompatible":$browserCompatible,"streamUrl":"$safeUrl"}"""
    }
}

data class CastSessionStatus(
    val isRunning: Boolean = false,
    val port: Int = 8080,
    val endpoints: List<NetworkEndpoint> = emptyList(),
    val primaryIp: String = "127.0.0.1",
    val videoTitle: String = "",
    val videoUri: Uri? = null,
    val isPlaying: Boolean = false,
    val currentTimeMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackRate: Float = 1.0f,
    val connectedClients: Int = 0,
    val hasSubtitle: Boolean = false,
    val subtitleName: String? = null,
    val browserCompatible: Boolean = true,
    val errorMessage: String? = null
) {
    val primaryUrl: String
        get() = "http://$primaryIp:$port"
}
