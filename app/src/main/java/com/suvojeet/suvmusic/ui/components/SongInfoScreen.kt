package com.suvojeet.suvmusic.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Copyright
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koin.compose.viewmodel.koinViewModel
import coil3.compose.AsyncImage
import com.suvojeet.suvmusic.core.model.ArtistCreditInfo
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.ui.viewmodel.SongInfoViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SongInfoScreen(
    song: Song,
    onBack: () -> Unit,
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String, String?) -> Unit = { _, _ -> },
    audioCodec: String? = null,
    audioBitrate: Int? = null,
    dominantColors: DominantColors? = null,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    viewModel: SongInfoViewModel = koinViewModel()
) {
    val artistCredits by viewModel.artistCredits.collectAsState()
    val releaseDate by viewModel.releaseDate.collectAsState()
    val remoteAudioMetadata by viewModel.remoteAudioMetadata.collectAsState()
    val matchedRemoteId by viewModel.matchedRemoteId.collectAsState()
    val detailsFromHq by viewModel.detailsFromHq.collectAsState()
    val youTubeMatch by viewModel.youTubeMatch.collectAsState()
    
    // Get high resolution thumbnail URL
    val highResThumbnail = remember(song.thumbnailUrl, song.id) {
        getHighResThumbnailUrl(song.thumbnailUrl, song.id)
    }
    
    // Extract dominant colors
    val finalDominantColors = dominantColors ?: rememberDominantColors(highResThumbnail, isDarkTheme)
    val albumId = song.collectionId?.takeIf { it.isNotBlank() && !it.startsWith("folder_") }
    
    LaunchedEffect(song.artist, song.id) {
            val matchedId = viewModel.getMatchedRemoteId(song.id)
            val effectiveSource = if (matchedId != null) SongSource.REMOTE else song.source
            
            // First fetch basic artist credits (will be overridden if detailed metadata is found)
            if (artistCredits.isEmpty() || song.artist != (viewModel.artistCredits.value.firstOrNull()?.name ?: "")) {
                viewModel.fetchArtistCredits(song.artist, effectiveSource)
            }
            viewModel.fetchSongDetails(song.id, song.source, song.originalSource, song)
    }

    val hasGlassBackdrop =
        !com.suvojeet.suvmusic.ui.components.glass.LocalGlassArtwork.current?.artworkUrl.isNullOrBlank()
    val ink = if (isDarkTheme) Color.White else Color.Black
    val muted = ink.copy(alpha = 0.55f)
    val line = ink.copy(alpha = 0.12f)
    val card = ink.copy(alpha = if (isDarkTheme) 0.07f else 0.05f)
    val accent = finalDominantColors.accent

    val sourceLabel = if (matchedRemoteId != null) "HQ Audio" else when (song.source) {
        com.suvojeet.suvmusic.core.model.SongSource.YOUTUBE -> "YouTube"
        com.suvojeet.suvmusic.core.model.SongSource.YOUTUBE_MUSIC -> "YouTube Music"
        com.suvojeet.suvmusic.core.model.SongSource.LOCAL -> "Local"
        com.suvojeet.suvmusic.core.model.SongSource.DOWNLOADED -> "Downloaded"
        com.suvojeet.suvmusic.core.model.SongSource.REMOTE -> "Remote"
    }
    // Codecs read as acronyms (OPUS, AAC, MP3); the raw value arrives lower-case.
    val codecLabel = (audioCodec ?: "Opus").uppercase()
    // YouTube video results carry their view count in the album slot ("83M views"),
    // which then showed up as the album twice. Only a real album name is shown.
    val albumName = song.album?.takeIf { it.isNotBlank() && !ViewCountPattern.matches(it.trim()) }
    val bitrateLabel = audioBitrate?.let { "$it kbps" } ?: "Variable"
    val year = (song.releaseDate ?: releaseDate)?.take(4)?.takeIf { it.all(Char::isDigit) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (hasGlassBackdrop) Color.Transparent else MaterialTheme.colorScheme.background)
    ) {
        if (!hasGlassBackdrop) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                finalDominantColors.primary.copy(alpha = if (isDarkTheme) 0.55f else 0.22f),
                                accent.copy(alpha = if (isDarkTheme) 0.14f else 0.08f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 60.dp, bottom = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(236.dp)
                        .background(
                            Brush.radialGradient(listOf(accent.copy(alpha = 0.45f), Color.Transparent)),
                            CircleShape
                        )
                )
                AsyncImage(
                    model = highResThumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(208.dp)
                        .shadow(24.dp, RoundedCornerShape(24.dp), ambientColor = accent, spotColor = accent)
                        .clip(RoundedCornerShape(24.dp))
                )
            }

            Spacer(Modifier.height(22.dp))
            Text(
                text = song.title,
                color = ink,
                fontSize = 28.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.8).sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = song.artist,
                color = accent,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        val id = song.artistId ?: artistCredits.firstOrNull()?.artistId
                        id?.let { onArtistClick(it) }
                    }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
            val albumLine = listOfNotNull(albumName, year).joinToString(" · ")
            if (albumLine.isNotBlank()) {
                Text(
                    text = albumLine,
                    color = muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(18.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FactPill(formatDurationForCredits(song.duration), ink)
                FactPill(sourceLabel, ink)
                FactPill(codecLabel, ink)
                FactPill(bitrateLabel, ink)
                if (remoteAudioMetadata?.explicitContent == true) FactPill("Explicit", ink)
            }

            if (artistCredits.isNotEmpty()) {
                InfoSection("Credits", ink)
                InfoCardBox(card) {
                    artistCredits.forEachIndexed { index, artist ->
                        if (index > 0) Box(Modifier.fillMaxWidth().padding(start = 60.dp).height(1.dp).background(line))
                        ArtistRow(artist = artist, onArtistClick = onArtistClick, ink = ink, muted = muted, accent = accent)
                    }
                }
                if (detailsFromHq) {
                    Text(
                        "Credits and release details from HQ Audio",
                        color = muted,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 8.dp)
                    )
                }
            }

            InfoSection("Release", ink)
            InfoCardBox(card, padded = true) {
                InfoBullet("Released", song.releaseDate ?: releaseDate ?: "Unknown", ink, muted)
                if (albumName != null) {
                    InfoBullet(
                        label = "Album",
                        value = albumName,
                        ink = ink,
                        muted = muted,
                        trailing = albumId != null,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = albumId != null) { albumId?.let { onAlbumClick(it, song.id) } }
                    )
                }
                InfoBullet("Copyright", remoteAudioMetadata?.copyright ?: "© ${song.artist}", ink, muted)
                remoteAudioMetadata?.label?.let { InfoBullet("Label", it, ink, muted) }
            }

            NerdsRule(muted, line)

            InfoCardBox(card, padded = true) {
                CardTitle("Source", ink)
                StatLine("Content ID", matchedRemoteId ?: song.id, ink, muted)
                StatLine("Provider", sourceLabel, ink, muted)
            }
            youTubeMatch?.let { yt ->
                CardLink(card)
                InfoCardBox(card, padded = true) {
                    CardTitle("On YouTube", ink)
                    StatLine("Video ID", yt.videoId, ink, muted)
                    yt.views?.let { StatLine("Views", it.replace(Regex("(?i)\\s*views?$"), ""), ink, muted) }
                }
            }
            CardLink(card)
            InfoCardBox(card, padded = true) {
                CardTitle("Format", ink)
                StatLine("Codec", codecLabel, ink, muted)
                StatLine("Bitrate", bitrateLabel, ink, muted)
                StatLine("Duration", formatDurationForCredits(song.duration), ink, muted)
            }
            val meta = remoteAudioMetadata
            if (meta != null && (meta.playCount != null || meta.language != null)) {
                CardLink(card)
                InfoCardBox(card, padded = true) {
                    CardTitle("Catalogue", ink)
                    meta.playCount?.let { StatLine("Plays", String.format("%,d", it), ink, muted) }
                    meta.language?.let { lang ->
                        StatLine("Language", lang.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }, ink, muted)
                    }
                }
            }
        }

        TopAppBar(
            title = {},
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

private val ViewCountPattern = Regex("""^[\d.,]+\s*[KMB]?\s+views?$""", RegexOption.IGNORE_CASE)

@Composable
private fun FactPill(text: String, ink: Color, filled: Boolean = false) {
    val shape = RoundedCornerShape(50)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(30.dp)
            .clip(shape)
            .then(
                if (filled) Modifier.background(ink.copy(alpha = 0.16f))
                else Modifier.border(1.dp, ink.copy(alpha = 0.24f), shape)
            )
            .padding(horizontal = 14.dp)
    ) {
        Text(text, color = ink.copy(alpha = if (filled) 1f else 0.8f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun InfoSection(text: String, ink: Color) {
    Text(
        text = text,
        color = ink,
        fontSize = 21.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 12.dp)
    )
}

@Composable
private fun InfoCardBox(fill: Color, padded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(fill)
            .then(if (padded) Modifier.padding(horizontal = 22.dp, vertical = 18.dp) else Modifier.padding(vertical = 6.dp)),
        content = content
    )
}

@Composable
private fun CardTitle(text: String, ink: Color) {
    Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun CardLink(fill: Color) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.width(4.dp).height(22.dp).background(fill))
    }
}

