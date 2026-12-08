package com.suvojeet.suvmusic.ui.screens.player.components

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.suvojeet.suvmusic.core.model.PlayerStyle

/**
 * How the player steps back while one of its sheets (more, sleep timer, speed, output,
 * equalizer) is open. Each style recedes in its own way so the sheet reads as a layer
 * above that particular player rather than a generic panel. [progress] is read at draw
 * time only, so animating it never recomposes the player.
 */
fun Modifier.playerRecede(style: PlayerStyle, progress: () -> Float): Modifier = graphicsLayer {
    val p = progress().coerceIn(0f, 1f)
    if (p == 0f) return@graphicsLayer
    val corner = 32.dp.toPx() * p
    when (style) {
        PlayerStyle.YT_MUSIC, PlayerStyle.LIQUID_GLASS -> {
            val s = 1f - 0.06f * p
            scaleX = s
            scaleY = s
            translationY = -size.height * 0.015f * p
            transformOrigin = TransformOrigin(0.5f, 0f)
            shape = RoundedCornerShape(corner)
            clip = true
        }
        PlayerStyle.CLASSIC -> {
            val s = 1f - 0.09f * p
            scaleX = s
            scaleY = s
            alpha = 1f - 0.3f * p
            shape = RoundedCornerShape(corner)
            clip = true
        }
        PlayerStyle.ORBIT -> {
            val s = 1f - 0.1f * p
            scaleX = s
            scaleY = s
            rotationZ = -5f * p
            transformOrigin = TransformOrigin(0.5f, 0.32f)
            alpha = 1f - 0.15f * p
        }
        PlayerStyle.FROST -> {
            val s = 1f - 0.025f * p
            scaleX = s
            scaleY = s
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val r = 26.dp.toPx() * p
                if (r > 0.5f) renderEffect = BlurEffect(r, r, TileMode.Decal)
            } else {
                alpha = 1f - 0.35f * p
            }
        }
    }
}
