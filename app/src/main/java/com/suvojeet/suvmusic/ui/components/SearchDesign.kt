package com.suvojeet.suvmusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.suvojeet.suvmusic.core.model.BrowseCategory
import com.suvojeet.suvmusic.core.model.RecentSearchItem
import com.suvojeet.suvmusic.ui.theme.SquircleShape
import com.suvojeet.suvmusic.util.dpadFocusable

val SearchPagePadding = 20.dp

@Composable
fun SearchSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    ruleAbove: Boolean = true
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = SearchPagePadding)) {
        if (ruleAbove) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            )
            Spacer(Modifier.height(18.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, letterSpacing = (-0.4).sp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (actionLabel != null) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onAction)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
fun BrowseMoodTile(
    category: BrowseCategory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val tint = remember(category.color, category.title) { moodTint(category) }
    val brush = remember(tint, surface) {
        Brush.linearGradient(
            listOf(tint.copy(alpha = 0.62f).compositeOver(surface), tint.copy(alpha = 0.18f).compositeOver(surface))
        )
    }

    Box(
        modifier = modifier
            .height(84.dp)
            .clip(TileShape)
            .background(brush)
            .dpadFocusable(onClick = onClick, shape = TileShape)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(width = 86.dp, height = 84.dp)
        ) {
            TiltedSlab(color = tint, rotation = -22f, offsetX = 6.dp, offsetY = 4.dp, size = 44.dp)
            // Most mood/genre categories come without artwork; an empty surface-coloured
            // slab read as a black placeholder. Use a tinted slab with a music glyph then.
            val hasArt = !category.thumbnailUrl.isNullOrBlank()
            TiltedSlab(
                color = if (hasArt) surface else lerp(tint, Color.Black, 0.25f),
                rotation = -6f,
                offsetX = 32.dp,
                offsetY = 14.dp,
                size = 50.dp,
                imageUrl = category.thumbnailUrl,
                glyph = if (hasArt) null else Icons.Rounded.MusicNote
            )
        }
        Text(
            text = category.title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 17.sp),
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 14.dp, end = 76.dp)
        )
    }
}

@Composable
private fun BoxScope.TiltedSlab(
    color: Color,
    rotation: Float,
    offsetX: Dp,
    offsetY: Dp,
    size: Dp,
    imageUrl: String? = null,
    glyph: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Box(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .size(size)
            // One layer does rotation, shadow and clipping. Chaining graphicsLayer +
            // shadow() + clip() created three render layers per slab (two slabs per tile),
            // which was a big part of the browse grid's scroll cost.
            .graphicsLayer {
                rotationZ = rotation
                translationX = offsetX.toPx()
                translationY = offsetY.toPx()
                shadowElevation = 8.dp.toPx()
                shape = SlabShape
                clip = true
            }
            .background(color)
    ) {
        if (glyph != null) {
            Icon(
                imageVector = glyph,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.Center).size(size * 0.5f)
            )
        }
        if (!imageUrl.isNullOrBlank()) {
            // Decode at the slab's size instead of the full thumbnail resolution.
            val context = LocalContext.current
            val sizePx = with(LocalDensity.current) { size.roundToPx() }
            val request = remember(imageUrl, sizePx) {
                ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(sizePx)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private val SlabShape = RoundedCornerShape(9.dp)
private val TileShape = RoundedCornerShape(18.dp)

private fun moodTint(category: BrowseCategory): Color {
    val raw = category.color?.let { Color(it.toInt()) }
    if (raw == null || (raw.red + raw.green + raw.blue) < 0.02f) {
        val hue = (((category.title.hashCode() % 360) + 360) % 360).toFloat()
        return Color.hsv(hue, 0.55f, 0.72f)
    }
    fun lift(c: Float) = (c + (0.67f - c) * 0.35f).coerceIn(0.16f, 0.86f)
    return Color(lift(raw.red), lift(raw.green), lift(raw.blue))
}

@Composable
fun <T> SearchFilterPills(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = SearchPagePadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(options, key = { _, option -> option.second }) { _, (value, label) ->
            val isSelected = value == selected
            val container by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh,
                spring(stiffness = Spring.StiffnessMediumLow),
                label = "pillContainer"
            )
            val content by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                spring(stiffness = Spring.StiffnessMediumLow),
                label = "pillContent"
            )
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(container)
                    .dpadFocusable(onClick = { onSelect(value) }, shape = CircleShape)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = content,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun RecentSearchRow(
    item: RecentSearchItem,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val kind = when (item) {
        is RecentSearchItem.SongItem -> if (item.song.isVideo) "Video" else "Song"
        is RecentSearchItem.AlbumItem -> "Album"
        is RecentSearchItem.PlaylistItem -> "Playlist"
        is RecentSearchItem.QueryItem -> null
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .dpadFocusable(onClick = onClick, shape = SquircleShape)
            .padding(start = SearchPagePadding, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(SquircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (item is RecentSearchItem.QueryItem || item.thumbnailUrl.isNullOrBlank()) {
                Icon(
                    Icons.Default.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = listOfNotNull(kind, item.subtitle.takeIf { it.isNotBlank() && kind != null }).joinToString(" • ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .dpadFocusable(onClick = onRemove, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = "Remove",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
