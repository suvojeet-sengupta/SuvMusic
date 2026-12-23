package com.suvojeet.suvmusic.ui.screens.player.styles

import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.border
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.window.core.layout.WindowSizeClass
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.suvojeet.suvmusic.core.model.ArtworkShape
import com.suvojeet.suvmusic.core.model.ArtworkSize
import com.suvojeet.suvmusic.core.model.DeviceType
import com.suvojeet.suvmusic.core.model.OutputDevice
import com.suvojeet.suvmusic.core.model.PlayerState
import com.suvojeet.suvmusic.core.model.SeekbarStyle
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.ui.screens.player.components.LikeBurst
import com.suvojeet.suvmusic.ui.screens.player.components.SongSwipeState
import com.suvojeet.suvmusic.ui.screens.player.components.neighbourArtwork
import com.suvojeet.suvmusic.ui.screens.player.components.MediaModeSwitch
import com.suvojeet.suvmusic.ui.screens.player.components.VideoSurface
import com.suvojeet.suvmusic.ui.screens.player.components.rememberLikeBurstState
import com.suvojeet.suvmusic.ui.screens.player.components.rememberSongSwipeState
import com.suvojeet.suvmusic.ui.screens.player.components.songSwipe
import com.suvojeet.suvmusic.data.repository.SponsorSegment
import com.suvojeet.suvmusic.player.SleepTimerOption
import com.suvojeet.suvmusic.ui.components.DominantColors
import com.suvojeet.suvmusic.ui.screens.player.PlayerScreenActions
import com.suvojeet.suvmusic.ui.screens.player.components.GlassArtBackground
import com.suvojeet.suvmusic.ui.screens.player.components.M3ELoadingOverlay
import com.suvojeet.suvmusic.ui.screens.player.components.SystemVolumeObserver
import com.suvojeet.suvmusic.ui.utils.rememberHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val FrostInk = Color.White
private val FrostSoft = Color.White.copy(alpha = 0.78f)
private val FrostFill = Color.White.copy(alpha = 0.11f)
private val FrostFillLit = Color.White.copy(alpha = 0.2f)
private val LineThin = 6.dp
private val LineThick = 12.dp
private val LineStretch = 24.dp
private const val FrostBlurPx = 90f
private const val FrostDriftMillis = 14_000

// One set of chrome tokens so every Frost control shares edges, height and icon size.
private val FrostEdge = 26.dp
private val FrostChip = 36.dp
private val FrostChipIcon = 16.dp
private val FrostChipText = 13.sp

// Frost's signature: a hairline "ice edge", lit at the top and fading down, as if light
// were catching the rim of frosted glass. Every Frost chip uses it.
private val FrostIceEdge = Brush.verticalGradient(
    listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.06f))
)

private fun Modifier.frostGlass(): Modifier = this
    .clip(CircleShape)
    .background(FrostFill)
    .border(1.dp, FrostIceEdge, CircleShape)

