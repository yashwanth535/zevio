package com.example.castplayer.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.castplayer.util.MediaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LocalVideo(
    val id: Long,
    val uri: Uri,
    val title: String,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val bucketName: String,
    val dateModifiedSec: Long,
    val mimeType: String,
    val filePath: String?
) {
    val resolutionLabel: String
        get() = when {
            height >= 2160 -> "4K"
            height >= 1440 -> "1440p"
            height >= 1080 -> "1080p"
            height >= 720 -> "720p"
            height >= 480 -> "480p"
            height > 0 -> "${width}x${height}"
            else -> ""
        }
}

data class ResolvedMediaInfo(
    val uri: Uri,
    val title: String,
    val mimeType: String,
    val sizeBytes: Long,
    val directFile: File?,
    val sidecarSubtitleFile: File?,
    val isRemoteUrl: Boolean
)

class MediaRepository(private val context: Context) {

    suspend fun loadLocalVideos(): List<LocalVideo> = withContext(Dispatchers.IO) {
        val videos = mutableListOf<LocalVideo>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATA
        )

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

        try {
            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol).orEmpty() else ""
                    val title = rawTitle.ifBlank { displayName.substringBeforeLast('.') }.ifBlank { "Video $id" }
                    val durationMs = if (durCol >= 0) cursor.getLong(durCol) else 0L
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty().ifBlank { "Videos" } else "Videos"
                    val dateModified = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    val resolverMime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null

                    if (sizeBytes <= 0L) continue

                    videos.add(
                        LocalVideo(
                            id = id,
                            uri = contentUri,
                            title = title,
                            displayName = displayName.ifBlank { title },
                            durationMs = durationMs,
                            sizeBytes = sizeBytes,
                            width = width,
                            height = height,
                            bucketName = bucket,
                            dateModifiedSec = dateModified,
                            mimeType = MediaUtils.detectMimeType(displayName.ifBlank { filePath }, resolverMime),
                            filePath = filePath
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet
        } catch (_: Exception) {
            // Ignore malformed rows
        }

        videos
    }

    suspend fun resolveMediaInfo(uri: Uri): ResolvedMediaInfo = withContext(Dispatchers.IO) {
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "http" || scheme == "https" || scheme == "rtsp") {
            val name = uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "Network Stream"
            return@withContext ResolvedMediaInfo(
                uri = uri,
                title = name,
                mimeType = MediaUtils.detectMimeType(name, null),
                sizeBytes = -1L,
                directFile = null,
                sidecarSubtitleFile = null,
                isRemoteUrl = true
            )
        }

        var displayName = uri.lastPathSegment ?: "video.mp4"
        var sizeBytes = -1L
        var filePath: String? = if (scheme == "file") uri.path else null
        val resolverMime = try {
            context.contentResolver.getType(uri)
        } catch (_: Exception) {
            null
        }

        if (scheme == "content") {
            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) {
                            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }
            } catch (_: Exception) {
            }

            if (filePath == null) {
                try {
                    context.contentResolver.query(
                        uri,
                        arrayOf(MediaStore.Video.Media.DATA),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val dataIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                            if (dataIdx >= 0) {
                                filePath = cursor.getString(dataIdx)
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }

            if (sizeBytes <= 0L) {
                try {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        if (afd.length > 0L) sizeBytes = afd.length
                    }
                } catch (_: Exception) {
                }
            }
        }

        val directFile = filePath?.let { File(it) }?.takeIf { it.exists() && it.canRead() }
        if (directFile != null && sizeBytes <= 0L) {
            sizeBytes = directFile.length()
        }
        val sidecarSub = directFile?.let { findAdjacentSubtitle(it) }

        ResolvedMediaInfo(
            uri = uri,
            title = displayName,
            mimeType = MediaUtils.detectMimeType(displayName, resolverMime),
            sizeBytes = sizeBytes,
            directFile = directFile,
            sidecarSubtitleFile = sidecarSub,
            isRemoteUrl = false
        )
    }

    fun findAdjacentSubtitle(videoFile: File): File? {
        val parent = videoFile.parentFile ?: return null
        val baseName = videoFile.nameWithoutExtension
        val candidates = listOf("$baseName.vtt", "$baseName.srt", "$baseName.en.vtt", "$baseName.en.srt")
        return candidates
            .map { File(parent, it) }
            .firstOrNull { it.exists() && it.canRead() }
    }
}
