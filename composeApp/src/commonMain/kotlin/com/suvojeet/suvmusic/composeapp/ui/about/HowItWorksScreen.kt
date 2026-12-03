package com.suvojeet.suvmusic.composeapp.ui.about

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Step(val title: String, val body: String)

private val steps = listOf(
    Step(
        "You search",
        "SuvMusic asks YouTube Music for songs, albums, artists and playlists. It is the same catalogue the official app shows."
    ),
    Step(
        "The app finds the audio",
        "When you press play, SuvMusic asks YouTube for that song's audio stream. With HQ audio on, it also looks for the exact same song on a higher-quality source and plays that when it finds a match."
    ),
    Step(
        "Your phone plays it",
        "Playback, the equalizer, crossfade and AutoMix all run on your phone. Recently played songs stay in a cache, so replays start straight away."
    ),
    Step(
        "Lyrics arrive",
        "Lyrics come from several lyrics services. Synced lyrics follow the song line by line, and you get plain text when that is all there is."
    ),
    Step(
        "It learns what you like",
        "Plays, skips and likes are saved on your phone. Quick picks, Replay Mix, your listening stats and Recap are all built from them."
    )
)

private val withoutAccount = listOf(
    "Search and play anything",
    "Downloads",
    "Likes and playlists on this phone",
    "Picks based on what you play"
)

private val withAccount = listOf(
    "Your YouTube Music library",
    "Likes and playlists synced both ways",
    "History sent to YouTube (you can turn it off)",
    "YouTube Music's own mixes"
)

private val staysOnPhone = listOf(
    "Your play history, stats and Recap",
    "Downloads and the song cache",
    "Saved lyrics",
    "Settings and local playlists"
)

private val leavesPhone = listOf(
    "Searches and stream requests to YouTube Music",
    "Song lookups on the HQ audio source, when it is on",
    "Lyrics lookups",
    "Listen Together rooms, while you are in one",
    "Last.fm and Discord, only if you connect them"
)

@Composable
fun HowItWorksScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val rule = MaterialTheme.colorScheme.outlineVariant

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 48.dp
        )
    ) {
        item(key = "masthead") {
            Column(Modifier.padding(horizontal = 24.dp)) {
                Text("HOW IT WORKS", fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 2.sp, color = muted)
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = ink, thickness = 1.dp)
                Spacer(Modifier.height(20.dp))
                Text(
                    "What happens when you press play.",
                    fontFamily = FontFamily.Serif,
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    color = ink
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "SuvMusic is a player for YouTube Music. It doesn't host any music itself; it finds songs on YouTube Music and plays them on your phone.",
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                    color = muted
                )
            }
        }

        item(key = "steps_title") { SectionTitle("Five steps") }
        steps.forEachIndexed { i, step ->
            item(key = "step$i") { StepRow(i + 1, step, isLast = i == steps.lastIndex) }
        }

        item(key = "account") {
            SectionTitle("With or without an account")
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 24.dp)) {
                ListColumn("Without", withoutAccount, Modifier.weight(1f))
                VerticalDivider(color = rule)
                ListColumn("Signed in", withAccount, Modifier.weight(1f).padding(start = 16.dp))
            }
        }

        item(key = "privacy") {
            SectionTitle("Your data")
            Column(Modifier.padding(horizontal = 24.dp)) {
                ListColumn("Stays on your phone", staysOnPhone, Modifier.fillMaxWidth())
                HorizontalDivider(color = rule, modifier = Modifier.padding(vertical = 16.dp))
                ListColumn("Leaves your phone", leavesPhone, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                Text(
                    "SuvMusic has no account of its own. Your listening history is only shared if you turn on YouTube history sync or connect Last.fm.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ink
                )
            }
        }

        item(key = "footnote") {
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 32.dp)) {
                HorizontalDivider(color = ink, thickness = 1.dp)
                Spacer(Modifier.height(12.dp))
                Text(
                    "SuvMusic is an independent app and is not affiliated with YouTube or Google.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Column(Modifier.padding(horizontal = 24.dp).padding(top = 36.dp, bottom = 16.dp)) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 1.6.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun StepRow(number: Int, step: Step, isLast: Boolean) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 24.dp)) {
        Box(Modifier.width(36.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2
                if (!isLast) {
                    drawLine(line, Offset(x, 30.dp.toPx()), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
                }
            }
            Text(
                number.toString().padStart(2, '0'),
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = accent,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, bottom = 26.dp)) {
            Text(step.title, fontFamily = FontFamily.Serif, fontSize = 21.sp, lineHeight = 26.sp, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(6.dp))
            Text(
                step.body,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ListColumn(title: String, items: List<String>, modifier: Modifier) {
    Column(modifier) {
        Text(title, fontFamily = FontFamily.Serif, fontSize = 19.sp, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(8.dp))
        items.forEach {
            Row(Modifier.padding(vertical = 4.dp)) {
                Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(18.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