@Composable
fun FrostPlayerStyle(
    song: Song?,
    playerState: PlayerState,
    playbackInfo: PlayerState,
    dominantColors: DominantColors,
    currentArtworkShape: ArtworkShape,
    currentArtworkSize: ArtworkSize,
    currentSeekbarStyle: SeekbarStyle,
    sponsorSegments: List<SponsorSegment>,
    audioArEnabled: Boolean,
    isRotatingEnabled: Boolean,
    player: Player?,
    isFullScreen: Boolean,
    isCompactHeight: Boolean,
    useWideLayout: Boolean,
    actions: PlayerScreenActions,
    onShowActions: () -> Unit,
    onShowQueue: () -> Unit,
    onShowLyrics: () -> Unit,
    onShowRelated: () -> Unit,
    onShowDevices: () -> Unit,
    onShowSleepTimer: () -> Unit,
    onShowPlaybackSpeed: () -> Unit,
    onShowEqualizer: () -> Unit,
    onShowListenTogether: () -> Unit,
    handleDoubleTapSeek: (Boolean) -> Unit,
    onShapeChange: (ArtworkShape) -> Unit,
    onSeekbarStyleChange: (SeekbarStyle) -> Unit,
    onRecenterAr: () -> Unit,
    onSetFullScreen: (Boolean) -> Unit,
    isSwitchingMode: Boolean = false,
    sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    sleepTimerRemainingMs: Long? = null,
    progressProvider: () -> Float = { 0f },
    positionProvider: () -> Long = { 0L },
    durationProvider: () -> Long = { 0L },
    isAIEnabled: Boolean = false,
    aiStatus: String? = null,
    windowSizeClass: WindowSizeClass? = null
) {
    if (useWideLayout) {
        Box(Modifier.fillMaxSize()) {
            GlassArtBackground(
                thumbnailUrl = song?.thumbnailUrl,
                isDarkTheme = true,
                isVideoMode = playerState.isVideoMode,
                dominantColors = dominantColors
            )
            ClassicPlayerStyle(
                song, playerState, playbackInfo, dominantColors, currentArtworkShape, currentArtworkSize,
                currentSeekbarStyle, sponsorSegments, audioArEnabled, isRotatingEnabled, player,
                isFullScreen, isCompactHeight, useWideLayout, actions,
                onShowActions, onShowQueue, onShowLyrics, onShowRelated, onShowDevices, onShowSleepTimer,
                onShowPlaybackSpeed, onShowEqualizer, onShowListenTogether, handleDoubleTapSeek,
                onShapeChange, onSeekbarStyleChange, onRecenterAr, onSetFullScreen, isSwitchingMode,
                sleepTimerOption, sleepTimerRemainingMs, progressProvider, positionProvider, durationProvider,
                isAIEnabled, aiStatus, windowSizeClass
            )
        }
        return
    }

    val haptics = rememberHaptics()
    val loading = playerState.isLoading || isSwitchingMode
    val scope = rememberCoroutineScope()
    val nextArt = playerState.neighbourArtwork(1)
    val previousArt = playerState.neighbourArtwork(-1)
    val swipe = rememberSongSwipeState(
        songId = song?.id,
        canNext = playerState.hasNext,
        canPrevious = playerState.hasPrevious,
        onNext = actions.onSwipeNext,
        onPrevious = actions.onSwipePrevious,
        peekNext = nextArt != null,
        peekPrevious = previousArt != null
    )
    val likeBurst = rememberLikeBurstState()
    val latestLike by rememberUpdatedState(actions.onToggleLike)
    val liked by rememberUpdatedState(playerState.isLiked)

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val coverSide = maxWidth
        val compact = maxHeight < 700.dp

        FrostBackdrop(
            url = song?.thumbnailUrl,
            dominantColors = dominantColors,
            coverSide = coverSide,
            isPlaying = playerState.isPlaying,
            swipe = swipe,
            nextUrl = nextArt,
            previousUrl = previousArt,
            modifier = Modifier.fillMaxSize()
        )

        val showVideo = playerState.isVideoMode && player != null && !isFullScreen
        val latestShowVideo by rememberUpdatedState(showVideo)
        val latestFullScreen by rememberUpdatedState(onSetFullScreen)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { if (latestShowVideo) latestFullScreen(true) },
                        onDoubleTap = { at ->
                            likeBurst.fire(at)
                            haptics.thump()
                            if (!liked) latestLike()
                        }
                    )
                }
                .songSwipe(swipe, enabled = !showVideo)
        ) {
            AnimatedVisibility(
                visible = showVideo,
                enter = fadeIn(tween(420)),
                exit = fadeOut(tween(260)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black,
                                0.8f to Color.Black,
                                1f to Color.Black.copy(alpha = 0f)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    player?.let {
                        VideoSurface(
                            player = it,
                            modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 28.dp),
                            letterboxColor = Color.Transparent
                        )
                    }
                }
            }
            M3ELoadingOverlay(isLoading = loading, dominantColors = dominantColors, modifier = Modifier.fillMaxSize())
            LikeBurst(state = likeBurst, color = dominantColors.accent)
        }

        // Close and the song/video switch share one row on the same 26dp edges as the
        // controls below, instead of a centred grabber crowding a pill pinned at 16dp.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = FrostEdge)
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FrostRoundButton(
                icon = Icons.Default.KeyboardArrowDown,
                description = "Close player",
                onClick = actions.onBack,
                iconSize = 24.dp
            )
            Spacer(Modifier.weight(1f))
            if (song?.source == SongSource.YOUTUBE) {
                FrostModePill(
                    isVideoMode = playerState.isVideoMode,
                    onToggle = { haptics.tick(); actions.onToggleVideoMode() }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = FrostEdge)
        ) {
            Spacer(Modifier.weight(1f))

            FrostTitleRow(
                song = song,
                isPlaying = playerState.isPlaying,
                isLiked = playerState.isLiked,
                onLike = { haptics.tick(); actions.onToggleLike() },
                onMore = onShowActions,
                onArtistClick = actions.onArtistClick
            )

            Spacer(Modifier.height(if (compact) 14.dp else 20.dp))

            FrostSeek(
                progressProvider = progressProvider,
                positionProvider = positionProvider,
                durationProvider = durationProvider,
                onSeek = actions.onSeekTo
            )

            FrostTransport(
                isPlaying = playerState.isPlaying,
                compact = compact,
                onPrevious = { haptics.tick(); actions.onPrevious() },
                onPlayPause = { haptics.thump(); actions.onPlayPause() },
                onNext = { haptics.tick(); actions.onNext() }
            )

            FrostVolume()

            Spacer(Modifier.height(if (compact) 8.dp else 14.dp))

            // Only the output pill is weighted: a second weighted Spacer used to take half
            // of the free width and cut device names down to "Ech…".
            Row(
                modifier = Modifier.fillMaxWidth().height(44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FrostOutputPill(
                    device = playerState.selectedDevice,
                    onClick = onShowDevices,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(12.dp))
                FrostPagesPill(onLyrics = onShowLyrics, onQueue = onShowQueue)
            }

            Spacer(Modifier.height(if (compact) 6.dp else 12.dp))
        }
    }
}

