package com.suvojeet.suvmusic.ui.screens

import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.suvojeet.suvmusic.recap.RecapArtist
import com.suvojeet.suvmusic.recap.RecapReport
import com.suvojeet.suvmusic.recap.RecapSong
import com.suvojeet.suvmusic.ui.components.SharpArtwork
import com.suvojeet.suvmusic.ui.viewmodel.ActivityBar
import com.suvojeet.suvmusic.ui.viewmodel.ListeningStatsUiState
import com.suvojeet.suvmusic.ui.viewmodel.ListeningStatsViewModel
import com.suvojeet.suvmusic.ui.viewmodel.StatsPeriod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import java.text.NumberFormat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Numerals = FontFamily.Serif

@Composable
fun ListeningStatsScreen(
    onBackClick: () -> Unit,
    onWrappedClick: (() -> Unit)? = null,
    viewModel: ListeningStatsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showShare by remember { mutableStateOf(false) }
    val report = state.report

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.weight(1f))
                if (state.hasData) {
                    IconButton(onClick = { showShare = true }) {
                        Icon(Icons.Default.Share, contentDescription = "Share")
                    }
                }
            }

            when {
                report == null && state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
                else -> StatsContent(
                    state = state,
                    onPeriod = viewModel::selectPeriod,
                    onRecapClick = onWrappedClick
                )
            }
        }
    }

    if (showShare && report != null && report.hasData) {
        StatsShareDialog(state, report, onDismiss = { showShare = false })
    }
}

