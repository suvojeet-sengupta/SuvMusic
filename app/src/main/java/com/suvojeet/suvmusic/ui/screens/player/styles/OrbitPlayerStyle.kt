package com.suvojeet.suvmusic.ui.screens.player.styles

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.window.core.layout.WindowSizeClass
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.suvojeet.suvmusic.core.model.ArtworkShape
import com.suvojeet.suvmusic.core.model.ArtworkSize
import com.suvojeet.suvmusic.core.model.DownloadState
import com.suvojeet.suvmusic.core.model.PlayerState
import com.suvojeet.suvmusic.core.model.RepeatMode
import com.suvojeet.suvmusic.core.model.SeekbarStyle
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.ui.screens.player.components.AmbientVideoCard
import com.suvojeet.suvmusic.ui.screens.player.components.LikeBurst
import com.suvojeet.suvmusic.ui.screens.player.components.MediaModeSwitch
import com.suvojeet.suvmusic.ui.screens.player.components.SongSwipeState
import com.suvojeet.suvmusic.ui.screens.player.components.neighbourArtwork
import com.suvojeet.suvmusic.ui.screens.player.components.rememberLikeBurstState
import com.suvojeet.suvmusic.ui.screens.player.components.rememberSongSwipeState
import com.suvojeet.suvmusic.ui.screens.player.components.songSwipe
import com.suvojeet.suvmusic.data.repository.SponsorSegment
import com.suvojeet.suvmusic.player.SleepTimerOption
import com.suvojeet.suvmusic.ui.components.DominantColors
import com.suvojeet.suvmusic.ui.screens.player.PlayerScreenActions
import com.suvojeet.suvmusic.ui.screens.player.components.M3ELoadingOverlay
import com.suvojeet.suvmusic.ui.screens.player.components.TimeLabelsWithQuality
import com.suvojeet.suvmusic.ui.theme.SquircleShape
import com.suvojeet.suvmusic.ui.utils.rememberHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val OrbitCenterX = 0.425f
private const val OrbitCenterY = 0.445f
private const val OrbitRadius = 0.625f
private val RimGap = 18.dp
private val RimMargin = 28.dp
private val RimTouch = 40.dp
private val BelowRoom = 372.dp

private data class OrbitGeometry(
    val center: Offset,
    val radius: Float,
    val rimRadius: Float,
    val startAngle: Float,
    val endAngle: Float,
) {
    val sweep: Float get() = startAngle - endAngle

    fun angleOf(progress: Float): Float = startAngle - sweep * progress.coerceIn(0f, 1f)

    fun pointOn(angleDeg: Float): Offset {
        val rad = Math.toRadians(angleDeg.toDouble())
        return Offset(center.x + rimRadius * cos(rad).toFloat(), center.y + rimRadius * sin(rad).toFloat())
    }

    private fun angleAt(position: Offset): Float {
        val angle = Math.toDegrees(atan2((position.y - center.y).toDouble(), (position.x - center.x).toDouble())).toFloat()
        return if (angle < -90f) angle + 360f else angle
    }

    fun progressAt(position: Offset): Float = ((startAngle - angleAt(position)) / sweep).coerceIn(0f, 1f)

    fun isOnRim(position: Offset, slop: Float): Boolean {
        val distance = hypot(position.x - center.x, position.y - center.y)
        if (abs(distance - rimRadius) > slop) return false
        return angleAt(position) in (endAngle - 6f)..(startAngle + 6f)
    }
}