@Composable
private fun FrostBackdrop(
    url: String?,
    dominantColors: DominantColors,
    coverSide: Dp,
    isPlaying: Boolean,
    swipe: SongSwipeState,
    nextUrl: String?,
    previousUrl: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val soft = remember(url) { ImageRequest.Builder(context).data(url).size(96).crossfade(500).build() }
    val softPainter = rememberAsyncImagePainter(soft)
    val blur = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            android.graphics.RenderEffect.createBlurEffect(FrostBlurPx, FrostBlurPx, android.graphics.Shader.TileMode.MIRROR)
                .asComposeRenderEffect()
        } else null
    }

    // The drift only runs while music plays. An always-on infinite transition kept
    // the whole screen redrawing at the display rate (120 Hz) even when paused.
    // It resumes from where it stopped, so pausing never makes the blobs jump.
    val phase = remember { Animatable(0f) }
    val forward = remember { booleanArrayOf(true) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            val target = if (forward[0]) 1f else 0f
            val millis = (FrostDriftMillis * abs(target - phase.value)).roundToInt().coerceAtLeast(16)
            phase.animateTo(target, tween(millis, easing = LinearEasing))
            forward[0] = !forward[0]
        }
    }
    val glare = (dominantColors.artLuminance.coerceAtLeast(0f) - 0.55f).coerceIn(0f, 0.45f) / 0.45f

    Box(modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    renderEffect = blur
                    clip = true
                }
        ) {
            Image(
                painter = softPainter,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(coverSide)
            )
            Image(
                painter = softPainter,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(coverSide)
                    .graphicsLayer { scaleY = -1f }
            )
            Box(Modifier.fillMaxSize().background(dominantColors.primary))
        }

        // Each blob is drawn once into its own layer and moved with a layer translation,
        // so a drift frame only recomposites on the GPU instead of re-rasterising two
        // full-screen radial gradients.
        FrostBlob(
            color = dominantColors.accent.copy(alpha = 0.34f),
            radiusOfWidth = 0.75f,
            start = Offset(0.15f, 0.62f),
            travel = Offset(0.5f, 0.12f),
            phase = { phase.value }
        )
        FrostBlob(
            color = dominantColors.secondary.copy(alpha = 0.38f),
            radiusOfWidth = 0.8f,
            start = Offset(0.9f, 0.85f),
            travel = Offset(-0.55f, -0.1f),
            phase = { phase.value }
        )

        // Full-bleed cover: load the full-size art, not the small stored thumbnail.
        com.suvojeet.suvmusic.ui.components.SharpAsyncImage(
            url = url,
            crossfadeMillis = 500,
            modifier = Modifier
                .fillMaxWidth()
                .height(coverSide)
                .graphicsLayer {
                    translationX = swipe.offset
                    alpha = 1f - (abs(swipe.offset) / size.width).coerceIn(0f, 0.6f)
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Black,
                            0.62f to Color.Black,
                            0.8f to Color.Black.copy(alpha = 0.55f),
                            1f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        )

        nextUrl?.let { FrostPeek(it, forNext = true, swipe = swipe, coverSide = coverSide) }
        previousUrl?.let { FrostPeek(it, forNext = false, swipe = swipe, coverSide = coverSide) }

        Box(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val top = coverSide.toPx() * 0.7f
                    // Bright covers wash out the white controls, so the shade deepens with the glare.
                    val shade = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.35f to Color.Black.copy(alpha = 0.26f + 0.14f * glare),
                        1f to Color.Black.copy(alpha = 0.34f + 0.16f * glare),
                        startY = top,
                        endY = size.height
                    )
                    val glareShade = Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.3f),
                        startY = top * 0.85f,
                        endY = top * 1.15f
                    )
                    onDrawBehind {
                        drawRect(shade, topLeft = Offset(0f, top), size = Size(size.width, size.height - top))
                        if (glare > 0.01f) drawRect(glareShade, alpha = glare)
                    }
                }
        )
    }
}

