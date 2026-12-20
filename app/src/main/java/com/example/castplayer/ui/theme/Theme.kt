package com.example.castplayer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CastDarkColorScheme = darkColorScheme(
    primary = CastAccent,
    onPrimary = Color(0xFF101012),
    secondary = Color(0xFFBDBDC1),
    onSecondary = Color(0xFF101012),
    background = CastBackground,
    onBackground = CastOnSurface,
    surface = CastSurface,
    onSurface = CastOnSurface,
    surfaceVariant = CastSurfaceVariant,
    onSurfaceVariant = CastOnSurfaceMuted,
    error = CastError,
    onError = Color.White
)

@Composable
fun CastPlayerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CastDarkColorScheme,
        typography = Typography,
        content = content
    )
}
