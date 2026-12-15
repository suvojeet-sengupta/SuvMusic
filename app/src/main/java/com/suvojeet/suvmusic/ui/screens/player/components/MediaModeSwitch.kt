package com.suvojeet.suvmusic.ui.screens.player.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val SegmentWidth = 44.dp
private val LabelledSegmentWidth = 76.dp

/**
 * The Song / Video switch every player style shares.
 *
 * It brings its own backing instead of tinting itself from the artwork, so it stays
 * readable on a white album cover as well as a black one. [ink] is the colour the player
 * draws its text in: light ink means a dark backdrop, so the switch goes dark with a
 * white thumb; dark ink means a light backdrop, so it goes light with a dark thumb.
 */
@Composable
fun MediaModeSwitch(
    isVideoMode: Boolean,
    ink: Color,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    showLabels: Boolean = false,
    height: Dp = 40.dp,
    // Styles with their own chrome (Frost) pass these so the switch matches their chips.
    containerColor: Color? = null,
    outlineBrush: Brush? = null,
    elevated: Boolean = true
) {
    val onDark = ink.luminance() > 0.5f
    val container = containerColor ?: if (onDark) Color.Black.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.82f)
    val outline = outlineBrush ?: SolidColor(if (onDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.10f))
    val thumb = if (onDark) Color.White else Color(0xFF151515)
    val activeContent = if (onDark) Color.Black else Color.White
    val idleContent = if (onDark) Color.White.copy(alpha = 0.78f) else Color.Black.copy(alpha = 0.62f)

    val segment = if (showLabels) LabelledSegmentWidth else SegmentWidth
    val inset = 3.dp
    val thumbX by animateDpAsState(
        targetValue = if (isVideoMode) segment else 0.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "modeThumb"
    )

    Box(
        modifier = modifier
            .then(
                if (elevated) Modifier.shadow(elevation = 6.dp, shape = CircleShape, clip = false, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
                else Modifier
            )
            .height(height)
            .clip(CircleShape)
            .background(container)
            .border(1.dp, outline, CircleShape)
            .padding(inset)
    ) {
        Box(
            Modifier
                .offset(x = thumbX)
                .size(width = segment, height = height - inset * 2)
                .clip(CircleShape)
                .background(thumb)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            ModeSegment(Icons.Default.Headphones, "Song", !isVideoMode, activeContent, idleContent, segment, height - inset * 2, showLabels) {
                if (isVideoMode) onToggle()
            }
            ModeSegment(Icons.Default.OndemandVideo, "Video", isVideoMode, activeContent, idleContent, segment, height - inset * 2, showLabels) {
                if (!isVideoMode) onToggle()
            }
        }
    }
}

@Composable
private fun ModeSegment(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeContent: Color,
    idleContent: Color,
    width: Dp,
    height: Dp,
    showLabel: Boolean,
    onClick: () -> Unit
) {
    val tint by animateColorAsState(if (active) activeContent else idleContent, label = "modeTint")
    Row(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        if (showLabel) {
            Spacer(Modifier.width(5.dp))
            Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
