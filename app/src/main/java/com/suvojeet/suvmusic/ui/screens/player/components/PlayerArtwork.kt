package com.suvojeet.suvmusic.ui.screens.player.components

import androidx.compose.animation.AnimatedVisibilityScope

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.LinearEasing
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Square
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.suvojeet.suvmusic.core.model.ArtworkShape
import com.suvojeet.suvmusic.core.model.ArtworkSize
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.ui.components.DominantColors
import com.suvojeet.suvmusic.ui.screens.player.getHighResThumbnail
import com.suvojeet.suvmusic.ui.utils.SharedTransitionKeys
import org.koin.compose.koinInject

@Composable
fun AlbumArtwork(
    imageUrl: String?,
    title: String?,
    dominantColors: DominantColors,
    isLoading: Boolean = false,
    isPlaying: Boolean = false,
    isRotatingEnabled: Boolean = false,
    onSwipeLeft: () -> Unit = {},
    onSwipeRight: () -> Unit = {},
    initialShape: ArtworkShape = ArtworkShape.ROUNDED_SQUARE,
    artworkSize: ArtworkSize = ArtworkSize.FULL,
    onShapeChange: ((ArtworkShape) -> Unit)? = null,
    onDoubleTapLeft: () -> Unit = {},
    onDoubleTapRight: () -> Unit = {},
    songId: String? = null,
    canSwipeNext: Boolean = true,
    canSwipePrevious: Boolean = true,
    onDoubleTapLike: (() -> Unit)? = null,
    seekOnDoubleTapSides: Boolean = true,
    nextArtworkUrl: String? = null,
    previousArtworkUrl: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sessionManager: SessionManager = koinInject()
    val colorFlashingEnabled by sessionManager.albumArtColorFlashingEnabledFlow
        .collectAsStateWithLifecycle(initialValue = false)

    val pulseRadius by sessionManager.albumArtPulseRadiusFlow
        .collectAsStateWithLifecycle(initialValue = 1.35f)

    val glowActive = colorFlashingEnabled && isPlaying
    val isLightBackdrop = dominantColors.onBackground.luminance() < 0.5f
    val pulseBaseColor = remember(dominantColors.accent, isLightBackdrop) {
        pulseColorFor(dominantColors.accent, isLightBackdrop)
    }
    val pulseStrength = ((pulseRadius - 1f) / 0.5f).coerceIn(0f, 1f)
    // The phase is read only inside drawBehind, so the pulse redraws each frame
    // without recomposing the artwork (matters a lot on low-end devices).
    val pulsePhase: androidx.compose.runtime.State<Float>? = if (glowActive) {
        rememberInfiniteTransition(label = "art_color_pulse").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse_phase",
        )
    } else null
    val glowColor = if (glowActive) {
        pulseBaseColor.copy(alpha = 0.55f + 0.35f * pulseStrength)
    } else {
        dominantColors.primary.copy(alpha = 0.25f)
    }

    // Shape state - uses initial shape from settings
    var currentShape by remember { mutableStateOf(initialShape) }
    var showShapeMenu by remember { mutableStateOf(false) }
    
    // Sync with external shape changes
    LaunchedEffect(initialShape) {
        currentShape = initialShape
    }
    
    // Use Animatable to maintain rotation even when paused
    val rotationAnimatable = remember { androidx.compose.animation.core.Animatable(0f) }
    
    LaunchedEffect(isPlaying, currentShape, isRotatingEnabled) {
        if (isPlaying && currentShape == ArtworkShape.VINYL && isRotatingEnabled) {
            try {
                // Continuously animate.
                // We use a simple loop to keep it rotating.
                while (true) {
                    rotationAnimatable.animateTo(
                        targetValue = rotationAnimatable.value + 360f,
                        animationSpec = tween(8000, easing = LinearEasing)
                    )
                }
            } finally {
                // Settle on cancellation (key change / leaving the screen) so the
                // Animatable isn't left in a half-finished running state.
                withContext(NonCancellable) { rotationAnimatable.snapTo(rotationAnimatable.value) }
            }
        } else {
            rotationAnimatable.stop()
        }
    }
    
    val currentRotation = when {
        currentShape == ArtworkShape.VINYL -> rotationAnimatable.value
        else -> 0f
    }
    
    // Animate corner radius based on shape - use coerceAtLeast to prevent negative values
    val targetCornerRadius = when (currentShape) {
        ArtworkShape.ROUNDED_SQUARE -> 16.dp
        ArtworkShape.CIRCLE, ArtworkShape.VINYL -> 500.dp // Very large for circle
        ArtworkShape.SQUARE -> 0.dp
    }
    
    val cornerRadius by animateDpAsState(
        targetValue = targetCornerRadius,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy, // Prevent overshooting into negative
            stiffness = Spring.StiffnessLow
        ),
        label = "corner_radius"
    )
    
    // Ensure corner radius is never negative
    val safeCornerRadius = cornerRadius.coerceAtLeast(0.dp)
    
    val swipe = rememberSongSwipeState(
        songId = songId,
        canNext = canSwipeNext,
        canPrevious = canSwipePrevious,
        onNext = onSwipeLeft,
        onPrevious = onSwipeRight,
        peekNext = nextArtworkUrl != null,
        peekPrevious = previousArtworkUrl != null
    )
    val isVinyl = currentShape == ArtworkShape.VINYL

    val currentOnDoubleTapLeft by rememberUpdatedState(onDoubleTapLeft)
    val currentOnDoubleTapRight by rememberUpdatedState(onDoubleTapRight)
    val currentOnLike by rememberUpdatedState(onDoubleTapLike)
    val currentSeekSides by rememberUpdatedState(seekOnDoubleTapSides)
    val seekRun = LocalDoubleTapSeekState.current
    val likeBurst = rememberLikeBurstState()

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val isWideLayout = maxWidth > maxHeight
        val maxFraction = ArtworkSize.MAX_FRACTION

        // Outer fixed-size container to maintain layout stability
        Box(
            modifier = Modifier
                .then(
                    if (isWideLayout) {
                        Modifier.fillMaxHeight(maxFraction).aspectRatio(1f)
                    } else {
                        Modifier.fillMaxWidth(maxFraction).aspectRatio(1f)
                    }
                )
                .pointerInput(Unit) {
                    detectTapGestures(
                        // After a double-tap seek, single taps on the same side keep
                        // seeking (YouTube behaviour) until the run times out.
                        onTap = { offset ->
                            val forward = offset.x >= size.width / 2
                            if (currentSeekSides && seekRun?.isRunActive(forward) == true) {
                                if (forward) currentOnDoubleTapRight() else currentOnDoubleTapLeft()
                            }
                        },
                        onDoubleTap = { offset ->
                            val like = currentOnLike
                            val third = size.width / 3f
                            val inMiddle = offset.x in third..(third * 2)
                            when {
                                like != null && (!currentSeekSides || inMiddle) -> {
                                    likeBurst.fire(offset)
                                    like()
                                }
                                offset.x < size.width / 2 -> currentOnDoubleTapLeft()
                                else -> currentOnDoubleTapRight()
                            }
                        },
                        onLongPress = {
                            showShapeMenu = true
                        }
                    )
                }
                .songSwipe(swipe)
        ) {
            nextArtworkUrl?.let { url ->
                PeekCover(url, forNext = true, swipe = swipe, scaleFraction = artworkSize.fraction / maxFraction, cornerRadius = safeCornerRadius)
            }
            previousArtworkUrl?.let { url ->
                PeekCover(url, forNext = false, swipe = swipe, scaleFraction = artworkSize.fraction / maxFraction, cornerRadius = safeCornerRadius)
            }
            // Inner Box for visual artwork scaling
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Scaling stays about the centre, so every size preset keeps the
                        // artwork optically centred and the vinyl spin / swipe tilt on-axis.
                        val o = swipe.offset
                        val scale = 1f - (kotlin.math.abs(o) / 800f).coerceIn(0f, 0.15f)
                        val rotation = if (isVinyl) o * 0.12f else o / 40f
                        val dynamicScale = (artworkSize.fraction / maxFraction) * scale
                        translationX = o
                        scaleX = dynamicScale
                        scaleY = dynamicScale
                        rotationZ = rotation + currentRotation
                    }
                    .drawBehind {
                        val phase = pulsePhase?.value
                        if (glowActive && phase != null) {
                            val breath = 1f + (-0.1f + 0.22f * phase) * pulseStrength
                            val alpha = (0.3f + 0.2f * pulseStrength) + (0.45f + 0.05f * pulseStrength) * phase
                            val pulseColor = pulseBaseColor.copy(alpha = alpha.coerceIn(0f, 1f))
                            val outer = size.minDimension / 2f * (1.1f + 0.9f * pulseStrength) * breath
                            val inner = (size.minDimension / 2f) / outer
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0f to pulseColor,
                                    (inner * 0.85f) to pulseColor,
                                    1f to Color.Transparent,
                                    center = center,
                                    radius = outer
                                ),
                                radius = outer,
                                center = center
                            )
                        }
                    }
                    .shadow(
                        elevation = if (glowActive) (16f + 20f * pulseStrength).dp else 8.dp,
                        shape = RoundedCornerShape(safeCornerRadius),
                        spotColor = glowColor,
                        ambientColor = glowColor
                    )
                    .clip(RoundedCornerShape(safeCornerRadius))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
            // Main artwork image
            if (!imageUrl.isNullOrEmpty()) {
                // Key the image request to the song as well as the URL. This prevents
                // Coil's previous request state from briefly resurfacing on slower devices.
                androidx.compose.runtime.key(songId, imageUrl) {
                    // Try high-res first, fallback to original on error
                    var model by remember(imageUrl) { mutableStateOf<Any?>(getHighResThumbnail(imageUrl)) }

                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(model)
                            .crossfade(false)
                            .size(600)
                            .listener(
                                onError = { _, _ ->
                                    if (model != imageUrl) {
                                        model = imageUrl
                                    }
                                }
                            )
                            .build(),
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            } else {
                // Fallback: try to use YouTube thumbnail if songId looks like a video ID
                val fallbackUrl = remember(songId) {
                    if (!songId.isNullOrEmpty() && songId.length == 11) {
                        "https://img.youtube.com/vi/$songId/maxresdefault.jpg"
                    } else {
                        null
                    }
                }

                if (fallbackUrl != null) {
                    androidx.compose.runtime.key(songId, fallbackUrl) {
                        var model by remember(fallbackUrl) { mutableStateOf<Any?>(fallbackUrl) }

                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(model)
                                .crossfade(false)
                                .size(600)
                                .listener(
                                    onError = { _, _ ->
                                        if (model == fallbackUrl) {
                                            model = null // Will show icon fallback
                                        }
                                    }
                                )
                                .build(),
                            contentDescription = title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(100.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            
            // Vinyl center hole overlay
            if (currentShape == ArtworkShape.VINYL) {
                VinylCenterOverlay(dominantColors = dominantColors)
            }

            M3ELoadingOverlay(
                isLoading = isLoading,
                dominantColors = dominantColors,
                modifier = Modifier.fillMaxSize()
            )

            LikeBurst(state = likeBurst, color = dominantColors.accent)
        }
    }
    
    // Shape selection popup menu
    if (showShapeMenu) {
        Popup(
            alignment = Alignment.Center,
            onDismissRequest = { showShapeMenu = false },
            properties = PopupProperties(focusable = true)
        ) {
            ShapeSelectionMenu(
                currentShape = currentShape,
                dominantColors = dominantColors,
                onShapeSelected = { shape ->
                    currentShape = shape
                    onShapeChange?.invoke(shape)
                    showShapeMenu = false
                },
                onDismiss = { showShapeMenu = false }
            )
        }
    }
}
}

/**
 * Vinyl record center hole overlay
 */
@Composable
private fun VinylCenterOverlay(dominantColors: DominantColors) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Outer ring
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.9f),
                            Color.Black.copy(alpha = 0.7f),
                            dominantColors.primary.copy(alpha = 0.3f)
                        )
                    )
                )
                .border(2.dp, dominantColors.accent.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            // Inner hole
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
            )
        }
        
        // Vinyl grooves effect
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = 1.dp,
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.1f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.05f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )
    }
}

