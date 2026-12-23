package com.suvojeet.suvmusic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.suvojeet.suvmusic.util.ImageUtils

/**
 * Artwork loaded at the largest size the CDN offers, falling back step by step when a large
 * version does not exist (YouTube has no maxresdefault for some videos).
 */
@Composable
fun SharpArtwork(
    url: String?,
    modifier: Modifier = Modifier,
    placeholder: Color = Color.Gray.copy(alpha = 0.18f),
    contentDescription: String? = null,
    /** False for list rows: loads a ~300px version instead of the full-size art. */
    large: Boolean = true
) {
    Box(modifier.background(placeholder)) {
        if (!url.isNullOrBlank()) {
            val candidates = remember(url, large) { if (large) artworkCandidates(url) else thumbnailCandidates(url) }
            var attempt by remember(url) { mutableIntStateOf(0) }
            AsyncImage(
                model = candidates[attempt.coerceAtMost(candidates.lastIndex)],
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                onError = { if (attempt < candidates.lastIndex) attempt++ },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * A bare full-size artwork image (no placeholder box), for players that draw the cover
 * much larger than a list thumbnail — full-bleed or as an oversized disc. Loading the
 * song's stored thumbnail there (often 120–226px) left the art visibly pixelated. Tries
 * the largest CDN size first and steps down when a size doesn't exist.
 */
@Composable
fun SharpAsyncImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    crossfadeMillis: Int = 0
) {
    if (url.isNullOrBlank()) {
        Box(modifier)
        return
    }
    val context = LocalContext.current
    val candidates = remember(url) { artworkCandidates(url) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    val request = remember(url, attempt) {
        ImageRequest.Builder(context)
            .data(candidates[attempt.coerceAtMost(candidates.lastIndex)])
            .apply { if (crossfadeMillis > 0) crossfade(crossfadeMillis) }
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        filterQuality = FilterQuality.High,
        onError = { if (attempt < candidates.lastIndex) attempt++ },
        modifier = modifier
    )
}

fun artworkCandidates(url: String): List<String> =
    listOfNotNull(largeArtwork(url), ImageUtils.getHighResThumbnailUrl(url, 544), url).distinct()

fun thumbnailCandidates(url: String): List<String> =
    listOfNotNull(smallArtwork(url), ImageUtils.getHighResThumbnailUrl(url, 300), url).distinct()

/** ytimg mqdefault is 16:9 without letterbox bars, so it crops to a clean square. */
private fun smallArtwork(url: String): String = when {
    url.contains("ytimg.com") -> url
        .replace(Regex("(hqdefault|sddefault|maxresdefault)"), "mqdefault")
        .replace("/default.", "/mqdefault.")
    url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
        url.replace(Regex("=w\\d+-h\\d+(-[a-zA-Z0-9-]+)?$"), "=w300-h300")
            .replace(Regex("=s\\d+(-[a-zA-Z0-9-]+)?$"), "=s300")
    else -> url.replace(Regex("w\\d+-h\\d+"), "w300-h300")
}

private fun largeArtwork(url: String): String = when {
    url.contains("ytimg.com") -> url
        .replace(Regex("(hqdefault|mqdefault|sddefault|maxresdefault)"), "maxresdefault")
        .replace("/default.", "/maxresdefault.")
    url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
        url.replace(Regex("=w\\d+-h\\d+(-[a-zA-Z0-9-]+)?$"), "=w1200-h1200")
            .replace(Regex("=s\\d+(-[a-zA-Z0-9-]+)?$"), "=s1200")
    else -> url.replace(Regex("w\\d+-h\\d+"), "w1200-h1200")
}