@Composable
private fun FrostBlob(
    color: Color,
    radiusOfWidth: Float,
    start: Offset,
    travel: Offset,
    phase: () -> Float
) {
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = phase()
                translationX = size.width * travel.x * p
                translationY = size.height * travel.y * p
            }
            .drawWithCache {
                val radius = size.width * radiusOfWidth
                val center = Offset(size.width * start.x, size.height * start.y)
                val brush = Brush.radialGradient(listOf(color, Color.Transparent), center, radius)
                onDrawBehind { drawCircle(brush, radius = radius, center = center) }
            }
    )
}

@Composable
private fun FrostPeek(url: String, forNext: Boolean, swipe: SongSwipeState, coverSide: Dp) {
    com.suvojeet.suvmusic.ui.components.SharpAsyncImage(
        url = url,
        crossfadeMillis = 500,
        modifier = Modifier
            .fillMaxWidth()
            .height(coverSide)
            .graphicsLayer {
                val o = swipe.offset
                if (if (forNext) o >= -1f else o <= 1f) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val p = swipe.peekOffset(forNext)
                translationX = p
                alpha = 1f - (abs(p) / size.width).coerceIn(0f, 0.6f)
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black,
                        0.62f to Color.Black,
                        0.8f to Color.Black.copy(alpha = 0.55f),
                        1f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    )
}

@Composable
private fun FrostTitleRow(
    song: Song?,
    isPlaying: Boolean,
    isLiked: Boolean,
    onLike: () -> Unit,
    onMore: () -> Unit,
    onArtistClick: (String) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = song?.title.orEmpty(),
                transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(200)) },
                label = "frostTitle"
            ) { title ->
                Text(
                    text = title,
                    color = FrostInk,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    maxLines = 1,
                    // A long title only scrolls while music plays; an endless marquee kept
                    // the screen redrawing at 120 Hz while paused. Paused, it ellipsizes.
                    overflow = if (isPlaying) TextOverflow.Clip else TextOverflow.Ellipsis,
                    modifier = if (isPlaying) {
                        Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500)
                    } else Modifier
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = song?.artist.orEmpty(),
                color = FrostSoft,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable {
                    (song?.artistId ?: song?.artist)?.let(onArtistClick)
                }
            )
        }
        Spacer(Modifier.width(12.dp))
        val likeScale by animateFloatAsState(
            if (isLiked) 1.15f else 1f,
            spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium),
            label = "frostLike"
        )
        FrostRoundButton(
            icon = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            description = "Like",
            onClick = onLike,
            iconScale = likeScale
        )
        Spacer(Modifier.width(10.dp))
        FrostRoundButton(icon = Icons.Default.MoreHoriz, description = "More", onClick = onMore)
    }
}

@Composable
private fun FrostRoundButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    iconScale: Float = 1f,
    iconSize: Dp = 18.dp
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "frostRound")
    Box(
        modifier = Modifier
            .size(FrostChip)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .frostGlass()
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = FrostInk,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer { scaleX = iconScale; scaleY = iconScale }
        )
    }
}