@Composable
private fun NerdsRule(muted: Color, line: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 30.dp, bottom = 18.dp)
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(line))
        Text(
            text = "STATS FOR NERDS",
            color = muted,
            fontSize = 10.sp,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            letterSpacing = 5.sp,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
        Box(Modifier.weight(1f).height(1.dp).background(line))
    }
}

@Composable
private fun StatLine(label: String, value: String, ink: Color, muted: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = muted, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.4f).padding(end = 10.dp))
        Text(
            value,
            color = ink,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            modifier = Modifier.weight(0.6f)
        )
    }
}

@Composable
private fun InfoBullet(
    label: String,
    value: String,
    ink: Color,
    muted: Color,
    modifier: Modifier = Modifier,
    trailing: Boolean = false
) {
    Row(verticalAlignment = Alignment.Top, modifier = modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Box(Modifier.padding(top = 5.dp).size(9.dp).clip(CircleShape).background(muted))
        Spacer(Modifier.width(10.dp))
        Text(
            text = androidx.compose.ui.text.buildAnnotatedString {
                pushStyle(androidx.compose.ui.text.SpanStyle(color = muted))
                append(label)
                pop()
                append("  ")
                pushStyle(androidx.compose.ui.text.SpanStyle(color = ink))
                append(value)
                pop()
            },
            fontSize = 14.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        if (trailing) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = muted,
                modifier = Modifier.padding(start = 8.dp).size(16.dp)
            )
        }
    }
}

