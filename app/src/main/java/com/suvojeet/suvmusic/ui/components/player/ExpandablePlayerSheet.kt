package com.suvojeet.suvmusic.ui.components.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.MiniPlayerStyle
import com.suvojeet.suvmusic.ui.components.DominantColors
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

import com.suvojeet.suvmusic.ui.components.player.miniplayer.LiquidGlassMiniPlayer
import com.suvojeet.suvmusic.ui.components.player.miniplayer.PillMiniPlayer
import com.suvojeet.suvmusic.ui.components.player.miniplayer.StandardMiniPlayer
import com.suvojeet.suvmusic.ui.components.player.miniplayer.YTMusicMiniPlayer

/**
 * YouTube Music-style expandable player sheet.
 *
 * This composable manages both the collapsed mini-player row and the expanded
 * full-player content in a single, continuously draggable panel.
 *
 * Architecture:
 * - expansion = 0f → Collapsed mini player (64dp peek)
 * - expansion = 1f → Full-screen player
 * - 0..1 → Smooth interpolation of height, artwork, text alpha
 *
 * Drag gesture is handled internally. The parent only
 * needs to provide a slot for the expanded content.
 */

private val MiniPlayerHeight = 64.dp

@Composable
fun ExpandablePlayerSheet(
    currentSong: Song?,
    isPlaying: Boolean,
    isLoading: Boolean = false,
    progressProvider: () -> Float,
    dominantColors: DominantColors,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit,
    bottomPadding: Float,
    isExpanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    userAlpha: Float = 0f,
    swipeDownToDismissEnabled: Boolean = true,
    style: MiniPlayerStyle = MiniPlayerStyle.YT_MUSIC,
    artworkShape: String = "ROUNDED_SQUARE",
    glassBlurAmount: Float = 50f,
    liquidNavBackdrop: top.yukonga.miuix.kmp.blur.Backdrop? = null,
    liquidNavBarWidth: androidx.compose.ui.unit.Dp = 0.dp,
    expandedContent: @Composable (onCollapse: () -> Unit) -> Unit
) {
    val song = currentSong ?: return
    val coroutineScope = rememberCoroutineScope()

    // Animation State
    val expansion = remember { Animatable(if (isExpanded) 1f else 0f) }

    // Sync with external state
    LaunchedEffect(isExpanded) {
        val target = if (isExpanded) 1f else 0f
        if (expansion.value != target) {
            expansion.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = 350,
                    easing = FastOutSlowInEasing
                )
            )
        }
    }

    val density = LocalDensity.current
    val view = LocalView.current
    val screenHeightPx = view.height.toFloat()
    val miniPlayerHeightPx = with(density) { MiniPlayerHeight.toPx() }

    // Total drag range from (MiniPlayer + Nav Bar) to Full Screen
    // For YT_MUSIC, we reduce the visual gap (approx 12dp)
    // to sit flush against the navbar content.
    val stylePaddingOffset = when {
        liquidNavBackdrop != null -> 0f
        else -> when (style) {
            MiniPlayerStyle.YT_MUSIC -> with(density) { 14.dp.toPx() }
            MiniPlayerStyle.LIQUID_GLASS -> with(density) { 6.dp.toPx() }
            else -> with(density) { 2.dp.toPx() }
        }
    }
    val adjustedBottomPadding = (bottomPadding - stylePaddingOffset).coerceAtLeast(0f)

    val collapsedHeightPx = miniPlayerHeightPx + adjustedBottomPadding
    val dragRange = (screenHeightPx - (miniPlayerHeightPx + bottomPadding)).coerceAtLeast(1f)

    // Back Handler to collapse on system back gesture
    BackHandler(enabled = isExpanded) {
        onExpandChange(false)
        coroutineScope.launch {
            expansion.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
        }
    }

    // The entire expandable panel. Height / alpha / offset all interpolate with the
    // drag `expansion`, but we read `expansion.value` ONLY inside layout/draw-phase
    // lambdas (.layout{}, .graphicsLayer{}, .offset{}) — never in the composition
    // scope. That keeps this sheet (and the heavy expandedContent / PlayerScreen it
    // hosts) from recomposing on every animation frame; the interpolation still runs
    // smoothly because layout/draw re-read the value each frame without recomposing.
    Box(
        modifier = modifier
            .fillMaxWidth()
            // Panel height: lerp from mini player (+ padding) to full screen, measured
            // in the layout phase so a height change doesn't trigger recomposition.
            .layout { measurable, constraints ->
                val h = ((miniPlayerHeightPx + bottomPadding) +
                    dragRange * expansion.value.coerceAtLeast(0f)).roundToInt()
                val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                layout(placeable.width, h) { placeable.place(0, 0) }
            }
            // Removed pointerInput from here to allow clicks to pass through to Nav Bar in the transparent area
    ) {
        // ── Collapsed Mini Player Row ──
        // Visible when expansion < ~0.4 (fades out as it expands) or while it's being
        // swipe-dismissed (expansion < 0). Gated by a derivedStateOf boolean so this
        // block is added/removed at most once per transition, not every frame.
        val showMiniPlayer by remember { derivedStateOf { expansion.value < 0.4f } }
        // Horizontal swipe on the mini player skips tracks (left = next, right =
        // previous), matching the YT Music / Spotify convention. The row follows
        // the finger and springs back after the skip fires.
        val horizontalDrag = remember { Animatable(0f) }
        val skipThresholdPx = with(density) { 96.dp.toPx() }
        if (showMiniPlayer) {
            CollapsedMiniPlayer(
                song = song,
                isPlaying = isPlaying,
                isLoading = isLoading,
                dominantColors = dominantColors,
                progressProvider = progressProvider,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onClose = onClose,
                userAlpha = userAlpha,
                style = style,
                artworkShape = artworkShape,
                glassBlurAmount = glassBlurAmount,
                liquidNavBackdrop = liquidNavBackdrop,
                liquidNavBarWidth = liquidNavBarWidth,
                onTap = {
                    coroutineScope.launch {
                        expansion.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = 350,
                                easing = FastOutSlowInEasing
                            )
                        )
                        onExpandChange(true)
                    }
                },
                modifier = Modifier
                     .fillMaxWidth()
                     .height(MiniPlayerHeight)
                     .align(Alignment.TopCenter)
                     // When collapsed (expansion≈0), offset the mini player down to
                     // close the gap. Read in the layout phase to avoid recomposition.
                     .offset {
                         val e = expansion.value
                         val px = if (e >= 0f) (bottomPadding - adjustedBottomPadding) * (1f - e) else 0f
                         IntOffset(0, px.roundToInt())
                     }
                     .graphicsLayer {
                         // Follow the finger during a horizontal skip swipe.
                         translationX = horizontalDrag.value
                         // Base fade: the mini player fades out as the panel expands.
                         alpha = (1f - expansion.value * 2.5f).coerceIn(0f, 1f)
                         // Visual feedback for swipe down to dismiss. Use a
                         // 1:1 mapping (drag distance → translation) so the
                         // mini player follows the finger naturally, and
                         // also fade as the user pulls it down so the
                         // dismiss intent reads even before they reach the
                         // threshold.
                         if (expansion.value < 0f && swipeDownToDismissEnabled) {
                             translationY = -expansion.value * dragRange
                             alpha = (1f + expansion.value * 1.5f).coerceIn(0.25f, 1f)
                         }
                     }
                     .zIndex(if (isExpanded) 0f else 1f)
                     // Horizontal swipe → skip track (left = next, right = previous)
                     .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                coroutineScope.launch {
                                    val total = horizontalDrag.value
                                    when {
                                        total <= -skipThresholdPx -> onNext()
                                        total >= skipThresholdPx -> onPrevious()
                                    }
                                    horizontalDrag.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                                }
                            },
                            onDragCancel = {
                                coroutineScope.launch {
                                    horizontalDrag.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                coroutineScope.launch {
                                    horizontalDrag.snapTo(horizontalDrag.value + dragAmount)
                                }
                            }
                        )
                    }
                     // Add gesture detection to MiniPlayer
                     .pointerInput(swipeDownToDismissEnabled) {
                        // Swipe-down-to-dismiss is gated on the user
                        // setting. The dismiss threshold is intentionally
                        // small (~5% of the drag range, ~25–35dp) so a
                        // confident downward flick reliably triggers it
                        // — the previous 10% threshold required a
                        // long, deliberate drag that often felt unresponsive.
                        val dismissThreshold = -0.05f
                        val expandThreshold = 0.15f
                        val flingVelocityPx = 600.dp.toPx()
                        val velocityTracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        var dragTotal = 0f
                        detectVerticalDragGestures(
                            onDragStart = {
                                velocityTracker.resetTracking()
                                dragTotal = 0f
                            },
                            onDragEnd = {
                                val velocityY = velocityTracker.calculateVelocity().y
                                coroutineScope.launch {
                                    if (expansion.value <= dismissThreshold && swipeDownToDismissEnabled) {
                                        // Animate the mini player off the bottom edge before
                                        // calling onClose so the dismiss reads as motion
                                        // rather than a hard cut.
                                        expansion.animateTo(
                                            targetValue = -0.6f,
                                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                                        )
                                        onClose()
                                        expansion.snapTo(0f)
                                    } else {
                                        val targetValue = when {
                                            velocityY < -flingVelocityPx -> 1f
                                            velocityY > flingVelocityPx -> 0f
                                            expansion.value > expandThreshold -> 1f
                                            else -> 0f
                                        }
                                        expansion.animateTo(
                                            targetValue = targetValue,
                                            animationSpec = tween(
                                                durationMillis = 250,
                                                easing = FastOutSlowInEasing
                                            )
                                        )
                                        onExpandChange(targetValue == 1f)
                                    }
                                }
                            },
                            onDragCancel = {
                                coroutineScope.launch {
                                    val targetValue = if (expansion.value > expandThreshold) 1f else 0f
                                    expansion.animateTo(
                                        targetValue = targetValue,
                                        animationSpec = tween(
                                            durationMillis = 250,
                                            easing = FastOutSlowInEasing
                                        )
                                    )
                                    onExpandChange(targetValue == 1f)
                                }
                            },
                            onVerticalDrag = { change, dragAmount ->
                                dragTotal += dragAmount
                                velocityTracker.addPosition(change.uptimeMillis, androidx.compose.ui.geometry.Offset(0f, dragTotal))
                                change.consume()
                                val delta = -dragAmount / dragRange
                                coroutineScope.launch {
                                    // Allow the mini player to be pulled
                                    // further down (-0.7) so the user gets
                                    // visual feedback throughout the drag,
                                    // not just up to the dismiss threshold.
                                    val minExpansion = if (swipeDownToDismissEnabled) -0.7f else 0f
                                    expansion.snapTo(
                                        (expansion.value + delta).coerceIn(minExpansion, 1f)
                                    )
                                }
                            }
                        )
                    }
             )
        }

        // ── Expanded Full Player ──
        // Composed only once expansion crosses ~0.3. Gated by a derivedStateOf so the
        // heavy expandedContent (full PlayerScreen) is added at most once per
        // transition rather than re-invoked on every animation frame.
        val showFullPlayer by remember { derivedStateOf { expansion.value > 0.3f } }
        if (showFullPlayer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = ((expansion.value - 0.3f) / 0.7f).coerceIn(0f, 1f) }
                    .zIndex(if (isExpanded) 1f else 0f)
                    // Add gesture detection to Full Player
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                // Threshold 0.8f makes it easier to collapse (only need to drag down 20%)
                                val targetValue = if (expansion.value > 0.8f) 1f else 0f 
                                
                                coroutineScope.launch {
                                     expansion.animateTo(
                                        targetValue = targetValue,
                                        animationSpec = tween(
                                            durationMillis = 250,
                                            easing = FastOutSlowInEasing
                                        )
                                    )
                                    onExpandChange(targetValue == 1f)
                                }
                            },
                            onDragCancel = {
                                coroutineScope.launch {
                                    val targetValue = if (expansion.value > 0.8f) 1f else 0f
                                    expansion.animateTo(
                                        targetValue = targetValue,
                                        animationSpec = tween(
                                            durationMillis = 250,
                                            easing = FastOutSlowInEasing
                                        )
                                    )
                                    onExpandChange(targetValue == 1f)
                                }
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                val delta = -dragAmount / dragRange
                                coroutineScope.launch {
                                    expansion.snapTo(
                                        (expansion.value + delta).coerceIn(0f, 1f)
                                    )
                                }
                            }
                        )
                    }
            ) {
                expandedContent {
                    // onCollapse callback
                    coroutineScope.launch {
                        expansion.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(
                                durationMillis = 300,
                                easing = FastOutSlowInEasing
                            )
                        )
                        onExpandChange(false)
                    }
                }
            }
        }
    }
}