@Composable
fun OrbitPlayerStyle(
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
        return
    }

    val loading = playerState.isLoading || isSwitchingMode
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val ink = dominantColors.onBackground
    val accent = dominantColors.accent

    var dragProgress by remember { mutableStateOf<Float?>(null) }
    val likeBurst = rememberLikeBurstState()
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
    val latestDuration by rememberUpdatedState(durationProvider)
    val latestSeek by rememberUpdatedState(actions.onSeekTo)

    BoxWithConstraints(modifier = Modifier.fillMaxSize().clipToBounds()) {
        val unit = minOf(maxWidth, (maxHeight - BelowRoom) / (OrbitCenterY + OrbitRadius)).coerceAtLeast(maxWidth * 0.62f)
        val isShort = maxHeight < 720.dp
        val geometry = with(density) {
            val u = unit.toPx()
            val w = maxWidth.toPx()
            val center = Offset(OrbitCenterX * u, OrbitCenterY * u)
            val rim = OrbitRadius * u + RimGap.toPx()
            val margin = RimMargin.toPx()
            val start = Math.toDegrees(acos(((margin - center.x) / rim).coerceIn(-1f, 1f).toDouble())).toFloat()
            val end = Math.toDegrees(acos(((w - margin - center.x) / rim).coerceIn(-1f, 1f).toDouble())).toFloat()
            OrbitGeometry(center, OrbitRadius * u, rim, start, end.coerceAtLeast(8f))
        }
        val rimBottom = with(density) { (geometry.center.y + geometry.rimRadius).toDp() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(geometry) {
                    val slop = RimTouch.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (!geometry.isOnRim(down.position, slop)) return@awaitEachGesture
                        down.consume()
                        haptics.tick()
                        dragProgress = geometry.progressAt(down.position)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            dragProgress = geometry.progressAt(change.position)
                        }
                        dragProgress?.let { p ->
                            val duration = latestDuration()
                            if (duration > 0) latestSeek((p * duration).toLong())
                        }
                        dragProgress = null
                    }
                }
        ) {
            val showVideo = playerState.isVideoMode && player != null && !isFullScreen
            AnimatedContent(
                targetState = showVideo,
                transitionSpec = {
                    (fadeIn(tween(420)) + scaleIn(tween(420), initialScale = 0.88f)) togetherWith
                        (fadeOut(tween(260)) + scaleOut(tween(260), targetScale = 0.92f))
                },
                label = "orbitVideo",
                modifier = Modifier
                    .offset(
                        x = with(density) { (geometry.center.x - geometry.radius).toDp() },
                        y = with(density) { (geometry.center.y - geometry.radius).toDp() }
                    )
                    .size(with(density) { (geometry.radius * 2).toDp() })
            ) { video ->
              if (video && player != null) {
                AmbientVideoCard(
                    player = player,
                    onClick = { onSetFullScreen(true) },
                    modifier = Modifier.fillMaxSize(),
                    showFullscreenIcon = true,
                    lightBackdrop = dominantColors.onBackground.luminance() < 0.5f
                ) {
                    M3ELoadingOverlay(isLoading = loading, dominantColors = dominantColors, modifier = Modifier.fillMaxSize())
                }
              } else {
            Box(Modifier.fillMaxSize()) {
            nextArt?.let { OrbitPeekDisc(it, forNext = true, swipe = swipe, base = dominantColors.primary) }
            previousArt?.let { OrbitPeekDisc(it, forNext = false, swipe = swipe, base = dominantColors.primary) }
            OrbitArtwork(
                song = song,
                isPlaying = playerState.isPlaying,
                isRotatingEnabled = isRotatingEnabled,
                loading = loading,
                dominantColors = dominantColors,
                swipe = swipe,
                onDoubleTap = { at, discSize ->
                    val third = discSize.width / 3f
                    if (at.x in third..(third * 2)) {
                        likeBurst.fire(
                            Offset(
                                geometry.center.x - geometry.radius + at.x,
                                geometry.center.y - geometry.radius + at.y
                            )
                        )
                        haptics.thump()
                        if (!playerState.isLiked) actions.onToggleLike()
                    } else {
                        handleDoubleTapSeek(at.x > discSize.width / 2)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            }
              }
            }

            LikeBurst(state = likeBurst, color = accent)

            OrbitRim(
                geometry = geometry,
                progress = { dragProgress ?: progressProvider() },
                dragging = dragProgress != null,
                ink = ink,
                accent = accent,
                modifier = Modifier.fillMaxSize()
            )

            OrbitTopBar(
                albumName = song?.album,
                ink = ink,
                accent = accent,
                showModeSwitch = song?.source == SongSource.YOUTUBE,
                isVideoMode = playerState.isVideoMode,
                onToggleVideo = { haptics.tick(); actions.onToggleVideoMode() },
                onBack = actions.onBack,
                onMore = onShowActions
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(top = rimBottom + if (isShort) 8.dp else 18.dp)
                    .padding(horizontal = 24.dp)
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    OrbitHeadline(
                        song = song,
                        ink = ink,
                        accent = accent,
                        isShort = isShort,
                        onArtistClick = actions.onArtistClick,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(14.dp))
                    OrbitRail(
                        isLiked = playerState.isLiked,
                        ink = ink,
                        accent = accent,
                        onLike = { haptics.tick(); actions.onToggleLike() },
                        onLyrics = onShowLyrics,
                        onQueue = onShowQueue
                    )
                }

                Spacer(Modifier.height(if (isShort) 6.dp else 12.dp))
                TimeLabelsWithQuality(
                    currentPositionProvider = {
                        dragProgress?.let { (it * durationProvider()).toLong() } ?: positionProvider()
                    },
                    durationProvider = durationProvider,
                    dominantColors = dominantColors,
                    horizontalPadding = 0.dp
                )

                Spacer(Modifier.weight(1f))

                OrbitTransport(
                    isPlaying = playerState.isPlaying,
                    shuffleEnabled = playerState.shuffleEnabled,
                    repeatMode = playerState.repeatMode,
                    ink = ink,
                    accent = accent,
                    compact = isShort,
                    onPlayPause = { haptics.thump(); actions.onPlayPause() },
                    onNext = { haptics.tick(); actions.onNext() },
                    onPrevious = { haptics.tick(); actions.onPrevious() },
                    onShuffle = { haptics.tick(); actions.onShuffleToggle() },
                    onRepeat = { haptics.tick(); actions.onRepeatToggle() }
                )

                Spacer(Modifier.height(if (isShort) 10.dp else 18.dp))

                OrbitDock(
                    ink = ink,
                    accent = accent,
                    downloadState = playerState.downloadState,
                    sleepTimerActive = sleepTimerOption != SleepTimerOption.OFF,
                    playbackSpeed = playerState.playbackSpeed,
                    onDevices = onShowDevices,
                    onRelated = onShowRelated,
                    onSleep = onShowSleepTimer,
                    onSpeed = onShowPlaybackSpeed,
                    onDownload = actions.onDownload
                )
                Spacer(Modifier.height(if (isShort) 8.dp else 14.dp))
            }
        }
    }
}