@Composable
private fun ArtistRow(
    artist: ArtistCreditInfo,
    onArtistClick: (String) -> Unit,
    ink: Color,
    muted: Color,
    accent: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = artist.artistId != null) { artist.artistId?.let { onArtistClick(it) } }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = artist.thumbnailUrl,
            contentDescription = null,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(ink.copy(alpha = 0.08f)),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(artist.name, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(artist.role, color = muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        if (artist.artistId != null) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = accent.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun formatDurationForCredits(duration: Long): String {
    if (duration <= 0) return "Unknown"
    val totalSeconds = duration / 1000
    if (totalSeconds <= 0) return "Unknown"
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "${minutes}m ${seconds}s"
}

private fun getHighResThumbnailUrl(originalUrl: String?, videoId: String): String {
    if (originalUrl.isNullOrBlank()) {
        return "https://img.youtube.com/vi/$videoId/maxresdefault.jpg"
    }
    
    if (originalUrl.contains("lh3.googleusercontent.com") || originalUrl.contains("yt3.ggpht.com")) {
        return originalUrl.replace(Regex("=w\\d+-h\\d+.*"), "=w544-h544")
            .replace(Regex("=s\\d+.*"), "=s544")
    }
    
    if (originalUrl.contains("ytimg.com") || originalUrl.contains("youtube.com")) {
        val ytVideoId = when {
            originalUrl.contains("/vi/") -> {
                originalUrl.substringAfter("/vi/").substringBefore("/")
            }
            else -> videoId
        }
        return "https://img.youtube.com/vi/$ytVideoId/hqdefault.jpg"
    }
    
    return originalUrl
}
