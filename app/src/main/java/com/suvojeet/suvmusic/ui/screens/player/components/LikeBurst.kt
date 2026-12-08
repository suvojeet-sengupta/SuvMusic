package com.suvojeet.suvmusic.ui.screens.player.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val SPARKS = 10

@Stable
class LikeBurstState {
    internal var shot by mutableIntStateOf(0)
    internal var at by mutableStateOf(Offset.Unspecified)

    fun fire(position: Offset = Offset.Unspecified) {
        at = position
        shot++
    }
}

@Composable
fun rememberLikeBurstState(): LikeBurstState = remember { LikeBurstState() }

/**
 * Double-tap like feedback: a heart springs up where the finger landed while a ring
 * opens behind it and sparks fly outward in [color]. Fills its parent and draws
 * nothing until [LikeBurstState.fire] is called.
 */
@Composable
fun LikeBurst(
    state: LikeBurstState,
    color: Color,
    modifier: Modifier = Modifier,
    heartColor: Color = Color.White
) {
    val shot = state.shot
    if (shot == 0) return
    val heart = rememberVectorPainter(Icons.Filled.Favorite)
    key(shot) {
        val time = remember { Animatable(0f) }
        val pop = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            launch { pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 380f)) }
            time.animateTo(1f, tween(durationMillis = 950, easing = LinearOutSlowInEasing))
        }
        Canvas(modifier.fillMaxSize()) {
            val t = time.value
            if (t >= 1f) return@Canvas
            val c = state.at.takeIf { it.isSpecified } ?: center
            val unit = size.minDimension

            val ringT = FastOutSlowInEasing.transform((t / 0.7f).coerceIn(0f, 1f))
            drawCircle(
                color = color.copy(alpha = (1f - ringT) * 0.7f),
                radius = unit * (0.08f + 0.26f * ringT),
                center = c,
                style = Stroke(width = unit * 0.025f * (1f - ringT))
            )

            val sparkT = FastOutSlowInEasing.transform((t / 0.8f).coerceIn(0f, 1f))
            repeat(SPARKS) { i ->
                val angle = (i * 2 * PI / SPARKS + sparkT * 0.35).toFloat()
                val dist = unit * (0.1f + 0.26f * sparkT) * if (i % 2 == 0) 1f else 0.78f
                drawCircle(
                    color = (if (i % 2 == 0) color else heartColor).copy(alpha = 1f - sparkT),
                    radius = unit * 0.018f * (1f - sparkT * 0.8f),
                    center = Offset(c.x + cos(angle) * dist, c.y + sin(angle) * dist)
                )
            }

            val fade = if (t < 0.65f) 1f else 1f - (t - 0.65f) / 0.35f
            val side = unit * 0.26f * pop.value * (1f + 0.12f * t)
            translate(c.x - side / 2, c.y - side / 2 - unit * 0.05f * t) {
                rotate(degrees = -10f * (1f - pop.value), pivot = Offset(side / 2, side / 2)) {
                    with(heart) {
                        draw(Size(side, side), alpha = fade.coerceIn(0f, 1f), colorFilter = ColorFilter.tint(heartColor))
                    }
                }
            }
        }
    }
}
