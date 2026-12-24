package com.suvojeet.suvmusic.ui.components.player

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.suvojeet.suvmusic.core.model.ArtistCreditInfo
import com.suvojeet.suvmusic.ui.components.DominantColors
import com.suvojeet.suvmusic.ui.components.SharpArtwork

/**
 * Picker shown when a song credits more than one artist. Same bottom-sheet language as
 * the song menu: handle, header, hairline, then rows with a round photo, the artist's
 * roles on this song and a chevron.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultipleArtistsDialog(
    artists: List<ArtistCreditInfo>,
    onArtistClick: (String) -> Unit,
    onDismiss: () -> Unit,
    dominantColors: DominantColors
) {
    // One row per artist: "Music" and "Lyricist" for one person become "Music · Lyricist".
    val rows = remember(artists) { mergeByArtist(artists) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(
                    "Artists",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    if (rows.isEmpty()) "Finding who's on this song…"
                    else "${rows.size} on this song",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                if (rows.isEmpty()) {
                    items(3) { ArtistRowSkeleton() }
                } else {
                    items(rows, key = { it.key }) { row ->
                        ArtistRow(
                            row = row,
                            accent = dominantColors.accent,
                            onClick = {
                                row.artistId?.let {
                                    onArtistClick(it)
                                    onDismiss()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

private data class ArtistRowData(
    val key: String,
    val name: String,
    val roles: String,
    val thumbnailUrl: String?,
    val artistId: String?
)

private fun mergeByArtist(artists: List<ArtistCreditInfo>): List<ArtistRowData> =
    artists
        .filter { it.name.isNotBlank() }
        .groupBy { it.artistId?.takeIf { id -> id.isNotBlank() } ?: it.name.trim().lowercase() }
        .map { (key, credits) ->
            val first = credits.first()
            ArtistRowData(
                key = key,
                name = first.name.trim(),
                roles = credits.map { it.role.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" · ")
                    .ifEmpty { "Artist" },
                thumbnailUrl = credits.firstNotNullOfOrNull { it.thumbnailUrl?.takeIf { url -> url.isNotBlank() } },
                artistId = credits.firstNotNullOfOrNull { it.artistId?.takeIf { id -> id.isNotBlank() } }
            )
        }

@Composable
private fun ArtistRow(row: ArtistRowData, accent: Color, onClick: () -> Unit) {
    val enabled = row.artistId != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 10.dp)
            .alpha(if (enabled) 1f else 0.55f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            if (row.thumbnailUrl != null) {
                SharpArtwork(
                    row.thumbnailUrl,
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape),
                    large = false
                )
            } else {
                Text(
                    initials(row.name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                row.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (enabled) row.roles else "${row.roles} · no artist page",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (enabled) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ArtistRowSkeleton() {
    val pulse by rememberInfiniteTransition(label = "artistSkeleton").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "pulse"
    )
    val fill = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp)
            .alpha(pulse),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(fill))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(140.dp).height(14.dp).clip(RoundedCornerShape(4.dp)).background(fill))
            Box(Modifier.width(80.dp).height(12.dp).clip(RoundedCornerShape(4.dp)).background(fill))
        }
    }
}

private fun initials(name: String): String =
    name.split(" ").filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "?" }