@Composable
private fun FrostLine(
    value: () -> Float,
    onDrag: (Float) -> Unit,
    onRelease: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val held = remember { Animatable(0f) }
    var stretch by remember { mutableFloatStateOf(0f) }
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val latestDrag by rememberUpdatedState(onDrag)
    val latestRelease by rememberUpdatedState(onRelease)
    val latestValue by rememberUpdatedState(value)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                val reach = LineStretch.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var travelled = 0f
                    val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        change.consume()
                        travelled = over
                    }
                    if (first == null) {
                        // No drag: a plain tap jumps straight to the tapped spot.
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && up.changedToUp() && !up.isConsumed) {
                            up.consume()
                            val tapped = (up.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            latestDrag(tapped)
                            latestRelease(tapped)
                            scope.launch {
                                held.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 700f))
                                held.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 380f))
                            }
                        }
                        return@awaitEachGesture
                    }
                    scope.launch { held.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 500f)) }
                    val track = size.width.toFloat().coerceAtLeast(1f)
                    val start = latestValue().coerceIn(0f, 1f)
                    fun follow() {
                        val raw = start + travelled / track
                        val clamped = raw.coerceIn(0f, 1f)
                        dragValue = clamped
                        latestDrag(clamped)
                        val over = when {
                            raw > 1f -> (raw - 1f) * track
                            raw < 0f -> raw * track
                            else -> 0f
                        }
                        stretch = reach * (over / (abs(over) + reach)) * 1.4f
                    }
                    follow()
                    horizontalDrag(first.id) { change ->
                        travelled += change.positionChange().x
                        change.consume()
                        follow()
                    }
                    dragValue?.let(latestRelease)
                    dragValue = null
                    val from = stretch
                    scope.launch {
                        animate(from, 0f, animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f)) { v, _ -> stretch = v }
                    }
                    scope.launch { held.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 380f)) }
                }
            }
            .drawWithCache {
                val thin = LineThin.toPx()
                val thick = LineThick.toPx()
                val reach = LineStretch.toPx()
                onDrawBehind {
                    val h = held.value.coerceIn(0f, 1.2f)
                    val s = stretch
                    val pull = (abs(s) / reach).coerceIn(0f, 1f)
                    val left = minOf(s, 0f)
                    val right = size.width + maxOf(s, 0f)
                    val thickness = (thin + (thick - thin) * h) * (1f - 0.18f * pull)
                    val top = size.height / 2f - thickness / 2f
                    val radius = CornerRadius(thickness / 2f)
                    drawRoundRect(Color.White.copy(alpha = 0.22f + 0.08f * h), Offset(left, top), Size(right - left, thickness), radius)
                    val level = (dragValue ?: latestValue()).coerceIn(0f, 1f)
                    val filled = (right - left) * level
                    if (filled > 0.5f) {
                        drawRoundRect(Color.White, Offset(left, top), Size(filled.coerceAtLeast(thickness), thickness), radius)
                    }
                }
            }
    )
}

