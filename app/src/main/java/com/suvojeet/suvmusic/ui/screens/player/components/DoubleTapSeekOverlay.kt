package com.suvojeet.suvmusic.ui.screens.player.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowLeft
import androidx.compose.material.icons.automirrored.filled.ArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * What the last double-tap seek did. Taps in the same direction close together add up
 * ("10 seconds" → "20 seconds"), the way YouTube does it; a tap the other way starts over.
 */
@Stable
class DoubleTapSeekState {
    /** -1 = rewind, +1 = forward, 0 = hidden. */
    var direction by mutableIntStateOf(0)
        private set

    /** Seconds actually moved in this run of taps (clamped at the start/end of the song). */
    var seconds by mutableIntStateOf(0)
        private set

    /** Bumps on every tap so the ripple restarts even when the label doesn't change. */
    var tick by mutableIntStateOf(0)
        private set

    var hitEdge by mutableStateOf(false)
        private set

    private var lastTapAt = 0L

    fun register(forward: Boolean, movedMs: Long) {
        val now = System.currentTimeMillis()
        val dir = if (forward) 1 else -1
        val continuing = dir == direction && now - lastTapAt < RUN_WINDOW_MS
        val movedSec = ((kotlin.math.abs(movedMs) + 500) / 1000).toInt()
        seconds = if (continuing) seconds + movedSec else movedSec
        hitEdge = movedMs == 0L
        direction = dir
        lastTapAt = now
        tick++
    }

    /** True while a run is live, so a single extra tap on the same side keeps seeking. */
    fun isRunActive(forward: Boolean): Boolean =
        direction == (if (forward) 1 else -1) &&
            System.currentTimeMillis() - lastTapAt < RUN_WINDOW_MS

    internal fun hide() {
        direction = 0
        seconds = 0
    }

    companion object {
        // Single taps are only recognised after the double-tap timeout (~300 ms), so the
        // window has to cover that plus a comfortable gap between taps.
        const val RUN_WINDOW_MS = 1200L
    }
}

/** Lets the artwork keep a seek run going with single taps; null outside the player. */
val LocalDoubleTapSeekState = androidx.compose.runtime.staticCompositionLocalOf<DoubleTapSeekState?> { null }

@Composable
fun rememberDoubleTapSeekState(): DoubleTapSeekState = remember { DoubleTapSeekState() }

/**
 * Full-height half-moon on the tapped side with a ripple, three chevrons and the
 * amount moved. Draws only; touches pass through to the player.
 */
@Composable
fun DoubleTapSeekOverlay(state: DoubleTapSeekState, modifier: Modifier = Modifier) {
    val direction = state.direction
    val tick = state.tick

    LaunchedEffect(tick) {
        if (tick == 0) return@LaunchedEffect
        delay(DoubleTapSeekState.RUN_WINDOW_MS + 250)
        state.hide()
    }

    // Keep the last side while fading out; direction drops to 0 when hidden, which
    // made the bubble jump to the left during its exit.
    var lastForward by remember { mutableStateOf(true) }
    if (direction != 0) lastForward = direction > 0

    Box(modifier.fillMaxSize()) {
        val forward = lastForward
        AnimatedVisibility(
            visible = direction != 0,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(260)),
            modifier = Modifier
                // Around the artwork band rather than the whole screen, so the
                // controls below don't get washed out.
                .fillMaxHeight(0.62f)
                .fillMaxWidth(0.4f)
                .align(if (forward) Alignment.CenterEnd else Alignment.CenterStart)
        ) {
            val ripple = remember { Animatable(0f) }
            LaunchedEffect(tick) {
                launch {
                    ripple.snapTo(0f)
                    ripple.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
                }
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    // Half-moon: a big circle whose centre sits off the screen edge.
                    val r = size.height * 0.62f
                    val cx = if (forward) size.width + r * 0.5f else -r * 0.5f
                    drawCircle(Color.White.copy(alpha = 0.09f), radius = r, center = Offset(cx, size.height / 2))
                    // Ripple grows from the screen edge and fades.
                    val p = ripple.value
                    if (p < 1f) {
                        drawCircle(
                            Color.White.copy(alpha = 0.18f * (1f - p)),
                            radius = r * (0.35f + 0.75f * p),
                            center = Offset(cx, size.height / 2)
                        )
                    }
                }
                Box(
                    Modifier
                        .background(Color.Black.copy(alpha = 0.28f), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    SeekLabel(forward = forward, seconds = state.seconds, hitEdge = state.hitEdge, tick = tick)
                }
            }
        }
    }
}

@Composable
private fun SeekLabel(forward: Boolean, seconds: Int, hitEdge: Boolean, tick: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Chevrons(forward = forward, tick = tick)
        Text(
            text = when {
                hitEdge && seconds == 0 -> if (forward) "End" else "Start"
                else -> "$seconds seconds"
            },
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Three arrows lighting up one after another in the seek direction. */
@Composable
private fun Chevrons(forward: Boolean, tick: Int) {
    val transition = rememberInfiniteTransition(label = "seekChevrons")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(750, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
        repeat(3) { i ->
            val index = if (forward) i else 2 - i
            val lit = kotlin.math.abs(phase - index - 0.5f) < 0.75f
            Icon(
                imageVector = if (forward) Icons.AutoMirrored.Filled.ArrowRight else Icons.AutoMirrored.Filled.ArrowLeft,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(30.dp)
                    .alpha(if (lit) 1f else 0.35f)
            )
        }
    }
}
