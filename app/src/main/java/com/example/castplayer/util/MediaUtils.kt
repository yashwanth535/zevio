package com.example.castplayer.util

import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class ByteRangeResult {
    data class Valid(val start: Long, val end: Long) : ByteRangeResult() {
        val contentLength: Long get() = end - start + 1
    }
    data object Unsatisfiable : ByteRangeResult()
}

object MediaUtils {

    private val extensionMimeMap = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "mov" to "video/quicktime",
        "avi" to "video/x-msvideo",
        "wmv" to "video/x-ms-wmv",
        "flv" to "video/x-flv",
        "3gp" to "video/3gpp",
        "ts" to "video/mp2t",
        "m2ts" to "video/mp2t",
        "mpg" to "video/mpeg",
        "mpeg" to "video/mpeg",
        "ogv" to "video/ogg",
        "m3u8" to "application/vnd.apple.mpegurl",
        "mp3" to "audio/mpeg",
        "aac" to "audio/aac",
        "m4a" to "audio/mp4",
        "ogg" to "audio/ogg",
        "vtt" to "text/vtt",
        "srt" to "text/plain"
    )

    fun detectMimeType(fileNameOrPath: String?, resolverMimeType: String? = null): String {
        val ext = fileNameOrPath
            ?.substringBefore('?')
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.ROOT)
            .orEmpty()

        val mapped = extensionMimeMap[ext]
        if (mapped != null) return mapped

        if (!resolverMimeType.isNullOrBlank() && resolverMimeType != "application/octet-stream") {
            return resolverMimeType
        }
        return "video/mp4"
    }

    fun isBrowserLikelyCompatible(mimeType: String, fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in setOf("mp4", "m4v", "webm", "ogg", "ogv", "mov") ||
            mimeType in setOf("video/mp4", "video/webm", "video/ogg")
    }

    fun parseByteRange(rangeHeader: String?, fileLength: Long): ByteRangeResult? {
        if (rangeHeader.isNullOrBlank() || fileLength <= 0L) return null
        val trimmed = rangeHeader.trim()
        if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null

        val spec = trimmed.substringAfter("=").substringBefore(",").trim()
        val dashIndex = spec.indexOf('-')
        if (dashIndex < 0) return ByteRangeResult.Unsatisfiable

        val startPart = spec.substring(0, dashIndex).trim()
        val endPart = spec.substring(dashIndex + 1).trim()

        return if (startPart.isEmpty()) {
            // Suffix range: bytes=-500
            val suffixLength = endPart.toLongOrNull() ?: return ByteRangeResult.Unsatisfiable
            if (suffixLength <= 0L) return ByteRangeResult.Unsatisfiable
            val start = (fileLength - suffixLength).coerceAtLeast(0L)
            ByteRangeResult.Valid(start = start, end = fileLength - 1)
        } else {
            val start = startPart.toLongOrNull() ?: return ByteRangeResult.Unsatisfiable
            if (start < 0L || start >= fileLength) return ByteRangeResult.Unsatisfiable
            val end = if (endPart.isEmpty()) {
                fileLength - 1
            } else {
                val parsedEnd = endPart.toLongOrNull() ?: return ByteRangeResult.Unsatisfiable
                parsedEnd.coerceAtMost(fileLength - 1)
            }
            if (end < start) return ByteRangeResult.Unsatisfiable
            ByteRangeResult.Valid(start = start, end = end)
        }
    }

    fun convertSrtToVtt(rawContent: String): String {
        val cleaned = rawContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()

        if (cleaned.startsWith("WEBVTT")) {
            return cleaned + "\n"
        }

        val timestampRegex = Regex(
            """(\d{1,2}:\d{2}:\d{2})[,.](\d{3})\s*-->\s*(\d{1,2}:\d{2}:\d{2})[,.](\d{3})(.*)"""
        )

        val blocks = cleaned.split(Regex("""\n{2,}"""))
        val out = StringBuilder("WEBVTT\n\n")

        for (block in blocks) {
            val lines = block.lines().dropWhile { it.isBlank() }
            if (lines.isEmpty()) continue

            val firstLine = lines.first().trim()
            val startIdx = if (firstLine.all { it.isDigit() } && lines.size > 1) 1 else 0
            val cueLines = lines.drop(startIdx)
            if (cueLines.isEmpty()) continue

            for ((index, line) in cueLines.withIndex()) {
                if (index == 0) {
                    val match = timestampRegex.matchEntire(line.trim())
                    if (match != null) {
                        val (sHms, sMs, eHms, eMs, settings) = match.destructured
                        val padStart = if (sHms.length == 7) "0$sHms" else sHms
                        val padEnd = if (eHms.length == 7) "0$eHms" else eHms
                        out.append("$padStart.$sMs --> $padEnd.$eMs$settings\n")
                    } else {
                        out.append(line).append('\n')
                    }
                } else {
                    out.append(line).append('\n')
                }
            }
            out.append('\n')
        }
        return out.toString()
    }

    fun formatDuration(millis: Long): String {
        if (millis <= 0L) return "0:00"
        val totalSeconds = millis / 1000L
        val hours = TimeUnit.SECONDS.toHours(totalSeconds)
        val minutes = TimeUnit.SECONDS.toMinutes(totalSeconds) % 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length + 16)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }
}
