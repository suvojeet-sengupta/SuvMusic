package com.suvojeet.suvmusic.ui.screens.player.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.rounded.Pause as RoundedPause
import androidx.compose.material.icons.rounded.PlayArrow as RoundedPlayArrow
import androidx.compose.animation.core.tween
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.suvojeet.suvmusic.core.model.RepeatMode
import com.suvojeet.suvmusic.ui.components.DominantColors
import com.suvojeet.suvmusic.ui.components.bounceClick
import com.suvojeet.suvmusic.ui.components.primitives.AnimatedPlayerButton

@Composable
fun PlaybackControls(
    isPlaying: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    dominantColors: DominantColors,
    compact: Boolean = false,
    // When given, a thin ring around the play button traces the song's progress.
    progressProvider: (() -> Float)? = null
) {
    val haptics = com.suvojeet.suvmusic.ui.utils.rememberHaptics()
    // YT Music style sizes — icon kept proportionally smaller so it reads as a
    // play triangle inside the solid white circle rather than filling it.
    val playSize = (if (compact) 64.dp else 84.dp) + if (progressProvider != null) 12.dp else 0.dp
    val playIconSize = if (compact) 34.dp else 46.dp
    val skipIconSize = if (compact) 32.dp else 40.dp
    val secondaryIconSize = if (compact) 24.dp else 28.dp

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Shuffle
        AnimatedPlayerButton(
            icon = Icons.Default.Shuffle,
            contentDescription = "Shuffle",
            tint = if (shuffleEnabled) dominantColors.accent else dominantColors.onBackground.copy(alpha = 0.6f),
            onClick = { haptics.tick(); onShuffleToggle() },
            size = 48.dp,
            iconSize = secondaryIconSize
        )

        // Previous
        AnimatedPlayerButton(
            icon = Icons.Default.SkipPrevious,
            contentDescription = "Previous",
            tint = dominantColors.onBackground,
            onClick = { haptics.tick(); onPrevious() },
            size = 56.dp,
            iconSize = skipIconSize
        )

        // Play/Pause — YouTube-Music-style solid filled circle (white on dark,
        // dark on light) with a contrasting icon and the existing animated swap.
        val playCircleColor = dominantColors.onBackground
        val playIconTint = if (playCircleColor.luminance() > 0.5f) Color.Black else Color.White
        val ringTrack = playCircleColor.copy(alpha = 0.14f)
        val ringColor = dominantColors.accent
        Box(
            modifier = Modifier
                .size(playSize)
                .bounceClick(onClick = { haptics.tick(); onPlayPause() })
                .then(
                    if (progressProvider == null) Modifier
                    else Modifier.drawBehind {
                        // Read only at draw time: progress ticks redraw the ring without
                        // recomposing the controls.
                        val stroke = 3.dp.toPx()
                        val inset = stroke / 2f
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        val topLeft = Offset(inset, inset)
                        drawArc(ringTrack, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                        val sweep = 360f * progressProvider().coerceIn(0f, 1f)
                        if (sweep > 0.5f) drawArc(
                            ringColor, -90f, sweep, false, topLeft, arcSize,
                            style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (progressProvider == null) 0.dp else 7.dp)
                    .background(playCircleColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = {
                        (scaleIn(spring(dampingRatio = 0.5f, stiffness = 500f), initialScale = 0.4f)
                            + fadeIn(tween(90))) togetherWith
                        (scaleOut(tween(110), targetScale = 0.4f) + fadeOut(tween(90)))
                    },
                    label = "playPauseSwap"
                ) { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Rounded.RoundedPause else Icons.Rounded.RoundedPlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = playIconTint,
                        modifier = Modifier.size(playIconSize)
                    )
                }
            }
        }

        // Next
        AnimatedPlayerButton(
            icon = Icons.Default.SkipNext,
            contentDescription = "Next",
            tint = dominantColors.onBackground,
            onClick = { haptics.tick(); onNext() },
            size = 56.dp,
            iconSize = skipIconSize
        )

        // Repeat — keeps AnimatedContent for icon swap between Repeat/RepeatOne modes.
        Box(
            modifier = Modifier
                .size(48.dp)
                .bounceClick(onClick = { haptics.tick(); onRepeatToggle() }),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = repeatMode,
                transitionSpec = {
                    scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn() togetherWith
                    scaleOut() + fadeOut()
                },
                label = "repeatIcon"
            ) { mode ->
                Icon(
                    imageVector = when (mode) {
                        RepeatMode.ONE -> Icons.Default.RepeatOne
                        else -> Icons.Default.Repeat
                    },
                    contentDescription = "Repeat",
                    modifier = Modifier.size(secondaryIconSize),
                    tint = if (mode != RepeatMode.OFF) dominantColors.accent else dominantColors.onBackground.copy(alpha = 0.6f)
                )
            }
        }
    }
}

