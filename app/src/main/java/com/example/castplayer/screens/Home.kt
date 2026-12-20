package com.example.castplayer.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.IntentSenderRequest
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.castplayer.data.LocalVideo
import com.example.castplayer.R
import com.example.castplayer.data.MediaRepository
import com.example.castplayer.server.CastSessionManager
import com.example.castplayer.ui.theme.CastAccent
import com.example.castplayer.ui.theme.CastBackground
import com.example.castplayer.ui.theme.CastError
import com.example.castplayer.ui.theme.CastOnSurfaceMuted
import com.example.castplayer.ui.theme.CastSuccess
import com.example.castplayer.ui.theme.CastSurface
import com.example.castplayer.ui.theme.CastSurfaceVariant
import com.example.castplayer.util.MediaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object ThumbnailCache {
    private val cache = object : LruCache<Long, Bitmap>(60) {}

    fun get(id: Long): Bitmap? = cache.get(id)
    fun put(id: Long, bitmap: Bitmap) {
        cache.put(id, bitmap)
    }
}

@Composable
fun Home(
    onVideoSelected: (Uri) -> Unit,
    onCastSelected: (Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { MediaRepository(context) }

    val requiredPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, requiredPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    var videos by remember { mutableStateOf<List<LocalVideo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("All") }
    var selectedVideoIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    val castStatus by CastSessionManager.status.collectAsState()

    fun refreshLibrary() {
        if (!hasPermission) return
        scope.launch {
            isLoading = true
            videos = repository.loadLocalVideos()
            isLoading = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            refreshLibrary()
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onVideoSelected(uri)
        }
    }

    val deleteRequestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            selectedVideoIds = emptySet()
            refreshLibrary()
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            refreshLibrary()
        }
    }

    val folders = remember(videos) {
        listOf("All") + videos.map { it.bucketName }.distinct().sorted()
    }

    val filteredVideos = remember(videos, searchQuery, selectedFolder) {
        videos.filter { video ->
            val matchesFolder = selectedFolder == "All" || video.bucketName == selectedFolder
            val matchesQuery = searchQuery.isBlank() ||
                video.title.contains(searchQuery, ignoreCase = true) ||
                video.displayName.contains(searchQuery, ignoreCase = true) ||
                video.bucketName.contains(searchQuery, ignoreCase = true)
            matchesFolder && matchesQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF171719), CastBackground)))
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.zevio_mark),
                    contentDescription = "Zevio",
                    modifier = Modifier.size(42.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                Text(
                    text = "zevio",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = if (hasPermission) "${videos.size} local videos" else "Local Media & Wireless Cast",
                    style = MaterialTheme.typography.bodySmall,
                    color = CastOnSurfaceMuted
                )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasPermission) {
                    IconButton(onClick = { refreshLibrary() }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Library",
                            tint = Color.White
                        )
                    }
                }
                IconButton(onClick = { filePicker.launch(arrayOf("video/*")) }) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = "Open File",
                        tint = CastAccent
                    )
                }
            }
        }

        // Active Casting Mini Banner
        if (castStatus.isRunning && castStatus.videoUri != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable { onCastSelected(castStatus.videoUri!!) },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = CastSurfaceVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CastConnected,
                        contentDescription = null,
                        tint = CastSuccess,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Casting: ${castStatus.videoTitle}",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${castStatus.primaryUrl} • ${castStatus.connectedClients} device(s)",
                            color = CastAccent,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = { CastSessionManager.stopCasting(context) }) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop Casting",
                            tint = CastError
                        )
                    }
                }
            }
        }

        if (!hasPermission) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = CastSurface)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.VideoLibrary,
                            contentDescription = null,
                            tint = CastAccent,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Browse Your Videos",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Allow video library access to list, play, and wirelessly cast local movies and clips, or pick a single file manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CastOnSurfaceMuted
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = { permissionLauncher.launch(requiredPermission) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CastAccent,
                                contentColor = Color(0xFF101012)
                            )
                        ) {
                            Text("Allow Video Access", fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("video/*")) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Pick a Video File", color = Color.White)
                        }
                    }
                }
            }
            return
        }

        // Search Box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search videos or folders...", color = CastOnSurfaceMuted) },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = CastOnSurfaceMuted)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = CastOnSurfaceMuted)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CastSurface,
                unfocusedContainerColor = CastSurface,
                focusedBorderColor = CastAccent,
                unfocusedBorderColor = Color.White.copy(alpha = 0.08f),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        )

        if (selectedVideoIds.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${selectedVideoIds.size} selected", color = CastOnSurfaceMuted, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    selectedVideoIds = if (selectedVideoIds.size == filteredVideos.size) emptySet()
                    else filteredVideos.map { it.id }.toSet()
                }) {
                    Text(if (selectedVideoIds.size == filteredVideos.size) "Deselect all" else "Select all")
                }
                IconButton(onClick = { showDeleteConfirmation = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete selected videos", tint = CastError)
                }
                IconButton(onClick = { selectedVideoIds = emptySet() }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear selection", tint = CastOnSurfaceMuted)
                }
            }
        }

        // Folder Filter Chips
        if (folders.size > 2) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(folders) { folder ->
                    val selected = folder == selectedFolder
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFolder = folder },
                        label = { Text(folder, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CastAccent.copy(alpha = 0.2f),
                            selectedLabelColor = CastAccent,
                            containerColor = CastSurface,
                            labelColor = CastOnSurfaceMuted
                        )
                    )
                }
            }
        }

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CastAccent)
                }
            }
            filteredVideos.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (videos.isEmpty()) "No videos found on device" else "No matching videos",
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(onClick = { filePicker.launch(arrayOf("video/*")) }) {
                            Text("Open Video File", color = CastAccent)
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredVideos, key = { it.id }) { video ->
                        VideoLibraryRow(
                            video = video,
                            selected = video.id in selectedVideoIds,
                            selectionMode = selectedVideoIds.isNotEmpty(),
                            onClick = {
                                if (selectedVideoIds.isNotEmpty()) {
                                    selectedVideoIds = if (video.id in selectedVideoIds) selectedVideoIds - video.id else selectedVideoIds + video.id
                                } else onVideoSelected(video.uri)
                            },
                            onLongPress = { selectedVideoIds = selectedVideoIds + video.id },
                            onSelect = { selectedVideoIds = if (video.id in selectedVideoIds) selectedVideoIds - video.id else selectedVideoIds + video.id },
                            onCast = { onCastSelected(video.uri) }
                        )
                    }
                }
            }
        }

        if (showDeleteConfirmation) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmation = false },
                title = { Text("Delete selected videos?") },
                text = { Text("${selectedVideoIds.size} video(s) will be removed from this device.") },
                confirmButton = {
                    TextButton(onClick = {
                        showDeleteConfirmation = false
                        val targets = videos.filter { it.id in selectedVideoIds }.map { it.uri }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            runCatching {
                                val request = MediaStore.createDeleteRequest(context.contentResolver, targets)
                                deleteRequestLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                            }.onFailure {
                                Toast.makeText(context, "Could not request video deletion", Toast.LENGTH_LONG).show()
                            }
                        } else {
                            scope.launch {
                                val deleted = withContext(Dispatchers.IO) {
                                    runCatching { targets.sumOf { context.contentResolver.delete(it, null, null) } }.getOrDefault(0)
                                }
                                selectedVideoIds = emptySet()
                                Toast.makeText(context, if (deleted > 0) "Deleted $deleted video(s)" else "Could not delete selected videos", Toast.LENGTH_LONG).show()
                                refreshLibrary()
                            }
                        }
                    }) { Text("Delete", color = CastError) }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmation = false }) { Text("Cancel") }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoLibraryRow(
    video: LocalVideo,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onSelect: () -> Unit,
    onCast: () -> Unit
) {
    val context = LocalContext.current
    var thumbnail by remember(video.id) { mutableStateOf(ThumbnailCache.get(video.id)) }

    LaunchedEffect(video.id) {
        if (thumbnail == null) {
            val loaded = loadVideoThumbnail(context, video)
            if (loaded != null) {
                ThumbnailCache.put(video.id, loaded)
                thumbnail = loaded
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (selected) Modifier.border(1.5.dp, CastAccent, RoundedCornerShape(16.dp)) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CastSurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail box
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CastSurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail!!.asImageBitmap(),
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = CastOnSurfaceMuted,
                        modifier = Modifier.size(32.dp)
                    )
                }

                if (video.durationMs > 0L) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = MediaUtils.formatDuration(video.durationMs),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                val metaParts = buildList {
                    if (video.resolutionLabel.isNotBlank()) add(video.resolutionLabel)
                    add(MediaUtils.formatFileSize(video.sizeBytes))
                    add(video.bucketName)
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    color = CastOnSurfaceMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = if (selectionMode) onSelect else onCast,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(CastSurfaceVariant)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
            ) {
                if (selectionMode) {
                    Icon(Icons.Default.CheckCircle, contentDescription = if (selected) "Selected" else "Select video", tint = if (selected) CastAccent else CastOnSurfaceMuted, modifier = Modifier.size(20.dp))
                } else {
                    Icon(
                        imageVector = Icons.Default.Cast,
                        contentDescription = "Cast ${video.title}",
                        tint = CastAccent,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

private suspend fun loadVideoThumbnail(context: Context, video: LocalVideo): Bitmap? =
    withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(video.uri, Size(320, 180), null)
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Video.Thumbnails.getThumbnail(
                    context.contentResolver,
                    video.id,
                    MediaStore.Video.Thumbnails.MINI_KIND,
                    null
                )
            }
        } catch (_: Exception) {
            null
        }
    }
