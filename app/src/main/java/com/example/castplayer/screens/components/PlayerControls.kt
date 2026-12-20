package com.example.castplayer.screens.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.castplayer.util.MediaUtils

@Composable
fun PlayerControlsOverlay(
    visible: Boolean,
    isLoading: Boolean,
    isLocked: Boolean,
    isPlaying: Boolean,
    isCasting: Boolean,
    title: String,
    currentPositionMs: Long,
    totalDurationMs: Long,
    onBack: () -> Unit,
    onCastClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onRewind10: () -> Unit,
    onForward10: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: () -> Unit,
    onOpenCrop: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAudioTracks: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onEnterMiniPlayer: () -> Unit,
    onToggleLock: () -> Unit,
    onUserInteraction: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (isLocked) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopEnd).padding(18.dp)
            ) {
                GlassIconButton(
                    icon = Icons.Filled.Lock,
                    contentDescription = "Unlock Controls",
                    onClick = { onToggleLock(); onUserInteraction() },
                    size = 46.dp,
                    glow = true
                )
            }
            return
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent)))
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    size = 42.dp,
                    iconSize = 20.dp
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ZEVIO  /  NOW PLAYING",
                        color = PlayerAccent.copy(alpha = 0.72f),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        letterSpacing = 2.sp
                    )
                    Text(
                        text = title.ifBlank { "Video" },
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = visible && !isLoading,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f), Color.Black.copy(alpha = 0.96f))
                        )
                    )
                    .padding(start = 18.dp, end = 18.dp, top = 28.dp, bottom = 18.dp)
            ) {
                val seekFraction = if (totalDurationMs > 0L) {
                    (currentPositionMs.toFloat() / totalDurationMs).coerceIn(0f, 1f)
                } else 0f
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .pointerInput(totalDurationMs) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var moved = false
                                var seekX = down.position.x
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    seekX = change.position.x
                                    if (!moved && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                        moved = true
                                    }
                                    if (moved) {
                                        if (totalDurationMs > 0L) {
                                            onSeekPreview((seekX / size.width * totalDurationMs).toLong().coerceIn(0L, totalDurationMs))
                                        }
                                        change.consume()
                                    }
                                }
                                if (totalDurationMs > 0L) {
                                    val x = if (moved) seekX else down.position.x
                                    onSeekPreview((x / size.width * totalDurationMs).toLong().coerceIn(0L, totalDurationMs))
                                    onSeekCommit()
                                    onUserInteraction()
                                }
                            }
                        }
                ) {
                    val centerY = size.height / 2f
                    val startX = 2.dp.toPx()
                    val endX = size.width - startX
                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = Offset(startX, centerY),
                        end = Offset(endX, centerY),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.96f),
                        start = Offset(startX, centerY),
                        end = Offset(startX + (endX - startX) * seekFraction, centerY),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), PlayerGlassSurface.copy(alpha = 0.9f), Color.White.copy(alpha = 0.045f))),
                            RoundedCornerShape(18.dp)
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        GlassIconButton(
                            icon = Icons.Filled.Pause.takeIf { isPlaying } ?: Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            onClick = { onTogglePlayPause(); onUserInteraction() },
                            size = 42.dp,
                            iconSize = 23.dp,
                            glow = true
                        )
                        GlassIconButton(
                            icon = Icons.Filled.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            onClick = { onRewind10(); onUserInteraction() },
                            size = 38.dp,
                            iconSize = 21.dp
                        )
                        GlassIconButton(
                            icon = Icons.Filled.Forward10,
                            contentDescription = "Forward 10 seconds",
                            onClick = { onForward10(); onUserInteraction() },
                            size = 38.dp,
                            iconSize = 21.dp
                        )
                    }

                    Text(
                        text = "${MediaUtils.formatDuration(currentPositionMs)}  /  ${MediaUtils.formatDuration(totalDurationMs)}",
                        color = Color.White.copy(alpha = 0.9f),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        maxLines = 1,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
                    )

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        GlassIconButton(Icons.Filled.Headphones, "Audio tracks", { onOpenAudioTracks(); onUserInteraction() }, size = 38.dp, iconSize = 21.dp)
                        GlassIconButton(Icons.Filled.Subtitles, "Subtitles", { onOpenSubtitles(); onUserInteraction() }, size = 38.dp, iconSize = 21.dp)
                        GlassIconButton(Icons.Filled.AspectRatio, "Crop and aspect options", { onOpenCrop(); onUserInteraction() }, size = 38.dp, iconSize = 20.dp)
                        GlassIconButton(Icons.Filled.LockOpen, "Lock controls", { onToggleLock(); onUserInteraction() }, size = 38.dp, iconSize = 20.dp)
                        GlassIconButton(Icons.Filled.PictureInPictureAlt, "Mini player", { onEnterMiniPlayer(); onUserInteraction() }, size = 38.dp, iconSize = 21.dp)
                        CastButton(isCasting = isCasting, onClick = { onCastClick(); onUserInteraction() }, size = 40.dp)
                        GlassIconButton(Icons.Filled.Settings, "Player settings", { onOpenSettings(); onUserInteraction() }, size = 38.dp, iconSize = 20.dp)
                    }
                }
            }
        }
    }
}