/**
 * The collapsed mini player row — a compact horizontal bar showing
 * artwork, song title/artist, and play/next controls.
 */
@Composable
private fun CollapsedMiniPlayer(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean = false,
    dominantColors: DominantColors,
    progressProvider: () -> Float,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    onTap: () -> Unit,
    userAlpha: Float = 0f,
    style: MiniPlayerStyle = MiniPlayerStyle.YT_MUSIC,
    artworkShape: String = "ROUNDED_SQUARE",
    glassBlurAmount: Float = 50f,
    liquidNavBackdrop: top.yukonga.miuix.kmp.blur.Backdrop? = null,
    liquidNavBarWidth: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    if (liquidNavBackdrop != null) {
        com.suvojeet.suvmusic.ui.components.liquid.LiquidGlassNavMiniPlayer(
            song = song,
            isPlaying = isPlaying,
            isLoading = isLoading,
            dominantColors = dominantColors,
            progressProvider = progressProvider,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onClose = onClose,
            onTap = onTap,
            backdrop = liquidNavBackdrop,
            barWidth = liquidNavBarWidth,
            userAlpha = userAlpha,
            artworkShape = artworkShape,
            modifier = modifier
        )
        return
    }
    when (style) {
        MiniPlayerStyle.LIQUID_GLASS -> {
            LiquidGlassMiniPlayer(
                song = song,
                isPlaying = isPlaying,
                isLoading = isLoading,
                dominantColors = dominantColors,
                progressProvider = progressProvider,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onClose = onClose,
                onTap = onTap,
                userAlpha = userAlpha,
                artworkShape = artworkShape,
                blurAmount = glassBlurAmount,
                modifier = modifier
            )
        }
        MiniPlayerStyle.FLOATING_PILL -> {
            PillMiniPlayer(
                song = song,
                isPlaying = isPlaying,
                isLoading = isLoading,
                dominantColors = dominantColors,
                progressProvider = progressProvider,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onClose = onClose,
                onTap = onTap,
                userAlpha = userAlpha,
                artworkShape = artworkShape,
                modifier = modifier
            )
        }
        MiniPlayerStyle.YT_MUSIC -> {
            YTMusicMiniPlayer(
                song = song,
                isPlaying = isPlaying,
                isLoading = isLoading,
                dominantColors = dominantColors,
                progressProvider = progressProvider,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onClose = onClose,
                onTap = onTap,
                userAlpha = userAlpha,
                artworkShape = artworkShape,
                modifier = modifier
            )
        }
        else -> {
            StandardMiniPlayer(
                song = song,
                isPlaying = isPlaying,
                isLoading = isLoading,
                dominantColors = dominantColors,
                progressProvider = progressProvider,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onClose = onClose,
                onTap = onTap,
                userAlpha = userAlpha,
                artworkShape = artworkShape,
                modifier = modifier
            )
        }
    }
}

