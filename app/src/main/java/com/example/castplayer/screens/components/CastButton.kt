package com.example.castplayer.screens.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val PlayerAccent = Color(0xFFE6E6E8)
val PlayerGlassSurface = Color(0xD9141620)

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    tint: Color = Color.White,
    glow: Boolean = false
) {
    val bgAlpha = if (glow) 0.85f else 0.62f
    val borderColor = if (glow) PlayerAccent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.14f)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(PlayerGlassSurface.copy(alpha = bgAlpha))
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun CastButton(
    isCasting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    GlassIconButton(
        icon = if (isCasting) Icons.Filled.CastConnected else Icons.Filled.Cast,
        contentDescription = if (isCasting) "Casting Active" else "Cast to Device",
        onClick = onClick,
        modifier = modifier,
        size = size,
        iconSize = 22.dp,
        tint = if (isCasting) PlayerAccent else Color.White,
        glow = isCasting
    )
}
