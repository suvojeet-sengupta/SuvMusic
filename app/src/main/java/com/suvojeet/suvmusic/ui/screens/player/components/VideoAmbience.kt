package com.suvojeet.suvmusic.ui.screens.player.components

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * YouTube-style ambient mode. The inline video surface samples its current frame a couple
 * of times a second into a tiny bitmap; stretched and blurred, that bitmap becomes a glow
 * that follows the video's colours behind the video and across the player background.
 */
object VideoAmbience {
    var frame: ImageBitmap? by mutableStateOf(null)
        private set

    private const val SAMPLE_WIDTH = 16
    private const val SAMPLE_HEIGHT = 9

    /** Copies the current video frame from [surfaceView]; returns false if no frame was available. */
    suspend fun sample(surfaceView: SurfaceView): Boolean {
        if (!surfaceView.holder.surface.isValid || surfaceView.width == 0 || surfaceView.height == 0) return false
        val bitmap = Bitmap.createBitmap(SAMPLE_WIDTH, SAMPLE_HEIGHT, Bitmap.Config.ARGB_8888)
        val copied = suspendCancellableCoroutine { cont ->
            try {
                PixelCopy.request(
                    surfaceView,
                    bitmap,
                    { result -> if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS) },
                    Handler(Looper.getMainLooper())
                )
            } catch (_: IllegalArgumentException) {
                if (cont.isActive) cont.resume(false)
            }
        }
        if (copied) frame = bitmap.asImageBitmap()
        return copied
    }
}

/**
 * The ambient glow: the latest sampled frame stretched over [modifier]'s bounds, blurred,
 * and faded out towards the edges so it melts into whatever is behind it.
 */
@Composable
fun AmbientGlow(
    modifier: Modifier = Modifier,
    alpha: Float = 1f
) {
    val frame = VideoAmbience.frame ?: return
    val blur = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            android.graphics.RenderEffect
                .createBlurEffect(48f, 48f, android.graphics.Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
        } else null
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                this.alpha = alpha
            }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Black, Color.Black.copy(alpha = 0.55f), Color.Transparent),
                        center = center,
                        radius = size.maxDimension / 2f
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    ) {
        Crossfade(targetState = frame, animationSpec = tween(700), label = "ambientFrame") { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                filterQuality = FilterQuality.Low,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { renderEffect = blur }
            )
        }
    }
}

/**
 * Inline video for the player screen: the video at its real aspect ratio with rounded
 * corners and an ambient glow behind it, instead of a black square panel.
 */
@Composable
fun AmbientVideoCard(
    player: Player,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showFullscreenIcon: Boolean = true,
    overlay: @Composable BoxScope.() -> Unit = {}
) {
    var aspect by remember(player) { mutableFloatStateOf(aspectOf(player.videoSize)) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                aspectOf(videoSize).let { if (it > 0f) aspect = it }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val shape = RoundedCornerShape(16.dp)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        AmbientGlow(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.15f
                    scaleY = 1.15f
                },
            alpha = 0.9f
        )
        Box(
            modifier = Modifier
                .aspectRatio(aspect)
                .shadow(elevation = 12.dp, shape = shape, clip = false)
                .clip(shape)
                .clickable(onClick = onClick)
        ) {
            VideoSurface(
                player = player,
                modifier = Modifier.fillMaxSize(),
                letterboxColor = Color.Transparent,
                sampleAmbience = true
            )
            if (showFullscreenIcon) {
                Icon(
                    imageVector = Icons.Filled.Fullscreen,
                    contentDescription = "Full Screen",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(28.dp)
                        .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        .padding(4.dp)
                )
            }
            overlay()
        }
    }
}

private fun aspectOf(size: VideoSize): Float =
    if (size.width > 0 && size.height > 0) size.width * size.pixelWidthHeightRatio / size.height else 16f / 9f
