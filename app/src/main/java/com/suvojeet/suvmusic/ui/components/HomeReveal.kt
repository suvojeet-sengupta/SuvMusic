package com.suvojeet.suvmusic.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import kotlinx.coroutines.launch

private val RevealEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Stable
class HomeRevealState(seen: Collection<String> = emptyList()) {
    private val seen = HashSet(seen)

    fun claim(key: String): Boolean = seen.add(key)

    fun hasSeen(key: String): Boolean = key in seen

    internal fun snapshot(): List<String> = seen.toList()
}

val LocalHomeReveal = staticCompositionLocalOf<HomeRevealState?> { null }

@Composable
fun rememberHomeRevealState(): HomeRevealState = rememberSaveable(
    saver = listSaver(save = { it.snapshot() }, restore = { HomeRevealState(it) })
) { HomeRevealState() }

fun Modifier.revealOnce(
    key: String,
    delayMillis: Int = 0,
    rise: Dp = 28.dp
): Modifier = composed {
    val state = LocalHomeReveal.current ?: return@composed this
    val first = remember(key) { state.claim(key) }
    if (!first) return@composed this

    val density = LocalDensity.current
    val risePx = with(density) { rise.toPx() }
    val alpha = remember(key) { Animatable(0f) }
    val offset = remember(key) { Animatable(risePx) }
    val scale = remember(key) { Animatable(0.96f) }
    LaunchedEffect(key) {
        launch { alpha.animateTo(1f, tween(420, delayMillis, RevealEasing)) }
        launch { offset.animateTo(0f, tween(620, delayMillis, RevealEasing)) }
        launch { scale.animateTo(1f, tween(620, delayMillis, RevealEasing)) }
    }
    graphicsLayer {
        this.alpha = alpha.value
        translationY = offset.value
        scaleX = scale.value
        scaleY = scale.value
    }
}

@Composable
fun HomeTopGlow(
    coverUrls: List<String>,
    modifier: Modifier = Modifier
) {
    val background = androidx.compose.material3.MaterialTheme.colorScheme.background
    val dark = background.luminance() < 0.5f
    val left = rememberDominantColors(coverUrls.getOrNull(0), isDarkTheme = dark)
    val right = rememberDominantColors(coverUrls.getOrNull(1) ?: coverUrls.getOrNull(0), isDarkTheme = dark)
    val visible by animateFloatAsState(if (coverUrls.isEmpty()) 0f else 1f, tween(900, easing = RevealEasing), label = "homeGlow")
    val peak = if (dark) 0.55f else 0.32f

    Box(
        modifier = modifier
            .graphicsLayer { alpha = visible }
            .background(
                Brush.horizontalGradient(
                    0f to left.accent.copy(alpha = peak),
                    0.5f to lerpColor(left.accent, right.accent).copy(alpha = peak * 0.55f),
                    1f to right.accent.copy(alpha = peak)
                )
            )
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    1f to background
                )
            )
    )
}

private fun lerpColor(a: Color, b: Color): Color = androidx.compose.ui.graphics.lerp(a, b, 0.5f)
