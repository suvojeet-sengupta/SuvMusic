package com.suvojeet.suvmusic.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.suvojeet.suvmusic.util.LyricsStyle
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun DynamicLyricsBackground(
    artworkUrl: String?,
    style: LyricsStyle,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
    animate: Boolean = true
) {
    val overlayColor = if (isDarkTheme) Color.Black else Color.White

    // Two ping-pong phases drive the blobs. They only move while [animate] is true
    // (the song is playing) and resume from where they stopped, so a paused lyrics
    // screen draws no frames for its background.
    val phaseA = rememberPingPong(animate, durationMillis = 10_000)
    val phaseB = rememberPingPong(animate, durationMillis = 12_000)

    Box(modifier = modifier.fillMaxSize().background(overlayColor)) {
        // 1. Moving Blobs (Apple Music Style)
        // Offsets are read inside graphicsLayer, so movement never recomposes. The blur
        // is unbounded: a bounded blur clipped each round blob to its square box, which
        // showed as a hard-edged rectangle behind the lyrics.
        Box(
            modifier = Modifier
                .size(400.dp)
                .graphicsLayer {
                    translationX = sweep((-100).dp, 100.dp, phaseA.value).toPx()
                    translationY = sweep(150.dp, (-150).dp, phaseB.value).toPx()
                }
                .alpha(0.4f)
                .blur(40.dp, BlurredEdgeTreatment.Unbounded)
                .background(
                    when (style) {
                        LyricsStyle.Romantic -> Color(0xFFE91E63)
                        LyricsStyle.Energetic -> Color(0xFFFF5722)
                        LyricsStyle.Sad -> Color(0xFF607D8B)
                        LyricsStyle.Chill -> Color(0xFF2196F3)
                        else -> MaterialTheme.colorScheme.primary
                    },
                    CircleShape
                )
        )

        Box(
            modifier = Modifier
                .size(300.dp)
                .graphicsLayer {
                    translationX = sweep(150.dp, (-150).dp, phaseB.value).toPx()
                    translationY = sweep((-100).dp, 100.dp, phaseA.value).toPx()
                }
                .alpha(0.3f)
                .blur(32.dp, BlurredEdgeTreatment.Unbounded)
                .background(
                    when (style) {
                        LyricsStyle.Romantic -> Color(0xFFFF80AB)
                        LyricsStyle.Energetic -> Color(0xFFFFC107)
                        LyricsStyle.Sad -> Color(0xFFB0BEC5)
                        LyricsStyle.Chill -> Color(0xFF81D4FA)
                        else -> MaterialTheme.colorScheme.secondary
                    },
                    CircleShape
                )
        )

        // 2. Blurred Artwork (Top Layer for Color matching)
        if (artworkUrl != null) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(if (style is LyricsStyle.Chill) 48.dp else 40.dp)
                    .alpha(if (isDarkTheme) 0.5f else 0.3f),
                contentScale = ContentScale.Crop
            )
        }

        // 3. Dynamic Overlay Gradient (Ensures legibility)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            overlayColor.copy(alpha = 0.2f),
                            overlayColor.copy(alpha = 0.6f),
                            overlayColor.copy(alpha = 0.85f)
                        )
                    )
                )
        )
    }
}

private fun sweep(from: Dp, to: Dp, t: Float): Dp = from + (to - from) * t

/** A 0..1 value that sweeps back and forth while [running] and holds still otherwise. */
@Composable
private fun rememberPingPong(running: Boolean, durationMillis: Int): Animatable<Float, AnimationVector1D> {
    val phase = remember { Animatable(0f) }
    val forward = remember { booleanArrayOf(true) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (true) {
            val target = if (forward[0]) 1f else 0f
            val millis = (durationMillis * abs(target - phase.value)).roundToInt().coerceAtLeast(16)
            phase.animateTo(target, tween(millis, easing = LinearEasing))
            forward[0] = !forward[0]
        }
    }
    return phase
}