@Composable
private fun StatsContent(
    state: ListeningStatsUiState,
    onPeriod: (StatsPeriod) -> Unit,
    onRecapClick: (() -> Unit)?
) {
    val report = state.report
    val fade by animateFloatAsState(if (state.isLoading) 0.45f else 1f, tween(250), label = "statsFade")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = com.suvojeet.suvmusic.ui.components.settingsBottomPadding())
    ) {
        item(key = "title") {
            Column(Modifier.padding(horizontal = 24.dp)) {
                Text(
                    "Your listening",
                    fontFamily = Numerals,
                    fontSize = 40.sp,
                    lineHeight = 44.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Counted on this phone, from every song you finish or skip.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "periods") {
            PeriodTabs(state.period, onPeriod, Modifier.padding(top = 24.dp))
        }

        if (report == null || !report.hasData) {
            item(key = "empty") {
                EmptyPeriod(state.period)
            }
        } else {
            item(key = "headline") {
                Headline(state, report, Modifier.alpha(fade))
            }
            item(key = "activity") {
                Section("Activity", trailing = averageLabel(state)) {
                    ActivityChart(state.bars, state.barsAreMonths)
                }
            }
            item(key = "habits") {
                Section("Habits") { HabitsTable(state, report) }
            }
            if (report.peakHour != null) {
                item(key = "clock") {
                    Section("When you listen") { ListeningClock(report.hourlyShare, report.peakHour) }
                }
            }
            if (report.topArtists.isNotEmpty()) {
                item(key = "artists") {
                    Section("Artists", trailing = "${formatCount(report.uniqueArtists)} in total") {
                        ArtistsBlock(report)
                    }
                }
            }
            if (report.topSongs.isNotEmpty()) {
                item(key = "songs") {
                    Section("Songs", trailing = "${formatCount(report.uniqueSongs)} in total") {
                        SongsBlock(report.topSongs)
                    }
                }
            }
            if (report.topGenres.isNotEmpty()) {
                item(key = "genres") {
                    Section("Sound") { GenresBlock(report) }
                }
            }
            if (state.period != StatsPeriod.ALL && (report.newSongs > 0 || report.oldFavourite != null)) {
                item(key = "discovery") {
                    Section("New and familiar") { DiscoveryBlock(state, report) }
                }
            }
            if (onRecapClick != null) {
                item(key = "recap") {
                    RecapLink(state.recapYear, onRecapClick)
                }
            }
            item(key = "footnote") {
                Text(
                    if (report.isEstimated) {
                        "Older plays were saved as totals, so counts from before this update are estimated. From now on every play is counted exactly."
                    } else {
                        "Every play is counted on this device. Nothing here leaves your phone."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp)
                )
            }
        }
    }
}

// region Header

@Composable
private fun PeriodTabs(selected: StatsPeriod, onSelect: (StatsPeriod) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp)) {
            StatsPeriod.entries.forEach { period ->
                val active = period == selected
                Column(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelect(period) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        period.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .height(2.dp)
                            .width(if (active) 20.dp else 0.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(1.dp))
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

@Composable
private fun Headline(state: ListeningStatsUiState, report: RecapReport, modifier: Modifier = Modifier) {
    val animated = remember { Animatable(0f) }
    LaunchedEffect(report.totalMinutes) {
        animated.animateTo(report.totalMinutes.toFloat(), tween(900, easing = FastOutSlowInEasing))
    }
    Column(modifier.padding(horizontal = 24.dp, vertical = 28.dp)) {
        Text(
            formatCount(animated.value.toLong()),
            fontFamily = Numerals,
            fontSize = 76.sp,
            lineHeight = 78.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            "minutes listened" + hoursSuffix(report.totalMinutes),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val change = state.changePercent
        val comparison = state.period.comparisonLabel
        if (change != null && comparison != null) {
            Spacer(Modifier.height(10.dp))
            val text = when {
                change > 0 -> "↑ $change% more than $comparison"
                change < 0 -> "↓ ${-change}% less than $comparison"
                else -> "About the same as $comparison"
            }
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (change >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Figure(formatCount(report.totalPlays), "plays", Modifier.weight(1f))
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Figure(formatCount(report.uniqueSongs), "songs", Modifier.weight(1f).padding(start = 16.dp))
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Figure(formatCount(report.uniqueArtists), "artists", Modifier.weight(1f).padding(start = 16.dp))
        }
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, fontFamily = Numerals, fontSize = 26.sp, color = MaterialTheme.colorScheme.onBackground)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// endregion

// region Sections

@Composable
private fun Section(title: String, trailing: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 16.dp),
            verticalAlignment = Alignment.Bottom
        ) {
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
        content()
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ActivityChart(bars: List<ActivityBar>, months: Boolean) {
    if (bars.isEmpty()) return
    val barColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f)
    val current = MaterialTheme.colorScheme.primary
    val guide = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val max = (bars.maxOf { it.minutes ?: 0L }).coerceAtLeast(1L)
    val recorded = bars.mapNotNull { it.minutes }
    val avg = if (recorded.isNotEmpty()) recorded.average().toFloat() else 0f
    val grow = remember(bars) { Animatable(0f) }
    LaunchedEffect(bars) { grow.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val peakIndex = bars.indices.maxByOrNull { bars[it].minutes ?: -1L }

    Column(Modifier.padding(horizontal = 24.dp)) {
        if (peakIndex != null && (bars[peakIndex].minutes ?: 0L) > 0L) {
            Text(
                "Peak: ${formatCount(bars[peakIndex].minutes ?: 0L)} min",
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        Canvas(Modifier.fillMaxWidth().height(132.dp)) {
            val slot = size.width / bars.size
            val barWidth = (slot * if (bars.size > 12) 0.55f else 0.42f).coerceAtMost(18.dp.toPx())
            val radius = CornerRadius(barWidth / 2, barWidth / 2)
            bars.forEachIndexed { i, bar ->
                val x = slot * i + (slot - barWidth) / 2
                val minutes = bar.minutes
                if (minutes == null) {
                    drawCircle(guide, radius = 1.5.dp.toPx(), center = Offset(x + barWidth / 2, size.height - 2.dp.toPx()))
                } else {
                    val h = (size.height * minutes / max * grow.value).coerceAtLeast(2.dp.toPx())
                    drawRoundRect(
                        color = if (bar.isCurrent || i == peakIndex) current else barColor,
                        topLeft = Offset(x, size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = radius
                    )
                }
            }
            if (avg > 0f) {
                val y = size.height - size.height * avg / max
                drawLine(
                    color = labelColor.copy(alpha = 0.6f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            bars.forEachIndexed { i, bar ->
                val show = when {
                    months -> bars.size <= 6 || i % 2 == 0 || bar.isCurrent
                    bars.size <= 7 -> true
                    else -> i % 5 == 0 || bar.isCurrent
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (show) {
                        Text(
                            bar.label,
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible,
                            color = if (bar.isCurrent) MaterialTheme.colorScheme.onBackground else labelColor
                        )
                    }
                }
            }
        }
        if (bars.any { it.minutes == null }) {
            Text(
                "Dots mark days from before daily tracking started.",
                style = MaterialTheme.typography.bodySmall,
                color = labelColor,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}

@Composable
private fun HabitsTable(state: ListeningStatsUiState, report: RecapReport) {
    val cells = buildList {
        add(Triple("Listening days", "${state.daysListened} of ${state.daysInPeriod}", consistencyNote(state)))
        add(Triple("Current streak", plural(state.currentStreak, "day"), if (state.currentStreak > 0) "Keep it going today" else "Play a song to start one"))
        add(Triple("Longest run", plural(state.longestStreak, "day"), "Days in a row in this period"))
        add(
            Triple(
                "Busiest day",
                state.busiestDayLabel ?: "—",
                if (state.busiestDayLabel != null) "${formatCount(state.busiestDayMinutes)} minutes" else "No daily data yet"
            )
        )
        add(Triple("Most active", report.peakHour?.let(::hourLabel) ?: "—", report.peakHour?.let(::dayPart) ?: ""))
        add(Triple("Skip rate", "${(report.skipRate * 100).toInt()}%", skipNote(report.skipRate)))
    }
    Column(Modifier.padding(horizontal = 24.dp)) {
        cells.chunked(2).forEachIndexed { rowIndex, pair ->
            if (rowIndex > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                HabitCell(pair[0], Modifier.weight(1f).padding(end = 12.dp, top = 14.dp, bottom = 14.dp))
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                if (pair.size > 1) {
                    HabitCell(pair[1], Modifier.weight(1f).padding(start = 16.dp, top = 14.dp, bottom = 14.dp))
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HabitCell(cell: Triple<String, String, String>, modifier: Modifier) {
    Column(modifier) {
        Text(cell.first, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(
            cell.second,
            fontFamily = Numerals,
            fontSize = 24.sp,
            lineHeight = 28.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (cell.third.isNotEmpty()) {
            Text(cell.third, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ListeningClock(hourlyShare: List<Float>, peakHour: Int) {
    val ink = MaterialTheme.colorScheme.onBackground
    val accent = MaterialTheme.colorScheme.primary
    val faint = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val maxShare = (hourlyShare.maxOrNull() ?: 0f).coerceAtLeast(0.0001f)
    val (blockStart, blockShare) = busiestBlock(hourlyShare)
    val grow = remember(hourlyShare) { Animatable(0f) }
    LaunchedEffect(hourlyShare) { grow.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(168.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2, size.height / 2)
                val outer = size.minDimension / 2 - 14.dp.toPx()
                val inner = outer * 0.42f
                drawCircle(faint, radius = inner, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                for (h in 0 until 24) {
                    val angle = (h / 24f) * 2 * PI - PI / 2
                    val share = hourlyShare.getOrElse(h) { 0f } / maxShare
                    val len = (outer - inner) * (0.06f + 0.94f * share) * grow.value
                    val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                    drawLine(
                        color = if (h == peakHour) accent else ink.copy(alpha = 0.18f + 0.5f * share),
                        start = center + dir * (inner + 3.dp.toPx()),
                        end = center + dir * (inner + 3.dp.toPx() + len),
                        strokeWidth = 5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = labelColor
                    textSize = 9.sp.toPx()
                    textAlign = android.graphics.Paint.Align.CENTER
                }
                listOf(0 to "12a", 6 to "6a", 12 to "12p", 18 to "6p").forEach { (h, text) ->
                    val angle = (h / 24f) * 2 * PI - PI / 2
                    val r = outer + 8.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText(
                        text,
                        center.x + (cos(angle) * r).toFloat(),
                        center.y + (sin(angle) * r).toFloat() + 3.dp.toPx(),
                        paint
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(hourLabel(peakHour), fontFamily = Numerals, fontSize = 20.sp, color = ink)
                Text("peak", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${hourLabel(blockStart)} – ${hourLabel((blockStart + 3) % 24)}",
                fontFamily = Numerals,
                fontSize = 22.sp,
                color = ink
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Your busiest three hours. ${(blockShare * 100).toInt()}% of your listening happens here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Text(dayPart(peakHour), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ArtistsBlock(report: RecapReport) {
    val top = report.topArtists.first()
    Column(Modifier.padding(horizontal = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SharpArtwork(top.imageUrl, Modifier.size(84.dp).clip(CircleShape), contentDescription = top.name)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text("No. 1", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(
                    top.name,
                    fontFamily = Numerals,
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    "${formatCount(top.plays)} plays · ${formatCount(top.minutes)} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        ShareLine(report.topArtistShare)
        Text(
            "${percent(report.topArtistShare)} of everything you played. Most played: ${top.topSongTitle}.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
        Spacer(Modifier.height(18.dp))
        report.topArtists.drop(1).forEachIndexed { i, artist ->
            ArtistRow(i + 2, artist, report.totalPlays)
        }
    }
}

@Composable
private fun ArtistRow(rank: Int, artist: RecapArtist, totalPlays: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Rank(rank)
        SharpArtwork(artist.imageUrl, Modifier.size(40.dp).clip(CircleShape), contentDescription = artist.name)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(artist.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(4.dp))
            ShareLine(artist.plays.toFloat() / totalPlays.coerceAtLeast(1), thin = true)
        }
        Spacer(Modifier.width(14.dp))
        Text("${formatCount(artist.plays)}", fontFamily = Numerals, fontSize = 17.sp, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun SongsBlock(songs: List<RecapSong>) {
    Column(Modifier.padding(horizontal = 24.dp)) {
        songs.forEachIndexed { i, song ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(start = 92.dp))
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Rank(i + 1)
                SharpArtwork(song.thumbnailUrl, Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)), contentDescription = song.title)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground)
                    Text(song.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(formatCount(song.plays), fontFamily = Numerals, fontSize = 17.sp, color = MaterialTheme.colorScheme.onBackground)
                    Text(if (song.plays == 1) "play" else "plays", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun GenresBlock(report: RecapReport) {
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary
    )
    val rest = (1f - report.topGenres.sumOf { it.share.toDouble() }.toFloat()).coerceAtLeast(0f)
    val restColor = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.padding(horizontal = 24.dp)) {
        Text(
            "Mostly ${genreLabel(report.topGenres.first().name)}",
            fontFamily = Numerals,
            fontSize = 24.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
        ) {
            report.topGenres.forEachIndexed { i, g ->
                if (g.share > 0f) {
                    Box(Modifier.weight(g.share).fillMaxHeight().background(colors[i % colors.size]))
                    Spacer(Modifier.width(2.dp))
                }
            }
            if (rest > 0.01f) Box(Modifier.weight(rest).fillMaxHeight().background(restColor))
        }
        Spacer(Modifier.height(14.dp))
        report.topGenres.forEachIndexed { i, g ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(colors[i % colors.size], CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(genreLabel(g.name), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                Text(percent(g.share), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            "Genres are guessed from song titles and artists, so treat them as a rough picture.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun DiscoveryBlock(state: ListeningStatsUiState, report: RecapReport) {
    Column(Modifier.padding(horizontal = 24.dp)) {
        if (report.newSongs > 0) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Figure(formatCount(report.newSongs), "new songs", Modifier.weight(1f))
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Figure(formatCount(report.newArtists), "new artists", Modifier.weight(1f).padding(start = 16.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "${percent(report.discoveryShare)} of the songs you played ${periodPhrase(state.period)} were new to you.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        report.oldFavourite?.let { song ->
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SharpArtwork(song.thumbnailUrl, Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)), contentDescription = song.title)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Still on repeat", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        song.firstHeardYear?.let { "First played in $it · ${formatCount(song.plays)} plays now" } ?: "${formatCount(song.plays)} plays",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun RecapLink(year: Int, onClick: () -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 24.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Recap $year", fontFamily = Numerals, fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground)
                Text("Your year as a story, with music. You can save it as a video.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
        }
    }
}

@Composable
private fun EmptyPeriod(period: StatsPeriod) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp)) {
        Text("Nothing here yet", fontFamily = Numerals, fontSize = 28.sp, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(8.dp))
        Text(
            if (period == StatsPeriod.ALL) "Play a few songs and your listening will start to show up here."
            else "No plays in this period. Try a longer range above.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Rank(rank: Int) {
    Text(
        rank.toString().padStart(2, '0'),
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(26.dp)
    )
}

@Composable
private fun ShareLine(share: Float, thin: Boolean = false) {
    val height: Dp = if (thin) 3.dp else 5.dp
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(share.coerceIn(0.01f, 1f))
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

// endregion

// region Share

@Composable
private fun StatsShareDialog(state: ListeningStatsUiState, report: RecapReport, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            StatsShareCard(
                state,
                report,
                Modifier.drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Close", color = Color.White) }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (busy) return@Button
                        busy = true
                        scope.launch {
                            try {
                                val bitmap = layer.toImageBitmap().asAndroidBitmap()
                                val uri = withContext(Dispatchers.IO) {
                                    val dir = java.io.File(context.cacheDir, "images").apply { mkdirs() }
                                    dir.listFiles { f -> f.name.startsWith("listening_") }?.forEach { it.delete() }
                                    val file = java.io.File(dir, "listening_${System.currentTimeMillis()}.png")
                                    file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                                    androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share"))
                            } catch (e: Exception) {
                                android.widget.Toast.makeText(context, "Couldn't create the image", android.widget.Toast.LENGTH_SHORT).show()
                            } finally {
                                busy = false
                            }
                        }
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Paper, contentColor = Ink)
                ) {
                    Text("Share image", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private val Paper = Color(0xFFF3EEE4)
private val Ink = Color(0xFF1C1A17)
private val Rust = Color(0xFFB5441B)

@Composable
private fun StatsShareCard(state: ListeningStatsUiState, report: RecapReport, modifier: Modifier = Modifier) {
    Column(
        modifier
            .width(320.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Paper)
            .padding(24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("SUVMUSIC", fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 2.sp, color = Ink, modifier = Modifier.weight(1f))
            Text(state.period.label.uppercase(), fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 2.sp, color = Rust)
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = Ink, thickness = 1.dp)
        Spacer(Modifier.height(18.dp))
        Text(formatCount(report.totalMinutes), fontFamily = Numerals, fontSize = 64.sp, lineHeight = 66.sp, color = Ink)
        Text("minutes of music", fontFamily = Numerals, fontSize = 16.sp, color = Ink.copy(alpha = 0.7f))
        Spacer(Modifier.height(20.dp))
        CardList("Artists", report.topArtists.take(3).map { it.name })
        Spacer(Modifier.height(14.dp))
        CardList("Songs", report.topSongs.take(3).map { "${it.title} — ${it.artist}" })
        Spacer(Modifier.height(18.dp))
        HorizontalDivider(color = Ink.copy(alpha = 0.3f), thickness = 1.dp)
        Spacer(Modifier.height(10.dp))
        Row {
            CardFigure(formatCount(report.totalPlays), "plays", Modifier.weight(1f))
            CardFigure(formatCount(report.uniqueSongs), "songs", Modifier.weight(1f))
            CardFigure(report.peakHour?.let(::hourLabel) ?: "—", "peak hour", Modifier.weight(1f))
        }
    }
}

@Composable
private fun CardList(title: String, rows: List<String>) {
    Text(title.uppercase(), fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.5.sp, color = Rust)
    Spacer(Modifier.height(4.dp))
    rows.forEachIndexed { i, text ->
        Row(Modifier.padding(vertical = 2.dp)) {
            Text("${i + 1}", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Ink.copy(alpha = 0.5f), modifier = Modifier.width(18.dp))
            Text(text, fontSize = 14.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CardFigure(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, fontFamily = Numerals, fontSize = 18.sp, color = Ink)
        Text(label, fontSize = 11.sp, color = Ink.copy(alpha = 0.6f))
    }
}

// endregion

// region Formatting

private fun formatCount(n: Long): String = NumberFormat.getIntegerInstance().format(n)
private fun formatCount(n: Int): String = formatCount(n.toLong())

private fun percent(share: Float): String = "${(share * 100).toInt().coerceIn(0, 100)}%"

private fun periodPhrase(period: StatsPeriod): String = when (period) {
    StatsPeriod.WEEK -> "in the last 7 days"
    StatsPeriod.MONTH -> "in the last 30 days"
    StatsPeriod.YEAR -> "this year"
    StatsPeriod.ALL -> "so far"
}

private fun plural(n: Int, word: String): String = "$n ${if (n == 1) word else word + "s"}"

private fun hoursSuffix(minutes: Long): String =
    if (minutes >= 120) " · ${formatCount(minutes / 60)} hours" else ""

private fun averageLabel(state: ListeningStatsUiState): String? {
    val minutes = state.report?.totalMinutes ?: return null
    if (state.daysListened <= 0) return null
    return "${formatCount(minutes / state.daysListened)} min on a listening day"
}

private fun consistencyNote(state: ListeningStatsUiState): String {
    if (state.daysInPeriod <= 0) return ""
    val ratio = state.daysListened.toFloat() / state.daysInPeriod
    return when {
        ratio >= 0.85f -> "Almost every day"
        ratio >= 0.5f -> "More days than not"
        ratio > 0f -> "Now and then"
        else -> "No daily data yet"
    }
}

private fun skipNote(rate: Float): String = when {
    rate < 0.1f -> "You let songs play out"
    rate < 0.3f -> "You skip now and then"
    else -> "You skip a lot. Try Discover mix"
}

private fun hourLabel(hour: Int): String = when {
    hour == 0 -> "12 am"
    hour < 12 -> "$hour am"
    hour == 12 -> "12 pm"
    else -> "${hour - 12} pm"
}

private fun dayPart(hour: Int): String = when (hour) {
    in 5..11 -> "A morning listener"
    in 12..16 -> "Mostly afternoons"
    in 17..21 -> "Mostly evenings"
    else -> "Mostly late at night"
}

private fun busiestBlock(share: List<Float>): Pair<Int, Float> {
    if (share.size < 24) return 0 to 0f
    var bestStart = 0
    var best = -1f
    for (h in 0 until 24) {
        val sum = share[h] + share[(h + 1) % 24] + share[(h + 2) % 24]
        if (sum > best) {
            best = sum
            bestStart = h
        }
    }
    return bestStart to best.coerceAtLeast(0f)
}

private fun genreLabel(name: String): String = when (name) {
    "r&b" -> "R&B"
    "k-pop" -> "K-pop"
    "lo-fi" -> "lo-fi"
    "hip-hop" -> "hip-hop"
    else -> name.replaceFirstChar { it.titlecase() }
}

// endregion