@Composable
private fun OrbitPeekDisc(url: String, forNext: Boolean, swipe: SongSwipeState, base: Color) {
    val context = LocalContext.current
    val request = remember(url) { ImageRequest.Builder(context).data(url).crossfade(true).build() }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val o = swipe.offset
                if (if (forNext) o >= -1f else o <= 1f) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val p = swipe.peekOffset(forNext)
                val approach = 1f - (kotlin.math.abs(p) / (swipe.width + 1f)).coerceIn(0f, 1f)
                val s = 0.88f + 0.12f * approach
                translationX = p * 0.75f
                scaleX = s
                scaleY = s
                rotationZ = p / size.width * 140f
                shape = CircleShape
                clip = true
            }
            .background(base)
    )
}

@Composable
private fun OrbitArtwork(
    song: Song?,
    isPlaying: Boolean,
    isRotatingEnabled: Boolean,
    loading: Boolean,
    dominantColors: DominantColors,
    swipe: SongSwipeState,
    onDoubleTap: (Offset, IntSize) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val spin = remember { Animatable(0f) }
    LaunchedEffect(isPlaying, isRotatingEnabled) {
        if (!isPlaying || !isRotatingEnabled) return@LaunchedEffect
        while (true) {
            spin.animateTo(spin.value + 360f, tween(durationMillis = 36_000, easing = LinearEasing))
        }
    }
    LaunchedEffect(isRotatingEnabled) {
        if (!isRotatingEnabled) spin.animateTo(0f, spring(stiffness = Spring.StiffnessVeryLow))
    }

    val breathe by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "orbitBreathe"
    )
    val latestDoubleTap by rememberUpdatedState(onDoubleTap)

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { latestDoubleTap(it, size) })
            }
            .songSwipe(swipe)
            .graphicsLayer {
                val o = swipe.offset
                val shrink = 1f - (kotlin.math.abs(o) / size.width).coerceIn(0f, 1f) * 0.12f
                scaleX = breathe * shrink
                scaleY = breathe * shrink
                translationX = o * 0.75f
                rotationZ = spin.value + o / size.width * 140f
            }
            .clip(CircleShape)
            .background(dominantColors.primary)
    ) {
        AnimatedContent(
            targetState = song?.thumbnailUrl,
            transitionSpec = {
                if (kotlin.math.abs(swipe.offset) > 1f) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(420)) + scaleIn(tween(420), initialScale = 1.06f)) togetherWith fadeOut(tween(300))
                }
            },
            label = "orbitArt"
        ) { url ->
            AsyncImage(
                model = remember(url) { ImageRequest.Builder(context).data(url).crossfade(true).build() },
                contentDescription = song?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        M3ELoadingOverlay(isLoading = loading, dominantColors = dominantColors, modifier = Modifier.fillMaxSize())
    }

}