@Composable
private fun FrostSeek(
    progressProvider: () -> Float,
    positionProvider: () -> Long,
    durationProvider: () -> Long,
    onSeek: (Long) -> Unit
) {
    var preview by remember { mutableStateOf<Float?>(null) }
    Column {
        FrostLine(
            value = { preview ?: progressProvider() },
            onDrag = { preview = it },
            onRelease = { p ->
                val duration = durationProvider()
                if (duration > 0) onSeek((p * duration).toLong())
                preview = null
            }
        )
        val position = preview?.let { (it * durationProvider()).toLong() } ?: positionProvider()
        val duration = durationProvider()
        Row(Modifier.fillMaxWidth()) {
            Text(formatFrostTime(position), color = FrostSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("-" + formatFrostTime((duration - position).coerceAtLeast(0L)), color = FrostSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun formatFrostTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun FrostTransport(
    isPlaying: Boolean,
    compact: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val rowHeight = if (compact) 84.dp else 112.dp
    BoxWithConstraints(Modifier.fillMaxWidth().height(rowHeight)) {
        val w = maxWidth
        val touch = minOf(if (compact) 64.dp else 76.dp, w * 0.27f)
        val centres = floatArrayOf(0.215f, 0.5f, 0.785f)
        FrostGlyphButton(
            icon = Icons.Rounded.SkipPrevious,
            description = "Previous",
            iconSize = if (compact) 46.dp else 54.dp,
            touch = touch,
            onClick = onPrevious,
            modifier = Modifier.align(Alignment.CenterStart).offset(x = w * centres[0] - touch / 2)
        )
        FrostPlayButton(
            playing = isPlaying,
            iconSize = if (compact) 58.dp else 70.dp,
            touch = touch,
            onClick = onPlayPause,
            modifier = Modifier.align(Alignment.CenterStart).offset(x = w * centres[1] - touch / 2)
        )
        FrostGlyphButton(
            icon = Icons.Rounded.SkipNext,
            description = "Next",
            iconSize = if (compact) 46.dp else 54.dp,
            touch = touch,
            onClick = onNext,
            modifier = Modifier.align(Alignment.CenterStart).offset(x = w * centres[2] - touch / 2)
        )
    }
}

@Composable
private fun FrostGlyphButton(
    icon: ImageVector,
    description: String,
    iconSize: Dp,
    touch: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.82f else 1f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "frostGlyph")
    val halo by animateFloatAsState(if (pressed) 1f else 0f, tween(160), label = "frostHalo")
    Box(
        modifier = modifier
            .size(touch)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .drawWithCache {
                onDrawBehind {
                    if (halo > 0.01f) drawCircle(Color.White.copy(alpha = 0.12f * halo), radius = size.minDimension / 2f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = FrostInk,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer { scaleX = scale; scaleY = scale }
        )
    }
}

@Composable
private fun FrostPlayButton(
    playing: Boolean,
    iconSize: Dp,
    touch: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "frostPlay")
    Box(
        modifier = modifier
            .size(touch)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = playing,
            transitionSpec = {
                (scaleIn(spring(dampingRatio = 0.5f, stiffness = 500f), initialScale = 0.4f) + fadeIn(tween(90))) togetherWith
                    (scaleOut(tween(110), targetScale = 0.4f) + fadeOut(tween(90)))
            },
            label = "frostPlayIcon"
        ) { isPlaying ->
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = FrostInk,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
            )
        }
    }
}

@Composable
private fun FrostVolume() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var level by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    SystemVolumeObserver(context) { current, max ->
        if (!dragging && max > 0) level = current.toFloat() / max
    }
    val shown by animateFloatAsState(level, spring(dampingRatio = 1f, stiffness = 400f), label = "frostVolume")

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.AutoMirrored.Filled.VolumeDown,
            contentDescription = null,
            tint = FrostSoft,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        FrostLine(
            value = { if (dragging) level else shown },
            onDrag = { v ->
                dragging = true
                level = v
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * max).roundToInt(), 0)
            },
            onRelease = { dragging = false },
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = "Volume",
            tint = FrostSoft,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun FrostOutputPill(device: OutputDevice?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val icon = when (device?.type) {
        DeviceType.BLUETOOTH -> Icons.Default.Bluetooth
        DeviceType.HEADPHONES -> Icons.Default.Headphones
        DeviceType.SPEAKER -> Icons.Default.Speaker
        DeviceType.CAST -> Icons.Default.Cast
        else -> Icons.Default.PhoneAndroid
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = modifier
            .widthIn(max = 220.dp)
            .height(FrostChip)
            .frostGlass()
            .background(if (pressed) FrostFillLit else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = FrostInk, modifier = Modifier.size(FrostChipIcon))
        Spacer(Modifier.width(6.dp))
        Text(
            text = device?.name ?: "This phone",
            color = FrostInk,
            fontSize = FrostChipText,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FrostPagesPill(onLyrics: () -> Unit, onQueue: () -> Unit) {
    Row(
        modifier = Modifier
            .height(FrostChip)
            .frostGlass(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FrostPillHalf(Icons.Default.Lyrics, "Lyrics", onLyrics)
        Box(
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .padding(vertical = 10.dp)
                .background(Color.White.copy(alpha = 0.22f))
        )
        FrostPillHalf(Icons.AutoMirrored.Filled.QueueMusic, "Queue", onQueue)
    }
}

@Composable
private fun FrostModePill(isVideoMode: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    MediaModeSwitch(
        isVideoMode = isVideoMode,
        ink = FrostInk,
        onToggle = onToggle,
        modifier = modifier,
        showLabels = true,
        height = FrostChip,
        containerColor = FrostFill,
        outlineBrush = FrostIceEdge,
        elevated = false
    )
}

@Composable
private fun FrostPillHalf(icon: ImageVector, label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .background(if (pressed) FrostFillLit else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = FrostInk, modifier = Modifier.size(FrostChipIcon))
        Spacer(Modifier.width(6.dp))
        Text(label, color = FrostInk, fontSize = FrostChipText, fontWeight = FontWeight.Bold)
    }
}
