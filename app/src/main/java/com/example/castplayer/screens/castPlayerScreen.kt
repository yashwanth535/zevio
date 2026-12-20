package com.example.castplayer.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.castplayer.server.CastSessionManager
import com.example.castplayer.ui.theme.CastAccent
import com.example.castplayer.ui.theme.CastBackground
import com.example.castplayer.ui.theme.CastError
import com.example.castplayer.ui.theme.CastOnSurfaceMuted
import com.example.castplayer.ui.theme.CastSuccess
import com.example.castplayer.ui.theme.CastSurface
import com.example.castplayer.ui.theme.CastSurfaceVariant
import com.example.castplayer.util.MediaUtils
import com.example.castplayer.util.NetworkUtils
import kotlinx.coroutines.launch
import kotlin.math.abs

private val CAST_SPEEDS = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SourceLockedOrientation")
@Composable
fun CastPlayerScreen(
    videoUri: Uri,
    startPositionMs: Long = 0L,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    // Portrait lock for comfortable remote control ergonomics
    DisposableEffect(Unit) {
        val originalOrientation = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose {
            activity?.requestedOrientation =
                originalOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            CastSessionManager.startCasting(context, videoUri, startPositionMs)
        } else {
            Toast.makeText(context, "Allow local network access to cast to your browser or VLC.", Toast.LENGTH_LONG).show()
        }
    }

    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { subUri ->
        if (subUri != null) {
            scope.launch {
                CastSessionManager.loadSubtitle(context, subUri)
                Toast.makeText(context, "Subtitles loaded for browser", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val status by CastSessionManager.status.collectAsState()

    // Automatically start foreground CastService when entering Cast screen
    LaunchedEffect(videoUri) {
        val current = CastSessionManager.status.value
        if (!current.isRunning || current.videoUri != videoUri) {
            if (Build.VERSION.SDK_INT >= 37 && ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_LOCAL_NETWORK
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                CastSessionManager.startCasting(context, videoUri, startPositionMs)
            }
        } else {
            CastSessionManager.refreshNetworkInfo()
        }
    }

    var selectedIpOverride by remember(status.endpoints) {
        mutableStateOf<String?>(null)
    }

    val activeIp = selectedIpOverride
        ?.takeIf { ip -> status.endpoints.any { it.ipAddress == ip } }
        ?: status.primaryIp
    val activeUrl = "http://$activeIp:${status.port}"
    val qrBitmap = remember(activeUrl, status.isRunning) {
        if (status.isRunning) NetworkUtils.generateQrBitmap(activeUrl, 480) else null
    }

    var isUserSeeking by remember { mutableStateOf(false) }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }

    val displayedTimeMs = if (isUserSeeking) seekPreviewMs else status.currentTimeMs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color.Black, CastBackground)))
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp)
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Cast Controller",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                if (status.videoTitle.isNotBlank()) {
                    Text(
                        text = status.videoTitle,
                        color = CastOnSurfaceMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row {
                IconButton(onClick = { CastSessionManager.refreshNetworkInfo() }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh IP",
                        tint = CastOnSurfaceMuted
                    )
                }
                IconButton(
                    onClick = {
                        if (status.isRunning) {
                            CastSessionManager.stopCasting(context)
                        } else {
                            CastSessionManager.startCasting(context, videoUri, status.currentTimeMs)
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = "Toggle Server",
                        tint = if (status.isRunning) CastSuccess else CastError
                    )
                }
            }
        }

        // Error Banner
        if (status.errorMessage != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = CastError.copy(alpha = 0.16f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = status.errorMessage.orEmpty(),
                    color = Color(0xFFB0B0B4),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        // Connection & QR Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = CastSurface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tv,
                        contentDescription = null,
                        tint = if (status.isRunning) CastSuccess else CastOnSurfaceMuted,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (status.isRunning) "Broadcasting on Local Network" else "Server Offline",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Devices,
                        contentDescription = null,
                        tint = if (status.connectedClients > 0) CastAccent else CastOnSurfaceMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (status.isRunning) {
                            "${status.connectedClients} browser device(s) connected"
                        } else {
                            "Tap power icon to start server"
                        },
                        color = if (status.connectedClients > 0) CastAccent else CastOnSurfaceMuted,
                        fontSize = 13.sp
                    )
                }

                AnimatedVisibility(
                    visible = status.isRunning,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))

                        if (qrBitmap != null) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                modifier = Modifier.size(172.dp)
                            ) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "Scan QR to open $activeUrl",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(10.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Open this exact HTTP address in the browser (do not use HTTPS):",
                                color = CastOnSurfaceMuted,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "If DevTools shows wss://, switch the page address to http://. This local server does not use HTTPS.",
                                color = CastOnSurfaceMuted,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(top = 5.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CastSurfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = activeUrl,
                                    color = CastAccent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { copyToClipboard(context, activeUrl) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy URL",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { shareUrl(context, activeUrl, status.videoTitle) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = "Share URL",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (status.endpoints.size > 1) {
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                status.endpoints.forEach { ep ->
                                    val selected = ep.ipAddress == activeIp
                                    AssistChip(
                                        onClick = { selectedIpOverride = ep.ipAddress },
                                        label = {
                                            Text(
                                                "${ep.label}: ${ep.ipAddress}",
                                                fontSize = 11.sp
                                            )
                                        },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = if (selected) CastAccent.copy(alpha = 0.2f) else CastSurfaceVariant,
                                            labelColor = if (selected) CastAccent else CastOnSurfaceMuted
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Subtitles & VLC stream URL
        if (status.isRunning) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CastSurface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Subtitles,
                                contentDescription = null,
                                tint = if (status.hasSubtitle) CastAccent else CastOnSurfaceMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = status.subtitleName ?: "No external subtitles loaded",
                                color = Color.White,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (status.hasSubtitle) {
                            IconButton(
                                onClick = { CastSessionManager.clearSubtitle() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove Subtitles",
                                    tint = CastOnSurfaceMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            subtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "*/*"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Load .SRT / .VTT Subtitles for Receiver", color = CastAccent)
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x26FFB74D))
                            .clickable {
                                copyToClipboard(context, "$activeUrl/video")
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = Color(0xFFA5A5AA),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Having trouble in a browser? Tap to copy the raw stream URL for VLC: $activeUrl/video",
                            color = Color(0xFFD0D0D2),
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }

        // Remote Playback Controls Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = CastSurface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Slider(
                    value = displayedTimeMs.coerceAtLeast(0L).toFloat(),
                    onValueChange = { newVal ->
                        isUserSeeking = true
                        seekPreviewMs = newVal.toLong()
                    },
                    onValueChangeFinished = {
                        CastSessionManager.seekTo(seekPreviewMs)
                        isUserSeeking = false
                    },
                    valueRange = 0f..status.durationMs.coerceAtLeast(1L).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = CastAccent,
                        activeTrackColor = CastAccent,
                        inactiveTrackColor = Color.Gray.copy(alpha = 0.3f)
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = MediaUtils.formatDuration(displayedTimeMs),
                        color = CastOnSurfaceMuted,
                        fontSize = 12.sp
                    )
                    Text(
                        text = MediaUtils.formatDuration(status.durationMs),
                        color = CastOnSurfaceMuted,
                        fontSize = 12.sp
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { CastSessionManager.skipBackward(10_000L) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(CastSurfaceVariant)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FastRewind,
                            contentDescription = "Rewind 10s",
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = { CastSessionManager.togglePlayPause() },
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(CastAccent)
                    ) {
                        Icon(
                            imageVector = if (status.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (status.isPlaying) "Pause" else "Play",
                            tint = Color(0xFF101012),
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    IconButton(
                        onClick = { CastSessionManager.skipForward(10_000L) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(CastSurfaceVariant)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FastForward,
                            contentDescription = "Forward 10s",
                            tint = Color.White
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CastSurfaceVariant,
                        modifier = Modifier.clickable {
                            val idx = CAST_SPEEDS.indexOfFirst { abs(it - status.playbackRate) < 0.05f }
                            val next = CAST_SPEEDS[(idx + 1) % CAST_SPEEDS.size]
                            CastSessionManager.setPlaybackRate(next)
                        }
                    ) {
                        Text(
                            text = "${if (status.playbackRate % 1f == 0f) status.playbackRate.toInt() else status.playbackRate}x",
                            color = CastAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Zevio URL", text))
    Toast.makeText(context, "Copied: $text", Toast.LENGTH_SHORT).show()
}

private fun shareUrl(context: Context, url: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Watch $title on Zevio")
        putExtra(Intent.EXTRA_TEXT, "Open in browser to watch $title:\n$url")
    }
    context.startActivity(Intent.createChooser(intent, "Share Cast Link"))
}
