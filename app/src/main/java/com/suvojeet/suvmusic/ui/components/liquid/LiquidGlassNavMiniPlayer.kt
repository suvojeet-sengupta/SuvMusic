package com.suvojeet.suvmusic.ui.components.liquid

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.ui.components.DominantColors
import com.suvojeet.suvmusic.ui.components.player.miniplayer.rememberMiniPlayerVinylRotation
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop

/**
 * Mini player shown with the liquid glass navigation bar: a floating glass capsule that
 * refracts the same backdrop as the bar and matches its width, so the two read as a pair.
 */
@Composable
fun LiquidGlassNavMiniPlayer(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    dominantColors: DominantColors,
    progressProvider: () -> Float,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    onTap: () -> Unit,
    backdrop: Backdrop,
    barWidth: Dp,
    modifier: Modifier = Modifier,
    userAlpha: Float = 0f,
    artworkShape: String = "ROUNDED_SQUARE"
) {
    val colorScheme = MaterialTheme.colorScheme
    val isInDark = colorScheme.background.luminance() < 0.5f
    val contentColor = colorScheme.onSurface
    val opacity = 1f - userAlpha.coerceIn(0f, 1f)
    val containerColor = colorScheme.surfaceContainer.copy(alpha = 0.55f * opacity)
    val tintColor = dominantColors.primary.copy(alpha = 0.14f * opacity)
    val accent = dominantColors.accent
    val capsule = CircleShape
    val highlight = rememberLiquidGlassHighlight()

    val artShape = when (artworkShape) {
        "CIRCLE", "VINYL" -> CircleShape
        "SQUARE" -> RectangleShape
        else -> RoundedCornerShape(12.dp)
    }
    val thumbnail = remember(song.thumbnailUrl) {
        com.suvojeet.suvmusic.util.ImageUtils.getHighResThumbnailUrl(song.thumbnailUrl, size = 544)
    }
    val vinylRotation = rememberMiniPlayerVinylRotation(artworkShape, isPlaying)

    val pressSource = remember { MutableInteractionSource() }
    val pressed by pressSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "navMiniPress"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .then(
                    if (barWidth > 0.dp) Modifier.width(barWidth)
                    else Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
                .height(56.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .dropShadow(
                    shape = capsule,
                    shadow = Shadow(
                        radius = 12.dp,
                        color = Color.Black,
                        alpha = if (isInDark) 0.25f else 0.12f,
                    ),
                )
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { capsule },
                    effects = {
                        padding = maxOf(padding, 40.dp.toPx())
                        vibrancy()
                        blur(6.dp.toPx(), 6.dp.toPx())
                        lens(
                            refractionHeight = 20.dp.toPx(),
                            refractionAmount = 20.dp.toPx(),
                        )
                    },
                    highlight = { highlight.value.copy(alpha = 0.75f) },
                    onDrawSurface = {
                        drawRect(containerColor)
                        drawRect(tintColor)
                    },
                )
                .clip(capsule)
                .clickable(interactionSource = pressSource, indication = null, onClick = onTap)
        ) {
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val progress = progressProvider().coerceIn(0f, 1f)
                        val inset = size.height / 2f
                        val trackWidth = (size.width - inset * 2f).coerceAtLeast(0f)
                        val h = 2.dp.toPx()
                        val y = size.height - 3.dp.toPx()
                        drawRoundRect(
                            color = contentColor.copy(alpha = 0.12f),
                            topLeft = Offset(inset, y),
                            size = Size(trackWidth, h),
                            cornerRadius = CornerRadius(h / 2f)
                        )
                        if (progress > 0f) {
                            drawRoundRect(
                                color = accent,
                                topLeft = Offset(inset, y),
                                size = Size(trackWidth * progress, h),
                                cornerRadius = CornerRadius(h / 2f)
                            )
                        }
                    }
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 8.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .graphicsLayer { rotationZ = vinylRotation() }
                        .clip(artShape)
                        .background(colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumbnail != null) {
                        AsyncImage(
                            model = thumbnail,
                            contentDescription = song.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = contentColor,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                CapsuleButton(onClick = onPlayPause, contentColor = contentColor) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = contentColor,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = {
                                (scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith
                                    (scaleOut() + fadeOut())
                            },
                            label = "navMiniPlayPause"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = contentColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                if (isPlaying) {
                    CapsuleButton(onClick = onNext, contentColor = contentColor) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = contentColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    CapsuleButton(onClick = onClose, contentColor = contentColor) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = contentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsuleButton(
    onClick: () -> Unit,
    contentColor: Color,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val spec = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
    val scale by animateFloatAsState(if (pressed) 0.85f else 1f, spec, label = "capsuleBtnScale")
    val bgAlpha by animateFloatAsState(if (pressed) 0.14f else 0f, spec, label = "capsuleBtnBg")
    Box(
        modifier = Modifier
            .size(40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(contentColor.copy(alpha = bgAlpha))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}
