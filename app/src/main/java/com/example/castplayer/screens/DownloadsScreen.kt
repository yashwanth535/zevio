package com.example.castplayer.screens

import android.net.Uri
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.castplayer.data.DownloadItem
import com.example.castplayer.data.DownloadManager
import com.example.castplayer.data.DownloadState
import com.example.castplayer.ui.theme.CastAccent
import com.example.castplayer.ui.theme.CastBackground
import com.example.castplayer.ui.theme.CastOnSurfaceMuted
import com.example.castplayer.ui.theme.CastSurface
import com.example.castplayer.ui.theme.CastSurfaceVariant
import com.example.castplayer.util.MediaUtils
import java.io.File

@Composable
fun DownloadsScreen(onPlay: (Uri, String) -> Unit) {
    val context = LocalContext.current
    val downloads by DownloadManager.items.collectAsState()
    var directLink by remember { mutableStateOf("") }
    var magnetLink by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingMagnet by remember { mutableStateOf<String?>(null) }

    val localNetworkPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val magnet = pendingMagnet
        pendingMagnet = null
        if (granted && magnet != null) {
            runCatching { DownloadManager.addMagnet(magnet) }
                .onSuccess { magnetLink = "" }
                .onFailure { error = it.message ?: "Could not start torrent" }
        } else if (!granted) {
            error = "Allow local network access so BitTorrent can connect to nearby peers."
        }
    }

    LaunchedEffect(Unit) { DownloadManager.initialize(context.applicationContext) }

    val active = downloads.filter { it.state == DownloadState.QUEUED || it.state == DownloadState.DOWNLOADING }
    val completed = downloads.filter { it.state == DownloadState.COMPLETED }
    val failed = downloads.filter { it.state == DownloadState.FAILED }

    Column(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF171719), CastBackground))).padding(horizontal = 16.dp)
    ) {
        Column(modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)) {
            Text("Downloads", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
            Text("Direct links and BitTorrent magnets", color = CastOnSurfaceMuted, fontSize = 13.sp)
        }

        OutlinedTextField(
            value = directLink,
            onValueChange = { directLink = it; error = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Direct download link") },
            placeholder = { Text("https://example.com/video.mp4") },
            leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, tint = CastAccent) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = downloadFieldColors()
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                runCatching { DownloadManager.addDirect(directLink) }
                    .onSuccess { directLink = "" }
                    .onFailure { error = it.message ?: "Could not start download" }
            },
            enabled = directLink.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = CastAccent, contentColor = Color(0xFF101012))
        ) {
            Icon(Icons.Default.Download, contentDescription = null)
            Text("  Download file", fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = magnetLink,
            onValueChange = { magnetLink = it; error = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Torrent magnet link") },
            placeholder = { Text("magnet:?xt=urn:btih:…") },
            leadingIcon = { Text("µ", color = CastAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = downloadFieldColors()
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                if (Build.VERSION.SDK_INT >= 37 && ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_LOCAL_NETWORK
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    pendingMagnet = magnetLink
                    localNetworkPermission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                } else {
                    runCatching { DownloadManager.addMagnet(magnetLink) }
                        .onSuccess { magnetLink = "" }
                        .onFailure { error = it.message ?: "Could not start torrent" }
                }
            },
            enabled = magnetLink.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = CastSurfaceVariant, contentColor = Color.White)
        ) {
            Text("Start torrent download", fontWeight = FontWeight.SemiBold)
        }

        if (error != null) {
            Text(error!!, color = Color(0xFFB0B0B4), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }

        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Currently downloading", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.weight(1f))
            if (active.isNotEmpty()) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = CastAccent, strokeWidth = 2.dp)
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.weight(1f)) {
            if (active.isEmpty()) {
                item {
                    Text("Your active downloads will appear here.", color = CastOnSurfaceMuted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
                }
            } else {
                items(active, key = { it.id }) { item -> DownloadRow(item, onPlay, onCancel = { DownloadManager.cancel(item.id) }) }
            }
            if (failed.isNotEmpty()) {
                item { SectionHeading("Needs attention") }
                items(failed, key = { "failed-${it.id}" }) { item -> DownloadRow(item, onPlay, onCancel = { DownloadManager.cancel(item.id) }) }
            }
            item { SectionHeading("Completed  ·  ${completed.size}") }
            if (completed.isEmpty()) {
                item { Text("Finished files will be saved in Downloads.", color = CastOnSurfaceMuted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp)) }
            } else {
                items(completed, key = { "completed-${it.id}" }) { item -> DownloadRow(item, onPlay, onCancel = { DownloadManager.cancel(item.id) }) }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
}

@Composable
private fun DownloadRow(item: DownloadItem, onPlay: (Uri, String) -> Unit, onCancel: () -> Unit) {
    val completed = item.state == DownloadState.COMPLETED
    Card(shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = CastSurface), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (completed) Icons.Default.CheckCircle else Icons.Default.Download,
                    contentDescription = null,
                    tint = if (completed) CastAccent else CastOnSurfaceMuted,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f).padding(start = 10.dp, end = 4.dp)) {
                    Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            item.error != null -> item.error
                            completed -> "${MediaUtils.formatFileSize(item.totalBytes)} · Complete"
                            else -> "${MediaUtils.formatFileSize(item.downloadedBytes)} of ${if (item.totalBytes > 0) MediaUtils.formatFileSize(item.totalBytes) else "…"} · ${MediaUtils.formatFileSize(item.speedBytesPerSecond)}/s"
                        },
                        color = if (item.error != null) Color(0xFFB0B0B4) else CastOnSurfaceMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { if (item.playable && File(item.path).exists()) onPlay(Uri.fromFile(File(item.path)), item.id) }, enabled = item.playable && File(item.path).exists()) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Play ${item.name}", tint = if (item.playable && File(item.path).exists()) CastAccent else CastOnSurfaceMuted)
                }
                if (!completed) {
                    IconButton(onClick = onCancel, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel download", tint = CastOnSurfaceMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (!completed) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { item.progress },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = if (item.error != null) Color(0xFFB0B0B4) else CastAccent,
                    trackColor = CastSurfaceVariant
                )
                if (item.playableBytes > 0L && !completed) {
                    Text("Ready to play · ${MediaUtils.formatFileSize(item.playableBytes)} buffered", color = CastAccent, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp))
                }
            }
        }
    }
}

@Composable
private fun downloadFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = CastSurface,
    unfocusedContainerColor = CastSurface,
    focusedBorderColor = CastAccent,
    unfocusedBorderColor = Color.White.copy(alpha = 0.08f),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = CastAccent,
    unfocusedLabelColor = CastOnSurfaceMuted,
    cursorColor = CastAccent
)
