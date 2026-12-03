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
import coil3.compose.AsyncImage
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
    contentDescription: String? = null
) {
    Box(modifier.background(placeholder)) {
        if (!url.isNullOrBlank()) {
            val candidates = remember(url) { artworkCandidates(url) }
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

fun artworkCandidates(url: String): List<String> =
    listOfNotNull(largeArtwork(url), ImageUtils.getHighResThumbnailUrl(url, 544), url).distinct()

private fun largeArtwork(url: String): String = when {
    url.contains("ytimg.com") -> url
        .replace(Regex("(hqdefault|mqdefault|sddefault|maxresdefault)"), "maxresdefault")
        .replace("/default.", "/maxresdefault.")
    url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
        url.replace(Regex("=w\\d+-h\\d+(-[a-zA-Z0-9-]+)?$"), "=w1200-h1200")
            .replace(Regex("=s\\d+(-[a-zA-Z0-9-]+)?$"), "=s1200")
    else -> url.replace(Regex("w\\d+-h\\d+"), "w1200-h1200")
}