@Composable
private fun OrbitRim(
    geometry: OrbitGeometry,
    progress: () -> Float,
    dragging: Boolean,
    ink: Color,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val thickness by animateDpAsState(if (dragging) 9.dp else 5.dp, spring(stiffness = Spring.StiffnessMedium), label = "rimThickness")
    val knob by animateDpAsState(if (dragging) 13.dp else 8.dp, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "rimKnob")

    Canvas(modifier = modifier) {
        val r = geometry.rimRadius
        val topLeft = Offset(geometry.center.x - r, geometry.center.y - r)
        val arcSize = Size(r * 2, r * 2)
        val stroke = thickness.toPx()

        drawArc(
            color = ink.copy(alpha = 0.16f),
            startAngle = geometry.endAngle,
            sweepAngle = geometry.sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )

        val p = progress().coerceIn(0f, 1f)
        val head = geometry.angleOf(p)
        drawArc(
            color = accent,
            startAngle = head,
            sweepAngle = geometry.startAngle - head,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )

        val tick = 10.dp.toPx()
        for (i in 0..4) {
            val a = Math.toRadians(geometry.angleOf(i / 4f).toDouble())
            val inner = r - tick - stroke
            val outer = r - stroke
            drawLine(
                color = ink.copy(alpha = 0.22f),
                start = Offset(geometry.center.x + inner * cos(a).toFloat(), geometry.center.y + inner * sin(a).toFloat()),
                end = Offset(geometry.center.x + outer * cos(a).toFloat(), geometry.center.y + outer * sin(a).toFloat()),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        val point = geometry.pointOn(head)
        drawCircle(color = accent.copy(alpha = 0.28f), radius = knob.toPx() * 1.9f, center = point)
        drawCircle(color = accent, radius = knob.toPx(), center = point)
        drawCircle(color = ink, radius = knob.toPx() * 0.38f, center = point)
    }
}

@Composable
private fun OrbitTopBar(
    albumName: String?,
    ink: Color,
    accent: Color,
    showModeSwitch: Boolean,
    isVideoMode: Boolean,
    onToggleVideo: () -> Unit,
    onBack: () -> Unit,
    onMore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OrbitGlassButton(Icons.Default.KeyboardArrowDown, "Close", ink, onBack, iconSize = 28.dp)
        // The album pill owns all the free width; it used to share it with a weighted
        // Spacer, which cut names down to "12M …". The fill follows the ink so the
        // label stays readable on light and dark covers alike.
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!albumName.isNullOrBlank()) {
                Text(
                    text = albumName.uppercase(),
                    color = ink,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ink.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        if (showModeSwitch) {
            MediaModeSwitch(isVideoMode = isVideoMode, ink = ink, onToggle = onToggleVideo, height = 42.dp)
            Spacer(Modifier.width(8.dp))
        }
        OrbitGlassButton(Icons.Default.MoreVert, "More", ink, onMore)
    }
}

@Composable
private fun OrbitGlassButton(
    icon: ImageVector,
    description: String,
    ink: Color,
    onClick: () -> Unit,
    iconSize: Dp = 22.dp
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(SquircleShape)
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = ink, modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun OrbitHeadline(
    song: Song?,
    ink: Color,
    accent: Color,
    isShort: Boolean,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        AnimatedContent(
            targetState = song?.title.orEmpty(),
            transitionSpec = {
                (fadeIn(tween(360)) + scaleIn(tween(360), initialScale = 0.92f)) togetherWith fadeOut(tween(200))
            },
            label = "orbitTitle"
        ) { title ->
            Text(
                text = title,
                color = ink,
                fontSize = if (isShort) 30.sp else 38.sp,
                lineHeight = if (isShort) 32.sp else 40.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1.2).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = song?.artist.orEmpty(),
                color = ink.copy(alpha = 0.72f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier
                    .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500)
                    .clickable {
                        (song?.artistId ?: song?.artist)?.let(onArtistClick)
                    }
            )
        }
    }
}

@Composable
private fun OrbitRail(
    isLiked: Boolean,
    ink: Color,
    accent: Color,
    onLike: () -> Unit,
    onLyrics: () -> Unit,
    onQueue: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(26.dp))
            .background(ink.copy(alpha = 0.08f))
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val likeScale by animateFloatAsState(
            targetValue = if (isLiked) 1.12f else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium),
            label = "orbitLike"
        )
        OrbitRailButton(
            icon = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            description = "Like",
            tint = if (isLiked) accent else ink,
            onClick = onLike,
            scale = likeScale
        )
        OrbitRailButton(Icons.Default.Lyrics, "Lyrics", ink, onLyrics)
        OrbitRailButton(Icons.AutoMirrored.Filled.QueueMusic, "Queue", ink, onQueue)
    }
}

