package com.suvojeet.suvmusic.ui.screens.player.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import com.suvojeet.suvmusic.ui.utils.rememberHaptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val COMMIT_FRACTION = 0.32f
private const val EDGE_GIVE = 0.28f
private const val CONFIRM_TIMEOUT_MS = 3_500L
private const val ENTER_FROM_FRACTION = 0.55f
private val PEEK_GAP = 28.dp

/**
 * One swipe-to-skip model shared by every player style.
 *
 * The song moves on when it is dragged a third of the way or flicked, but only if
 * there is a song on that side; past the ends of the queue it gives way reluctantly
 * instead. A committed swipe throws the cover out under the finger's own speed, and
 * the next cover slides in from the opposite side once the player confirms the change.
 * If the player never confirms, the cover comes back rather than staying off screen.
 *
 * Styles read [progress] (-1 = one cover to the left, +1 to the right) while drawing
 * and turn it into their own motion.
 */
@Stable
class SongSwipeState internal constructor(private val scope: CoroutineScope) {
    var offset by mutableFloatStateOf(0f)
        private set

    internal var width = 1f
    internal var gap = 0f
    internal var peekNext = false
    internal var peekPrevious = false
    internal var canNext: () -> Boolean = { true }
    internal var canPrevious: () -> Boolean = { true }
    internal var onNext: () -> Unit = {}
    internal var onPrevious: () -> Unit = {}
    internal var onCommitThreshold: () -> Unit = {}

    val progress: Float get() = offset / width.coerceAtLeast(1f)

    private var settleJob: Job? = null
    private var confirmJob: Job? = null
    private var committedDirection = 0f
    private var committedWithPeek = false
    private var pastThreshold = false

    internal fun startDrag() {
        settleJob?.cancel()
        pastThreshold = abs(offset) > width * COMMIT_FRACTION
    }

    internal fun dragBy(delta: Float) {
        if (committedDirection != 0f) return
        val next = offset + delta
        val blocked = (next < 0f && !canNext()) || (next > 0f && !canPrevious())
        offset += if (blocked) delta * EDGE_GIVE else delta
        val past = !blocked && abs(offset) > width * COMMIT_FRACTION
        if (past != pastThreshold) {
            pastThreshold = past
            if (past) onCommitThreshold()
        }
    }

    internal fun release(velocity: Float, flingVelocity: Float) {
        if (committedDirection != 0f) return
        val forward = (offset < -width * COMMIT_FRACTION || velocity < -flingVelocity) &&
            velocity < flingVelocity && offset < 0f && canNext()
        val back = !forward && (offset > width * COMMIT_FRACTION || velocity > flingVelocity) &&
            velocity > -flingVelocity && offset > 0f && canPrevious()

        if (!forward && !back) {
            settleTo(0f, velocity)
            return
        }

        committedDirection = if (forward) -1f else 1f
        committedWithPeek = if (forward) peekNext else peekPrevious
        val skip = if (forward) onNext else onPrevious
        val distance = if (committedWithPeek) width + gap else width
        settleJob?.cancel()
        settleJob = scope.launch {
            animate(
                initialValue = offset,
                targetValue = committedDirection * distance,
                initialVelocity = velocity,
                animationSpec = if (committedWithPeek) {
                    spring(dampingRatio = 1f, stiffness = 520f)
                } else {
                    tween(durationMillis = 170, easing = FastOutSlowInEasing)
                }
            ) { value, _ -> offset = value }
        }
        skip()
        confirmJob?.cancel()
        confirmJob = scope.launch {
            delay(CONFIRM_TIMEOUT_MS)
            if (committedDirection != 0f) {
                committedDirection = 0f
                settleTo(0f, 0f)
            }
        }
    }

    internal fun onSongChanged() {
        val direction = committedDirection
        if (direction == 0f) {
            if (offset != 0f) settleTo(0f, 0f)
            return
        }
        committedDirection = 0f
        confirmJob?.cancel()
        if (committedWithPeek) {
            val throwing = settleJob
            settleJob = scope.launch {
                throwing?.join()
                offset = 0f
            }
            return
        }
        settleJob?.cancel()
        offset = -direction * width * ENTER_FROM_FRACTION
        settleTo(0f, 0f)
    }

    /** How far the neighbouring cover sits from its resting place, for the side it is on. */
    fun peekOffset(forNext: Boolean): Float = offset + (if (forNext) 1f else -1f) * (width + gap)

    private fun settleTo(target: Float, velocity: Float) {
        settleJob?.cancel()
        settleJob = scope.launch {
            animate(
                initialValue = offset,
                targetValue = target,
                initialVelocity = velocity,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)
            ) { value, _ -> offset = value }
        }
    }
}

@Composable
fun rememberSongSwipeState(
    songId: String?,
    canNext: Boolean,
    canPrevious: Boolean,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    peekNext: Boolean = false,
    peekPrevious: Boolean = false
): SongSwipeState {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val state = remember { SongSwipeState(scope) }
    SideEffect {
        state.canNext = { canNext }
        state.canPrevious = { canPrevious }
        state.onNext = onNext
        state.onPrevious = onPrevious
        state.onCommitThreshold = { haptics.tick() }
        state.peekNext = peekNext
        state.peekPrevious = peekPrevious
    }
    LaunchedEffect(songId) { state.onSongChanged() }
    return state
}

/**
 * The gesture half of [SongSwipeState]. Put it on a node that does not itself move with
 * the swipe (before any graphicsLayer translation in the chain), so finger positions and
 * velocity are measured in steady coordinates.
 */
fun Modifier.songSwipe(state: SongSwipeState, enabled: Boolean = true): Modifier =
    if (!enabled) this else pointerInput(state) {
        val fling = 900.dp.toPx()
        val tracker = VelocityTracker()
        detectHorizontalDragGestures(
            onDragStart = {
                state.width = size.width.toFloat()
                state.gap = PEEK_GAP.toPx()
                tracker.resetTracking()
                state.startDrag()
            },
            onHorizontalDrag = { change, amount ->
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                state.dragBy(amount)
            },
            onDragEnd = { state.release(tracker.calculateVelocity().x, fling) },
            onDragCancel = { state.release(0f, fling) }
        )
    }

/**
 * Artwork of the song [step] places away in play order, for the cover that peeks in
 * during a swipe. Null under shuffle, where the visible queue is not the play order.
 */
fun com.suvojeet.suvmusic.core.model.PlayerState.neighbourArtwork(step: Int): String? {
    if (shuffleEnabled || queue.isEmpty() || currentIndex < 0) return null
    val index = currentIndex + step
    val song = queue.getOrNull(index)
        ?: if (repeatMode == com.suvojeet.suvmusic.core.model.RepeatMode.ALL) {
            queue[((index % queue.size) + queue.size) % queue.size]
        } else null
    return song?.thumbnailUrl?.takeIf { it.isNotBlank() }
}
