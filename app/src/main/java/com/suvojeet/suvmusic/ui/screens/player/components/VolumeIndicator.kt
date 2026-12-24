package com.suvojeet.suvmusic.ui.screens.player.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suvojeet.suvmusic.ui.components.DominantColors
import kotlin.math.roundToInt

/**
 * In-app volume panel: a frosted pill with a flat-topped fill (iOS Control Centre
 * style), the level in percent and a speaker icon that mutes on tap. Drag or tap
 * anywhere on the pill to set the level.
 */
@Composable
fun VolumeIndicator(
    isVisible: Boolean,
    currentVolume: Int,
    maxVolume: Int,
    dominantColors: DominantColors,
    onVolumeChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val fraction = if (maxVolume > 0) (currentVolume.toFloat() / maxVolume).coerceIn(0f, 1f) else 0f
    val animatedFill by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "VolumeFill"
    )
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val latestMax by rememberUpdatedState(maxVolume)
    val latestVolume by rememberUpdatedState(currentVolume)
    val latestChange by rememberUpdatedState(onVolumeChange)
    var volumeBeforeMute by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }

    // Album colours can be very dark; keep the fill readable on the dark pill.
    val fillColor = androidx.compose.runtime.remember(dominantColors.accent) {
        val a = dominantColors.accent
        if (a.luminance() < 0.3f) androidx.compose.ui.graphics.lerp(a, Color.White, 0.45f) else a
    }
    val onFill = if (fillColor.luminance() > 0.55f) Color.Black else Color.White
    val panel = MaterialTheme.colorScheme.surfaceContainerHigh
    val onPanel = MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(30.dp)

    fun setFromY(y: Float, height: Float) {
        val max = latestMax
        if (max <= 0 || height <= 0f) return
        val newVol = ((1f - y / height) * max).roundToInt().coerceIn(0, max)
        if (newVol != latestVolume && (newVol == 0 || newVol == max)) {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        }
        latestChange(newVol)
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
            slideInHorizontally(spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium)) { it / 2 } +
            scaleIn(spring(stiffness = Spring.StiffnessMedium), initialScale = 0.9f),
        exit = fadeOut(spring(stiffness = Spring.StiffnessHigh)) +
            slideOutHorizontally(spring(stiffness = Spring.StiffnessHigh)) { it / 2 } +
            scaleOut(spring(stiffness = Spring.StiffnessHigh), targetScale = 0.9f),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .width(60.dp)
                .height(228.dp)
                .shadow(16.dp, shape)
                .clip(shape)
                .background(panel.copy(alpha = 0.97f))
                .border(1.dp, onPanel.copy(alpha = 0.10f), shape)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { setFromY(it.y, size.height.toFloat()) },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            setFromY(change.position.y, size.height.toFloat())
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        // The bottom 56 dp is the mute button; the rest sets the level.
                        if (offset.y > size.height - 56.dp.toPx()) {
                            val max = latestMax
                            if (latestVolume > 0) {
                                volumeBeforeMute = latestVolume
                                latestChange(0)
                            } else {
                                latestChange(volumeBeforeMute.takeIf { it > 0 } ?: (max / 3).coerceAtLeast(1))
                            }
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        } else {
                            setFromY(offset.y, size.height.toFloat())
                        }
                    }
                }
        ) {
            // Flat-topped fill rising from the bottom; the pill's clip rounds its base.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(animatedFill)
                    .background(fillColor)
            )

            val percent = (fraction * 100).roundToInt()
            // Text sits in the top 44 dp: dark/light depending on whether the fill reaches it.
            Text(
                text = "$percent%",
                color = if (animatedFill > 0.86f) onFill else onPanel,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
            )
            Icon(
                imageVector = when {
                    fraction == 0f -> Icons.AutoMirrored.Filled.VolumeOff
                    fraction < 0.5f -> Icons.AutoMirrored.Filled.VolumeDown
                    else -> Icons.AutoMirrored.Filled.VolumeUp
                },
                contentDescription = if (fraction == 0f) "Unmute" else "Mute",
                tint = if (animatedFill > 0.12f) onFill else onPanel,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .size(24.dp)
            )
        }
    }
}

/**
 * Composable that listens to System Volume Changes and updates the state.
 */
@Composable
fun SystemVolumeObserver(
    context: Context,
    onVolumeChanged: (Int, Int) -> Unit
) {
    val audioManager = androidx.compose.runtime.remember { 
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager 
    }
    val currentOnVolumeChanged by rememberUpdatedState(onVolumeChanged)

    DisposableEffect(context) {
        val volumeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                    val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    currentOnVolumeChanged(currentVolume, maxVolume)
                }
            }
        }

        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        androidx.core.content.ContextCompat.registerReceiver(
            context, volumeReceiver, filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // Initial check
        val initialCurrent = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val initialMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        currentOnVolumeChanged(initialCurrent, initialMax)

        onDispose {
            context.unregisterReceiver(volumeReceiver)
        }
    }
}
