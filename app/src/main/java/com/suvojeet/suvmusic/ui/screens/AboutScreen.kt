package com.suvojeet.suvmusic.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.suvojeet.suvmusic.BuildConfig
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.ui.components.AppLogo
import com.suvojeet.suvmusic.ui.screens.support.SupportSheet
import com.suvojeet.suvmusic.ui.screens.support.SupportSheetOrigin
import com.suvojeet.suvmusic.ui.viewmodel.AboutViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private data class Milestone(
    val date: String,
    val title: String,
    val body: String,
    val version: String? = null
)

private val milestones = listOf(
    Milestone("4 Jan 2026", "First commit", "SuvMusic begins: a YouTube Music player with synced lyrics, a mini player and its own home screen."),
    Milestone("18 Jan", "HQ audio", "A second audio source for songs that sound better than the YouTube stream."),
    Milestone("24 Jan", "Android Auto", "Downloads and local music in the car."),
    Milestone("25 Jan", "Word-by-word lyrics", "Lyrics that light up word by word, music haptics, the floating player, home screen widgets and pitch and speed control.", "1.0.4"),
    Milestone("28 Jan", "Last.fm", "Scrobbling, so every play counts somewhere else too."),
    Milestone("31 Jan", "Listen Together", "Two phones, one song, in sync."),
    Milestone("1 Feb", "Discord", "Your status shows what you are playing."),
    Milestone("8 Mar", "Version 2.0", "A recommendation engine of our own, Spotify playlist import, radio mode and a rebuilt video player.", "2.0"),
    Milestone("14 Mar", "Expressive", "Every screen redrawn in Material 3 Expressive. Android TV gets proper remote navigation.", "2.1"),
    Milestone("31 Mar", "Artists and autoplay", "Artist pages worth scrolling, a new player, related songs and autoplay.", "2.2"),
    Milestone("17 Apr", "Video", "A real video mode, and the first version of this page.", "2.3"),
    Milestone("26 Apr", "Beyond Android", "Work starts on desktop and iOS builds that share the same code."),
    Milestone("3 May", "Your icon", "Pick the app icon you like.", "2.4"),
    Milestone("8 Jul", "Listen Together, again", "Rebuilt from scratch: rooms, song suggestions, live stats and tighter sync.", "2.6"),
    Milestone("4 Nov", "The small things", "Pauses for calls and unplugged earphones, voice search, cookie sign-in and playlist sync you control.", "2.6.9"),
    Milestone("3 Dec", "Recap", "Your year in music, rebuilt listening stats, AutoMix and the glass navigation bar.", "2.7")
)

/** Commits per month in 2026, January first, counted from the repository at 2.7. */
private val commitsPerMonth = listOf(1029, 740, 836, 328, 151, 77, 48, 31, 4, 21, 22, 8)
private val monthInitials = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")

private const val GITHUB = "https://github.com/suvojeet-sengupta/SuvMusic"
private const val WEBSITE = "https://suvojeet-sengupta.github.io/SuvMusic-Website/"
private const val PRIVACY = "https://suvojeet-sengupta.github.io/SuvMusic-Website/suvmusic-privacy.html"