/**
 * Shape selection menu popup
 */
@Composable
private fun ShapeSelectionMenu(
    currentShape: ArtworkShape,
    dominantColors: DominantColors,
    onShapeSelected: (ArtworkShape) -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .padding(16.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 16.dp,
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Artwork Style",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShapeOption(
                    icon = Icons.Rounded.RoundedCorner,
                    label = "Rounded",
                    isSelected = currentShape == ArtworkShape.ROUNDED_SQUARE,
                    accentColor = dominantColors.accent,
                    onClick = { onShapeSelected(ArtworkShape.ROUNDED_SQUARE) }
                )
                
                ShapeOption(
                    icon = Icons.Default.Circle,
                    label = "Circle",
                    isSelected = currentShape == ArtworkShape.CIRCLE,
                    accentColor = dominantColors.accent,
                    onClick = { onShapeSelected(ArtworkShape.CIRCLE) }
                )
                
                ShapeOption(
                    icon = Icons.Default.Album,
                    label = "Vinyl",
                    isSelected = currentShape == ArtworkShape.VINYL,
                    accentColor = dominantColors.accent,
                    onClick = { onShapeSelected(ArtworkShape.VINYL) }
                )
                
                ShapeOption(
                    icon = Icons.Default.Square,
                    label = "Square",
                    isSelected = currentShape == ArtworkShape.SQUARE,
                    accentColor = dominantColors.accent,
                    onClick = { onShapeSelected(ArtworkShape.SQUARE) }
                )
            }
        }
    }
}