@Composable
private fun OrbitRailButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
    scale: Float = 1f
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        )
    }
}

@Composable
private fun OrbitTransport(
    isPlaying: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    ink: Color,
    accent: Color,
    compact: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit
) {
    val playSize = if (compact) 72.dp else 84.dp
    val corner by animateDpAsState(
        targetValue = if (isPlaying) playSize * 0.3f else playSize / 2,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "orbitPlayCorner"
    )
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OrbitRailButton(
            Icons.Default.Shuffle, "Shuffle",
            if (shuffleEnabled) accent else ink.copy(alpha = 0.55f), onShuffle
        )
        OrbitSkipButton(Icons.Default.SkipPrevious, "Previous", ink, onPrevious)
        Box(
            modifier = Modifier
                .size(playSize)
                .clip(RoundedCornerShape(corner))
                .background(accent)
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = isPlaying,
                transitionSpec = {
                    (scaleIn(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(160))) togetherWith
                        (scaleOut(tween(120)) + fadeOut(tween(120)))
                },
                label = "orbitPlayIcon"
            ) { playing ->
                Icon(
                    imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playing) "Pause" else "Play",
                    tint = onAccent,
                    modifier = Modifier.size(playSize * 0.48f)
                )
            }
        }
        OrbitSkipButton(Icons.Default.SkipNext, "Next", ink, onNext)
        OrbitRailButton(
            if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, "Repeat",
            if (repeatMode != RepeatMode.OFF) accent else ink.copy(alpha = 0.55f), onRepeat
        )
    }
}

@Composable
private fun OrbitSkipButton(icon: ImageVector, description: String, ink: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(SquircleShape)
            .background(ink.copy(alpha = 0.08f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = ink, modifier = Modifier.size(32.dp))
    }
}

@Composable
private fun OrbitDock(
    ink: Color,
    accent: Color,
    downloadState: DownloadState,
    sleepTimerActive: Boolean,
    playbackSpeed: Float,
    onDevices: () -> Unit,
    onRelated: () -> Unit,
    onSleep: () -> Unit,
    onSpeed: () -> Unit,
    onDownload: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(ink.copy(alpha = 0.07f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OrbitRailButton(Icons.Default.Devices, "Devices", ink.copy(alpha = 0.8f), onDevices)
        OrbitRailButton(Icons.Default.Explore, "Related", ink.copy(alpha = 0.8f), onRelated)
        OrbitRailButton(Icons.Default.Bedtime, "Sleep timer", if (sleepTimerActive) accent else ink.copy(alpha = 0.8f), onSleep)
        OrbitRailButton(Icons.Default.Speed, "Speed", if (playbackSpeed != 1f) accent else ink.copy(alpha = 0.8f), onSpeed)
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClick = onDownload),
            contentAlignment = Alignment.Center
        ) {
            when (downloadState) {
                DownloadState.DOWNLOADING -> CircularProgressIndicator(
                    color = accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
                DownloadState.DOWNLOADED -> Icon(Icons.Default.CheckCircle, "Downloaded", tint = accent, modifier = Modifier.size(22.dp))
                DownloadState.FAILED -> Icon(Icons.Default.Error, "Download failed", tint = Color(0xFFFF6B6B), modifier = Modifier.size(22.dp))
                DownloadState.NOT_DOWNLOADED -> Icon(Icons.Default.Download, "Download", tint = ink.copy(alpha = 0.8f), modifier = Modifier.size(22.dp))
            }
        }
    }
}