@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onHowItWorksClick: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") viewModel: AboutViewModel = koinViewModel()
) {
    val uri = LocalUriHandler.current
    val ink = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val rule = MaterialTheme.colorScheme.outlineVariant
    var showSupport by rememberSaveable { mutableStateOf(false) }
    val supporterSince by koinInject<SessionManager>().supporterSinceFlow.collectAsState(initial = null)

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = com.suvojeet.suvmusic.ui.components.settingsBottomPadding())
        ) {
            item(key = "bar") {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            }

            item(key = "masthead") {
                Column(Modifier.padding(horizontal = 24.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Mono("SUVMUSIC", ink, Modifier.weight(1f))
                        Mono("EST. JANUARY 2026", muted)
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = ink, thickness = 1.dp)
                    Spacer(Modifier.height(24.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppLogo(
                            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)),
                            contentDescription = "SuvMusic"
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("SuvMusic", fontFamily = FontFamily.Serif, fontSize = 40.sp, lineHeight = 42.sp, color = ink)
                            Mono("VERSION ${BuildConfig.VERSION_NAME}", muted)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "A music player for YouTube Music, made by one person and a handful of friends who send fixes.",
                        fontFamily = FontFamily.Serif,
                        fontSize = 21.sp,
                        lineHeight = 29.sp,
                        color = ink
                    )
                }
            }

            item(key = "numbers") {
                Section("By the numbers") {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Figure("3,295", "commits", Modifier.weight(1f))
                        VerticalDivider(color = rule)
                        Figure("37", "releases", Modifier.weight(1f).padding(start = 16.dp))
                    }
                    HorizontalDivider(color = rule, modifier = Modifier.padding(vertical = 14.dp))
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Figure("11", "months old", Modifier.weight(1f))
                        VerticalDivider(color = rule)
                        Figure("1", "main developer", Modifier.weight(1f).padding(start = 16.dp))
                    }
                    Text(
                        "Counted at version 2.7.",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }

            item(key = "story") {
                Section("How it started") {
                    Text(
                        "I started SuvMusic in January 2026 and built it entirely on my own, " +
                            "with AI as my pair programmer. Every screen, every feature and every fix " +
                            "here came out of that one-person workshop.",
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                        color = ink
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Since then I have poured an enormous amount of my own time into it — " +
                            "late nights, countless rewrites and a lot of listening — to make it the " +
                            "best music player I possibly can. It is still growing, and every " +
                            "suggestion you send shapes where it goes next.",
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                        color = muted
                    )
                    Text(
                        "— Suvojeet",
                        fontFamily = FontFamily.Serif,
                        fontSize = 18.sp,
                        color = ink,
                        modifier = Modifier.padding(top = 14.dp)
                    )
                }
            }

            item(key = "pace") {
                Section("The pace", trailing = "commits each month, 2026") {
                    CommitChart()
                    Text(
                        "January alone had over a thousand commits. Most of the app was built in the first three months; since then releases come less often and carry bigger changes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                        modifier = Modifier.padding(top = 14.dp)
                    )
                }
            }

            item(key = "timeline_title") {
                Section("The road so far") {}
            }
            milestones.forEachIndexed { i, m ->
                item(key = "m$i") {
                    TimelineRow(m, isFirst = i == 0, isLast = i == milestones.lastIndex)
                }
            }

            item(key = "people") {
                Section("People") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = "https://avatars.githubusercontent.com/u/107928380?v=4",
                            contentDescription = "Suvojeet Sengupta",
                            modifier = Modifier.size(56.dp).clip(CircleShape).background(rule)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Suvojeet Sengupta", fontFamily = FontFamily.Serif, fontSize = 20.sp, color = ink)
                            Text("Design, code, releases, support", style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "With contributions from SMH01, and from jendermine, who built the liquid glass navigation bar. Thanks also to everyone who filed an issue or sent a log.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted
                    )
                    Spacer(Modifier.height(8.dp))
                    LinkRow("GitHub profile", "github.com/suvojeet-sengupta") { uri.openUri("https://github.com/suvojeet-sengupta") }
                    LinkRow("Telegram", "@suvojeet_sengupta") { uri.openUri("https://t.me/suvojeet_sengupta") }
                    LinkRow("Instagram", "@suvojeet__sengupta") { uri.openUri("https://www.instagram.com/suvojeet__sengupta") }
                }
            }

            item(key = "links") {
                Section("More") {
                    LinkRow(
                        "Support SuvMusic",
                        if (supporterSince != null) "You're a supporter. Thank you" else "Chip in, or star the repo"
                    ) { showSupport = true }
                    LinkRow("Source code", "Open source on GitHub") { uri.openUri(GITHUB) }
                    LinkRow("Website", "suvojeet-sengupta.github.io") { uri.openUri(WEBSITE) }
                    LinkRow("How it works", "How SuvMusic talks to YouTube Music") { onHowItWorksClick() }
                    LinkRow("Privacy policy", "What the app stores, and where") { uri.openUri(PRIVACY) }
                }
            }

            item(key = "colophon") {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 28.dp)) {
                    HorizontalDivider(color = ink, thickness = 1.dp)
                    Spacer(Modifier.height(14.dp))
                    Text("Thanks for listening.", fontFamily = FontFamily.Serif, fontSize = 22.sp, color = ink)
                    Spacer(Modifier.height(6.dp))
                    Mono("BUILD ${BuildConfig.VERSION_CODE} · ${BuildConfig.VERSION_NAME}", muted)
                }
            }
        }
    }

    if (showSupport) {
        SupportSheet(origin = SupportSheetOrigin.Manual, onDismiss = { showSupport = false })
    }
}

@Composable
private fun Section(title: String, trailing: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp).padding(top = 36.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 1.6.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            if (trailing != null) {
                Text(trailing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(16.dp))
        content()
    }
}

@Composable
private fun Mono(text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Text(text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 2.sp, color = color, modifier = modifier)
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, fontFamily = FontFamily.Serif, fontSize = 36.sp, lineHeight = 40.sp, color = MaterialTheme.colorScheme.onBackground)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CommitChart() {
    val bar = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.25f)
    val peak = MaterialTheme.colorScheme.primary
    val max = commitsPerMonth.max().toFloat()
    Column {
        Canvas(Modifier.fillMaxWidth().height(96.dp)) {
            val slot = size.width / commitsPerMonth.size
            val w = slot * 0.5f
            commitsPerMonth.forEachIndexed { i, n ->
                val h = (size.height * n / max).coerceAtLeast(2.dp.toPx())
                drawRoundRect(
                    color = if (n.toFloat() == max) peak else bar,
                    topLeft = Offset(slot * i + (slot - w) / 2, size.height - h),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(w / 2, w / 2)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            monthInitials.forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(it, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun TimelineRow(m: Milestone, isFirst: Boolean, isLast: Boolean) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 24.dp)) {
        Text(
            m.date,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(78.dp).padding(top = 3.dp)
        )
        Box(Modifier.width(20.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2
                val dotY = 9.dp.toPx()
                if (!isFirst) drawLine(line, Offset(x, 0f), Offset(x, dotY), strokeWidth = 1.5.dp.toPx())
                if (!isLast) drawLine(line, Offset(x, dotY), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
                if (isLast) {
                    drawCircle(accent, radius = 6.dp.toPx(), center = Offset(x, dotY))
                } else {
                    drawCircle(line, radius = 4.dp.toPx(), center = Offset(x, dotY))
                }
            }
        }
        Column(Modifier.weight(1f).padding(start = 10.dp, bottom = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.title, fontFamily = FontFamily.Serif, fontSize = 19.sp, lineHeight = 23.sp, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f, fill = false))
                m.version?.let {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "v$it",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(m.body, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (isLast) {
                Text(
                    "You are here.",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}