/**
 * Individual shape option button
 */
@Composable
private fun ShapeOption(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val backgroundColor by animateColorAsState(
        targetValue = if (isSelected) accentColor.copy(alpha = 0.2f) else Color.Transparent,
        animationSpec = spring(),
        label = "bg_color"
    )
    
    val iconColor by animateColorAsState(
        targetValue = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(),
        label = "icon_color"
    )
    
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) accentColor else Color.Transparent,
        animationSpec = spring(),
        label = "border_color"
    )
    
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(backgroundColor)
            .border(1.5.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconColor,
            modifier = Modifier.size(28.dp)
        )
        
        Spacer(modifier = Modifier.height(4.dp))
        
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = iconColor,
            fontSize = 10.sp
        )
    }
}

private fun pulseColorFor(accent: Color, lightBackdrop: Boolean): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(accent.toArgb(), hsl)
    hsl[1] = (hsl[1] * 1.25f).coerceIn(0.35f, 1f)
    hsl[2] = if (lightBackdrop) hsl[2].coerceIn(0.28f, 0.4f) else hsl[2].coerceIn(0.55f, 0.7f)
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

@Composable
private fun PeekCover(
    url: String,
    forNext: Boolean,
    swipe: SongSwipeState,
    scaleFraction: Float,
    cornerRadius: androidx.compose.ui.unit.Dp
) {
    val context = LocalContext.current
    val request = remember(url) {
        ImageRequest.Builder(context)
            .data(getHighResThumbnail(url))
            .crossfade(false)
            .size(600)
            .build()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val o = swipe.offset
                val visible = if (forNext) o < -1f else o > 1f
                if (!visible) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val p = swipe.peekOffset(forNext)
                val approach = 1f - (kotlin.math.abs(p) / (swipe.width + 1f)).coerceIn(0f, 1f)
                val s = scaleFraction * (0.86f + 0.14f * approach)
                translationX = p
                scaleX = s
                scaleY = s
                rotationZ = p / 40f
                alpha = 0.55f + 0.45f * approach
            }
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}
