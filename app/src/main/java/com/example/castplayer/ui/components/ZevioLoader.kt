package com.example.castplayer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.example.castplayer.R

@Composable
fun ZevioLoader(size: Dp, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "zevio-loader")
    val rotation by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "rotation")
    val scale by transition.animateFloat(0.88f, 1.06f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "scale")
    Box(
        modifier = modifier.size(size).background(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent)), CircleShape
        ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.zevio_mark),
            contentDescription = "Loading",
            modifier = Modifier.size(size * 0.78f).graphicsLayer {
                rotationZ = rotation
                scaleX = scale
                scaleY = scale
            }
        )
    }
}
