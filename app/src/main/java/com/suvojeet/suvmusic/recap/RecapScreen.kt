package com.suvojeet.suvmusic.recap

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.datasource.DataSource
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.suvojeet.suvmusic.data.repository.RemoteAudioRepository
import com.suvojeet.suvmusic.data.repository.YouTubeRepository
import com.suvojeet.suvmusic.di.Q_DOWNLOAD_DATA_SOURCE
import com.suvojeet.suvmusic.di.Q_PLAYER_DATA_SOURCE
import com.suvojeet.suvmusic.player.MusicPlayer
import com.suvojeet.suvmusic.util.ImageUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.qualifier.named
import java.io.File
import java.text.DateFormatSymbols
import java.text.NumberFormat
import kotlin.math.cos
import kotlin.math.sin

class RecapViewModel(
    private val generator: RecapGenerator
) : ViewModel() {
    private val _report = MutableStateFlow<RecapReport?>(null)
    val report: StateFlow<RecapReport?> = _report.asStateFlow()

    init {
        viewModelScope.launch { _report.value = generator.generate(RecapSchedule.availableYear()) }
    }
}

private const val PAGE_SECONDS = 10f

/** Multiplier for every reveal delay and duration, so each page unfolds slowly. */
private const val SLOW = 1.6f

/** True while pages are being captured for the video: everything renders in its final state at once. */
private val LocalRecapInstant = compositionLocalOf { false }

@Composable
fun RecapScreen(
    onBack: () -> Unit,
    viewModel: RecapViewModel = koinViewModel()
) {
    val report by viewModel.report.collectAsStateWithLifecycle()
    val current = report
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            current == null -> RecapMessage(
                palette = Palettes.intro,
                headline = "Building your Recap…",
                body = "Counting every play, artist and late-night session."
            )
            !current.hasData -> RecapMessage(
                palette = Palettes.minutes,
                headline = "Your ${current.year} Recap is waiting",
                body = "Play a few more songs and come back — your year in music will show up here."
            )
            else -> RecapStory(current, onBack)
        }
        if (current == null || !current.hasData) {
            IconButton(onClick = onBack, modifier = Modifier.statusBarsPadding().padding(8.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }
        }
    }
}

@Composable
private fun RecapMessage(palette: List<Color>, headline: String, body: String) {
    Box(Modifier.fillMaxSize()) {
        RecapBackdrop(palette, null)
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(headline, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black, lineHeight = 38.sp)
            Spacer(Modifier.height(12.dp))
            Text(body, color = Color.White.copy(alpha = 0.8f), fontSize = 17.sp)
        }
    }
}

// region Story

private sealed class RecapPage(val palette: List<Color>, val imageUrl: String? = null) {
    object Intro : RecapPage(Palettes.intro)
    object Minutes : RecapPage(Palettes.minutes)
    object Days : RecapPage(Palettes.days)
    class FirstSong(val song: RecapSong) : RecapPage(Palettes.first, song.thumbnailUrl)
    object Genres : RecapPage(Palettes.genres)
    class TopArtist(val artist: RecapArtist) : RecapPage(Palettes.topArtist, artist.imageUrl)
    object Artists : RecapPage(Palettes.artists)
    class TopSong(val song: RecapSong) : RecapPage(Palettes.topSong, song.thumbnailUrl)
    object Songs : RecapPage(Palettes.songs)
    class Album(val album: RecapAlbum) : RecapPage(Palettes.album, album.thumbnailUrl)
    object Months : RecapPage(Palettes.months)
    object Clock : RecapPage(Palettes.clock)
    object Discovery : RecapPage(Palettes.discovery)
    class OldFavourite(val song: RecapSong) : RecapPage(Palettes.oldFavourite, song.thumbnailUrl)
    class Skipped(val song: RecapSong) : RecapPage(Palettes.skipped, song.thumbnailUrl)
    object Personality : RecapPage(Palettes.personality)
    object Summary : RecapPage(Palettes.summary)
}

private fun buildPages(r: RecapReport): List<RecapPage> = buildList {
    add(RecapPage.Intro)
    add(RecapPage.Minutes)
    if (r.daysListened != null && r.daysListened > 0) add(RecapPage.Days)
    r.firstSong?.let { add(RecapPage.FirstSong(it)) }
    if (r.topGenres.isNotEmpty()) add(RecapPage.Genres)
    r.topArtists.firstOrNull()?.let { add(RecapPage.TopArtist(it)) }
    if (r.topArtists.size >= 3) add(RecapPage.Artists)
    r.topSongs.firstOrNull()?.let { add(RecapPage.TopSong(it)) }
    if (r.topSongs.size >= 3) add(RecapPage.Songs)
    r.topAlbum?.let { add(RecapPage.Album(it)) }
    if (r.monthlyMinutes != null && r.topMonth != null) add(RecapPage.Months)
    if (r.peakHour != null) add(RecapPage.Clock)
    if (r.newSongs > 0) add(RecapPage.Discovery)
    r.oldFavourite?.let { add(RecapPage.OldFavourite(it)) }
    r.mostSkipped?.let { add(RecapPage.Skipped(it)) }
    add(RecapPage.Personality)
    add(RecapPage.Summary)
}

private fun soundtrackFor(page: RecapPage, r: RecapReport): RecapSong? = when (page) {
    RecapPage.Intro, RecapPage.Personality, RecapPage.Summary -> r.topSongs.firstOrNull()
    is RecapPage.TopSong -> page.song
    is RecapPage.FirstSong -> page.song
    is RecapPage.OldFavourite -> page.song
    RecapPage.Songs -> r.topSongs.getOrNull(1)
    RecapPage.Genres -> r.topSongs.getOrNull(2)
    RecapPage.Discovery -> r.topSongs.getOrNull(3)
    else -> null
}

private sealed interface ExportState {
    data object Idle : ExportState
    data class Working(val label: String, val progress: Float) : ExportState
    data class Done(val video: File, val savedUri: Uri?) : ExportState
    data class Failed(val message: String) : ExportState
}

@Composable
private fun RecapStory(report: RecapReport, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pages = remember(report) { buildPages(report) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var muted by rememberSaveable { mutableStateOf(false) }
    var export by remember { mutableStateOf<ExportState>(ExportState.Idle) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    val exporting = export is ExportState.Working
    val pageLayer = rememberGraphicsLayer()

    val youTubeRepository = koinInject<YouTubeRepository>()
    val remoteAudioRepository = koinInject<RemoteAudioRepository>()
    val playerDataSource = koinInject<DataSource.Factory>(named(Q_PLAYER_DATA_SOURCE))
    val downloadDataSource = koinInject<DataSource.Factory>(named(Q_DOWNLOAD_DATA_SOURCE))
    val musicPlayer = koinInject<MusicPlayer>()
    val soundtrack = remember {
        RecapSoundtrack(context, playerDataSource, youTubeRepository, remoteAudioRepository)
    }

    DisposableEffect(Unit) {
        if (musicPlayer.playerState.value.isPlaying) musicPlayer.pause()
        onDispose { soundtrack.release() }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> soundtrack.hold()
                Lifecycle.Event.ON_START -> if (export !is ExportState.Working) soundtrack.resume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var activeSong by remember { mutableStateOf(report.topSongs.firstOrNull()) }
    val pageSong = soundtrackFor(pages[index], report)
    LaunchedEffect(pageSong?.id) {
        if (pageSong != null && !exporting) activeSong = pageSong
    }
    LaunchedEffect(activeSong?.id) {
        activeSong?.let { soundtrack.play(it) }
    }
    LaunchedEffect(muted) { soundtrack.muted = muted }

    fun go(to: Int) {
        val target = to.coerceIn(0, pages.lastIndex)
        if (target != index) {
            progress = 0f
            index = target
        }
    }

    LaunchedEffect(index, paused, exporting) {
        if (paused || exporting) return@LaunchedEffect
        if (index >= pages.lastIndex) {
            progress = 1f
            return@LaunchedEffect
        }
        var last = withFrameNanos { it }
        while (progress < 1f) {
            val now = withFrameNanos { it }
            progress = (progress + (now - last) / 1_000_000_000f / PAGE_SECONDS).coerceAtMost(1f)
            last = now
        }
        go(index + 1)
    }

    fun startExport() {
        if (exportJob?.isActive == true) return
        exportJob = scope.launch {
            val returnTo = index
            val slides = ArrayList<Bitmap>()
            var audio: File? = null
            soundtrack.hold()
            try {
                export = ExportState.Working("Capturing your Recap…", 0f)
                for (i in pages.indices) {
                    index = i
                    progress = 0f
                    delay(if (pages[i].imageUrl != null) 1_200L else 600L)
                    val shot = pageLayer.toImageBitmap().asAndroidBitmap()
                    slides += withContext(Dispatchers.Default) { RecapVideoExporter.toSlide(shot) }
                    export = ExportState.Working("Capturing your Recap…", 0.3f * (i + 1) / pages.size)
                }
                index = returnTo
                export = ExportState.Working("Adding ${report.topSongs.firstOrNull()?.title ?: "your soundtrack"}…", 0.32f)
                val durationMs = RecapVideoExporter.durationMs(slides.size)
                audio = report.topSongs.firstOrNull()?.let { song ->
                    runCatching { soundtrack.resolve(song) }.getOrNull()?.let { uri ->
                        RecapVideoExporter.prepareAudio(context, uri, song.id, durationMs, downloadDataSource)
                    }
                }
                val out = File(File(context.cacheDir, "recap").apply { mkdirs() }, "SuvMusic_Recap_${report.year}.mp4")
                export = ExportState.Working("Rendering video…", 0.4f)
                RecapVideoExporter.encode(slides, audio, out) { p ->
                    export = ExportState.Working("Rendering video…", 0.4f + 0.55f * p)
                }
                export = ExportState.Working("Saving to your gallery…", 0.97f)
                val saved = RecapVideoExporter.saveToGallery(context, out, report.year)
                export = ExportState.Done(out, saved)
            } catch (e: CancellationException) {
                export = ExportState.Idle
                index = returnTo
                throw e
            } catch (e: Exception) {
                export = ExportState.Failed(e.message ?: "Something went wrong while making the video.")
                index = returnTo
            } finally {
                audio?.delete()
                slides.forEach { it.recycle() }
                soundtrack.resume()
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(pages.size) {
                detectTapGestures(
                    onPress = {
                        paused = true
                        tryAwaitRelease()
                        paused = false
                    },
                    onTap = { offset ->
                        if (offset.x < size.width * 0.3f) go(index - 1) else go(index + 1)
                    }
                )
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    pageLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(pageLayer)
                }
        ) {
            CompositionLocalProvider(LocalRecapInstant provides exporting) {
                Crossfade(
                    targetState = index,
                    animationSpec = if (exporting) snap() else tween(900),
                    label = "recapBackdrop"
                ) { i ->
                    RecapBackdrop(pages[i].palette, pages[i].imageUrl)
                }

                AnimatedContent(
                    targetState = index,
                    transitionSpec = {
                        if (exporting) {
                            EnterTransition.None.togetherWith(ExitTransition.None)
                        } else {
                            (fadeIn(tween(800, delayMillis = 200)) + scaleIn(tween(1000), initialScale = 0.94f))
                                .togetherWith(fadeOut(tween(400)))
                        }
                    },
                    label = "recapPage"
                ) { i ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(top = 64.dp, bottom = 24.dp, start = 28.dp, end = 28.dp)
                    ) {
                        RecapPageContent(pages[i], report, onReplay = { go(0) }, onDownload = ::startExport)
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                pages.indices.forEach { i ->
                    val fill = when {
                        i < index -> 1f
                        i == index -> progress
                        else -> 0f
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.28f))
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(Color.White))
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "SuvMusic Recap · ${report.year}",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
                IconButton(onClick = { muted = !muted }) {
                    Icon(
                        if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (muted) "Unmute" else "Mute",
                        tint = Color.White
                    )
                }
                IconButton(onClick = ::startExport) {
                    Icon(Icons.Default.Download, contentDescription = "Download video", tint = Color.White)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }

        when (val state = export) {
            ExportState.Idle -> Unit
            is ExportState.Working -> ExportOverlay {
                CircularProgressIndicator(
                    progress = { state.progress },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.2f),
                    strokeWidth = 6.dp,
                    modifier = Modifier.size(84.dp)
                )
                Spacer(Modifier.height(24.dp))
                Text(state.label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Text("${(state.progress * 100).toInt()}%", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp)
                Spacer(Modifier.height(28.dp))
                TextButton(onClick = { exportJob?.cancel() }) {
                    Text("Cancel", color = Color.White)
                }
            }
            is ExportState.Done -> ExportOverlay {
                Text("Your Recap video is ready", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Body(
                    if (state.savedUri != null) "Saved to Movies/SuvMusic in your gallery." else "Couldn't save it to the gallery, but you can still share it.",
                    center = true
                )
                Spacer(Modifier.height(28.dp))
                Button(
                    onClick = {
                        val uri = RecapVideoExporter.shareUri(context, state.video)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "video/mp4"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_TEXT, "My ${report.year} SuvMusic Recap #SuvMusicRecap")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share your Recap video"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share video", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { export = ExportState.Idle }) {
                    Text("Done", color = Color.White)
                }
            }
            is ExportState.Failed -> ExportOverlay {
                Text("Couldn't make the video", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Body(state.message, center = true)
                Spacer(Modifier.height(24.dp))
                OutlinedButton(onClick = { export = ExportState.Idle }) {
                    Text("Close", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ExportOverlay(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            content()
        }
    }
}

@Composable
private fun RecapPageContent(page: RecapPage, r: RecapReport, onReplay: () -> Unit, onDownload: () -> Unit) {
    when (page) {
        RecapPage.Intro -> IntroPage(r)
        RecapPage.Minutes -> MinutesPage(r)
        RecapPage.Days -> DaysPage(r)
        is RecapPage.FirstSong -> SongHeroPage(
            label = if (r.firstSongIsDiscovery) "Your first new find of ${r.year}" else "Your ${r.year} started with",
            song = page.song,
            footer = if (r.firstSongIsDiscovery) "The first song you discovered this year." else "The very first play of your year."
        )
        RecapPage.Genres -> GenresPage(r)
        is RecapPage.TopArtist -> TopArtistPage(page.artist, r)
        RecapPage.Artists -> ArtistsPage(r)
        is RecapPage.TopSong -> SongHeroPage(
            label = "Your song of the year",
            song = page.song,
            footer = "Played ${formatNumber(page.song.plays)} times · ${formatNumber(page.song.minutes)} minutes"
        )
        RecapPage.Songs -> SongsPage(r)
        is RecapPage.Album -> AlbumPage(page.album)
        RecapPage.Months -> MonthsPage(r)
        RecapPage.Clock -> ClockPage(r)
        RecapPage.Discovery -> DiscoveryPage(r)
        is RecapPage.OldFavourite -> SongHeroPage(
            label = "Still on repeat",
            song = page.song,
            footer = page.song.firstHeardYear?.let {
                "First heard in $it — and you still played it ${formatNumber(page.song.plays)} times this year."
            } ?: "An old favourite you kept coming back to."
        )
        is RecapPage.Skipped -> SongHeroPage(
            label = "The one you kept skipping",
            song = page.song,
            footer = "Skipped again and again, yet it never left your queue."
        )
        RecapPage.Personality -> PersonalityPage(r)
        RecapPage.Summary -> SummaryPage(r, onReplay, onDownload)
    }
}

// endregion

// region Pages

@Composable
private fun IntroPage(r: RecapReport) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Text("SUVMUSIC", color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp) }
        Reveal(150) { Text("Recap", color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Black, lineHeight = 64.sp) }
        Reveal(350) {
            Text(
                "${r.year}",
                style = TextStyle(
                    brush = Brush.linearGradient(listOf(Color(0xFFFFD54F), Color(0xFFFF4081), Color(0xFF7C4DFF))),
                    fontSize = 120.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 120.sp
                )
            )
        }
        Spacer(Modifier.height(16.dp))
        Reveal(700) {
            Text(
                "${formatNumber(r.totalPlays)} plays. ${formatNumber(r.uniqueSongs)} songs. ${formatNumber(r.uniqueArtists)} artists. One year.",
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.height(36.dp))
        Reveal(1100) { Text("Tap to begin  →", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp) }
    }
}

@Composable
private fun MinutesPage(r: RecapReport) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("This year you listened for") }
        Reveal(150) { CountUpText(r.totalMinutes, 88.sp) }
        Reveal(250) { Text("minutes", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(20.dp))
        val hours = r.totalMinutes / 60
        val days = r.totalMinutes / (60 * 24)
        Reveal(900) {
            Body(
                if (days >= 1) "That's ${formatNumber(hours)} hours — more than $days full ${if (days == 1L) "day" else "days"} of nonstop music."
                else "That's ${formatNumber(hours)} hours of pure music."
            )
        }
        Spacer(Modifier.height(24.dp))
        Reveal(1200) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatPill(formatNumber(r.totalPlays), "plays")
                StatPill(formatNumber(r.uniqueSongs), "songs")
                StatPill(formatNumber(r.uniqueArtists), "artists")
            }
        }
        if (r.isEstimated) {
            Spacer(Modifier.height(20.dp))
            Reveal(1500) {
                Text(
                    "Early-year numbers are estimated from your listening history.",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun DaysPage(r: RecapReport) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("You pressed play on") }
        Reveal(150) { CountUpText((r.daysListened ?: 0).toLong(), 96.sp) }
        Reveal(250) { Text("days this year", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(28.dp))
        r.longestStreak?.takeIf { it > 1 }?.let {
            Reveal(800) { FactRow("Longest streak", "$it days in a row") }
        }
        r.biggestDay?.let { d ->
            Spacer(Modifier.height(12.dp))
            Reveal(1050) { FactRow("Biggest day", "${monthShort(d.month)} ${d.day} · ${formatNumber(d.minutes)} min") }
        }
    }
}

@Composable
private fun GenresPage(r: RecapReport) {
    val top = r.topGenres.first()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("Your sound was") }
        Reveal(200) {
            Text(
                genreLabel(top.name),
                style = TextStyle(
                    brush = Brush.linearGradient(listOf(Color.White, Color(0xFFFF80AB))),
                    fontSize = 64.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 66.sp
                )
            )
        }
        Spacer(Modifier.height(32.dp))
        r.topGenres.forEachIndexed { i, g ->
            Reveal(600 + i * 200) { GenreBar(genreLabel(g.name), g.share, i == 0, 600 + i * 200) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TopArtistPage(artist: RecapArtist, r: RecapReport) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Reveal(0) { Label("Your top artist") }
        Spacer(Modifier.height(24.dp))
        Reveal(150) {
            Box(
                Modifier
                    .size(232.dp)
                    .border(4.dp, Brush.sweepGradient(listOf(Color(0xFFFFC400), Color(0xFFFF3D00), Color(0xFFFF4081), Color(0xFFFFC400))), CircleShape)
                    .padding(8.dp)
            ) {
                Artwork(artist.imageUrl, Modifier.fillMaxSize().clip(CircleShape))
            }
        }
        Spacer(Modifier.height(24.dp))
        Reveal(450) {
            Text(
                artist.name,
                color = Color.White,
                fontSize = 42.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                lineHeight = 44.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(8.dp))
        Reveal(700) { Body("${formatNumber(artist.plays)} plays · ${formatNumber(artist.minutes)} minutes", center = true) }
        Spacer(Modifier.height(20.dp))
        Reveal(1000) {
            Body(
                "That's ${percent(r.topArtistShare)} of everything you played. Your favourite: “${artist.topSongTitle}”.",
                center = true
            )
        }
    }
}

@Composable
private fun ArtistsPage(r: RecapReport) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Headline("Your top artists") }
        Spacer(Modifier.height(24.dp))
        r.topArtists.forEachIndexed { i, a ->
            Reveal(250 + i * 140) {
                RankRow(
                    rank = i + 1,
                    imageUrl = a.imageUrl,
                    title = a.name,
                    subtitle = "${formatNumber(a.plays)} plays",
                    circle = true,
                    highlight = i == 0
                )
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SongsPage(r: RecapReport) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Headline("Your top songs") }
        Spacer(Modifier.height(20.dp))
        r.topSongs.take(8).forEachIndexed { i, s ->
            Reveal(200 + i * 110) {
                RankRow(
                    rank = i + 1,
                    imageUrl = s.thumbnailUrl,
                    title = s.title,
                    subtitle = "${s.artist} · ${formatNumber(s.plays)} plays",
                    circle = false,
                    highlight = i == 0
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SongHeroPage(label: String, song: RecapSong, footer: String) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Reveal(0) { Label(label) }
        Spacer(Modifier.height(24.dp))
        Reveal(150) {
            Artwork(
                song.thumbnailUrl,
                Modifier
                    .size(260.dp)
                    .shadow(32.dp, RoundedCornerShape(24.dp))
                    .clip(RoundedCornerShape(24.dp))
            )
        }
        Spacer(Modifier.height(28.dp))
        Reveal(450) {
            Text(
                song.title,
                color = Color.White,
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                lineHeight = 36.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Reveal(600) { Body(song.artist, center = true) }
        Spacer(Modifier.height(20.dp))
        Reveal(900) { Body(footer, center = true) }
    }
}

@Composable
private fun AlbumPage(album: RecapAlbum) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Reveal(0) { Label("Album on heavy rotation") }
        Spacer(Modifier.height(24.dp))
        Reveal(150) {
            Box(contentAlignment = Alignment.CenterEnd) {
                Box(
                    Modifier
                        .padding(start = 60.dp)
                        .size(220.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0xFF333333), Color(0xFF0A0A0A))))
                )
                Artwork(
                    album.thumbnailUrl,
                    Modifier
                        .padding(end = 60.dp)
                        .size(240.dp)
                        .shadow(28.dp, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        }
        Spacer(Modifier.height(28.dp))
        Reveal(450) {
            Text(
                album.title,
                color = Color.White,
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Reveal(600) { Body(album.artist, center = true) }
        Spacer(Modifier.height(16.dp))
        Reveal(850) { Body("${formatNumber(album.plays)} plays across the album", center = true) }
    }
}

@Composable
private fun MonthsPage(r: RecapReport) {
    val months = r.monthlyMinutes ?: return
    val top = r.topMonth ?: return
    val max = (months.maxOrNull() ?: 1L).coerceAtLeast(1L)
    val grow = animatedGrow(1f, 400, 1200)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("Your year, month by month") }
        Reveal(150) { Headline("${monthLong(top)} was your month") }
        Spacer(Modifier.height(32.dp))
        Row(
            Modifier.fillMaxWidth().height(220.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            months.forEachIndexed { i, m ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val h = (m.toFloat() / max) * grow
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((196f * h).coerceAtLeast(4f).dp)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(
                                if (i == top) Brush.verticalGradient(listOf(Color(0xFFFFEA00), Color(0xFFFF4081)))
                                else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.25f)))
                            )
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(monthShort(i).take(1), color = Color.White.copy(alpha = if (i == top) 1f else 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Reveal(1200) { Body("${formatNumber(months[top])} minutes in ${monthLong(top)} alone.") }
    }
}

@Composable
private fun ClockPage(r: RecapReport) {
    val peak = r.peakHour ?: return
    val grow = animatedGrow(1f, 500, 1100)
    val maxShare = (r.hourlyShare.maxOrNull() ?: 1f).coerceAtLeast(0.0001f)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("Your music peaked around") }
        Reveal(150) { Text(hourLabel(peak), color = Color.White, fontSize = 88.sp, fontWeight = FontWeight.Black) }
        Spacer(Modifier.height(16.dp))
        Reveal(400) {
            Body(
                when (peak) {
                    in 5..11 -> "You started your days with music."
                    in 12..16 -> "Afternoons were made for music."
                    in 17..21 -> "Evenings were your prime time."
                    else -> "Late-night sessions were your thing."
                }
            )
        }
        Spacer(Modifier.height(36.dp))
        Row(
            Modifier.fillMaxWidth().height(120.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            r.hourlyShare.forEachIndexed { h, share ->
                Box(
                    Modifier
                        .weight(1f)
                        .height((110f * (share / maxShare) * grow).coerceAtLeast(3f).dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (h == peak) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.35f))
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("12 AM", "6 AM", "12 PM", "6 PM", "11 PM").forEach {
                Text(it, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun DiscoveryPage(r: RecapReport) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("New to you in ${r.year}") }
        Spacer(Modifier.height(12.dp))
        Reveal(150) {
            Row(verticalAlignment = Alignment.Bottom) {
                CountUpText(r.newSongs.toLong(), 80.sp)
                Spacer(Modifier.width(12.dp))
                Text("new songs", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 18.dp))
            }
        }
        if (r.newArtists > 0) {
            Reveal(450) {
                Row(verticalAlignment = Alignment.Bottom) {
                    CountUpText(r.newArtists.toLong(), 64.sp)
                    Spacer(Modifier.width(12.dp))
                    Text("new artists", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 14.dp))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Reveal(900) { Body("${percent(r.discoveryShare)} of the songs you played this year were brand new to you.") }
        if (r.likedSongs > 0 || r.playlistsAdded > 0) {
            Spacer(Modifier.height(20.dp))
            Reveal(1200) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (r.likedSongs > 0) StatPill(formatNumber(r.likedSongs), "liked")
                    if (r.playlistsAdded > 0) StatPill(formatNumber(r.playlistsAdded), "playlists")
                }
            }
        }
    }
}

@Composable
private fun PersonalityPage(r: RecapReport) {
    val p = r.personality
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("Your listening personality") }
        Spacer(Modifier.height(8.dp))
        Reveal(250) {
            Text(
                p.title,
                style = TextStyle(
                    brush = Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFF80DF), Color(0xFFB388FF))),
                    fontSize = 58.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 60.sp
                )
            )
        }
        Spacer(Modifier.height(16.dp))
        Reveal(600) { Text(p.tagline, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp) }
        Spacer(Modifier.height(32.dp))
        Reveal(1000) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                r.topArtists.firstOrNull()?.let { FactRow("Top artist", "${it.name} · ${percent(r.topArtistShare)}") }
                r.topGenres.firstOrNull()?.let { FactRow("Top genre", genreLabel(it.name)) }
                r.peakHour?.let { FactRow("Peak hour", hourLabel(it)) }
                FactRow("New discoveries", percent(r.discoveryShare))
            }
        }
    }
}

@Composable
private fun SummaryPage(r: RecapReport, onReplay: () -> Unit, onDownload: () -> Unit) {
    val context = LocalContext.current
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Reveal(0) {
            RecapShareCard(
                r,
                Modifier.drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
            )
        }
        if (LocalRecapInstant.current) return@Column
        Spacer(Modifier.height(20.dp))
        Reveal(400) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        if (sharing) return@Button
                        sharing = true
                        scope.launch {
                            try {
                                val bitmap = layer.toImageBitmap().asAndroidBitmap()
                                val uri = withContext(Dispatchers.IO) {
                                    val dir = java.io.File(context.cacheDir, "images").apply { mkdirs() }
                                    dir.listFiles { f -> f.name.startsWith("recap_") }?.forEach { it.delete() }
                                    val file = java.io.File(dir, "recap_${r.year}_${System.currentTimeMillis()}.png")
                                    file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                                    androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_TEXT, "My ${r.year} SuvMusic Recap #SuvMusicRecap")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share your Recap"))
                            } catch (e: Exception) {
                                android.widget.Toast.makeText(context, "Couldn't create image", android.widget.Toast.LENGTH_SHORT).show()
                            } finally {
                                sharing = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share your Recap", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onReplay) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Replay", color = Color.White)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Reveal(700) {
            OutlinedButton(onClick = onDownload, shape = RoundedCornerShape(50)) {
                Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Download video", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RecapShareCard(r: RecapReport, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1A0B2E), Color(0xFF3A0CA3), Color(0xFFF72585))))
    ) {
        Column(Modifier.fillMaxWidth().padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(
                    r.topArtists.firstOrNull()?.imageUrl ?: r.topSongs.firstOrNull()?.thumbnailUrl,
                    Modifier.size(64.dp).clip(RoundedCornerShape(14.dp))
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("SUVMUSIC RECAP", color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text("${r.year}", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Black, lineHeight = 42.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    CardHeading("Top Artists")
                    r.topArtists.take(5).forEachIndexed { i, a -> CardLine(i + 1, a.name) }
                }
                Column(Modifier.weight(1f)) {
                    CardHeading("Top Songs")
                    r.topSongs.take(5).forEachIndexed { i, s -> CardLine(i + 1, s.title) }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    CardHeading("Minutes")
                    Text(formatNumber(r.totalMinutes), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                }
                Column(Modifier.weight(1f)) {
                    CardHeading("Top Genre")
                    Text(
                        r.topGenres.firstOrNull()?.let { genreLabel(it.name) } ?: "Eclectic",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(r.personality.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CardHeading(text: String) {
    Text(text.uppercase(), color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun CardLine(rank: Int, text: String) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text("$rank", color = Color(0xFFFFD54F), fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(18.dp))
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// endregion

// region Building blocks

@Composable
internal fun RecapBackdrop(palette: List<Color>, imageUrl: String?) {
    val transition = rememberInfiniteTransition(label = "recapBlobs")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Restart),
        label = "recapBlobPhase"
    )
    Box(Modifier.fillMaxSize().background(palette[0])) {
        if (!imageUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val request = remember(imageUrl) {
                ImageRequest.Builder(context).data(imageUrl).size(96).build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.6f,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(36.dp) else Modifier)
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = maxOf(w, h) * 0.55f
            val blobs = listOf(
                Triple(palette[1], Offset(w * (0.25f + 0.15f * cos(t)), h * (0.25f + 0.08f * sin(t))), r),
                Triple(palette[2], Offset(w * (0.8f + 0.12f * sin(t * 1.3f)), h * (0.7f + 0.1f * cos(t))), r * 0.9f),
                Triple(palette[1].copy(alpha = 0.7f), Offset(w * (0.6f + 0.2f * cos(t + 2f)), h * (1.0f + 0.05f * sin(t))), r * 0.8f)
            )
            blobs.forEach { (color, center, radius) ->
                drawCircle(
                    brush = Brush.radialGradient(listOf(color.copy(alpha = color.alpha * 0.75f), Color.Transparent), center, radius),
                    radius = radius,
                    center = center
                )
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Transparent, Color.Black.copy(alpha = 0.45f)))
            )
        )
    }
}

@Composable
private fun Reveal(delayMs: Int, content: @Composable () -> Unit) {
    if (LocalRecapInstant.current) {
        content()
        return
    }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay((delayMs * SLOW).toLong())
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(900)) + slideInVertically(tween(1100, easing = FastOutSlowInEasing)) { it / 4 }
    ) {
        content()
    }
}

@Composable
private fun CountUpText(target: Long, fontSize: TextUnit) {
    val instant = LocalRecapInstant.current
    val anim = remember { Animatable(if (instant) target.toFloat() else 0f) }
    LaunchedEffect(target, instant) {
        if (instant) anim.snapTo(target.toFloat())
        else anim.animateTo(target.toFloat(), tween(2800, easing = FastOutSlowInEasing))
    }
    Text(
        formatNumber(anim.value.toLong()),
        color = Color.White,
        fontSize = fontSize,
        fontWeight = FontWeight.Black,
        lineHeight = fontSize
    )
}

/** Animates from 0 to [target] after [delayMs]; jumps straight to [target] while capturing the video. */
@Composable
private fun animatedGrow(target: Float, delayMs: Int, durationMs: Int): Float {
    val instant = LocalRecapInstant.current
    val anim = remember { Animatable(if (instant) target else 0f) }
    LaunchedEffect(target, instant) {
        if (instant) {
            anim.snapTo(target)
        } else {
            delay((delayMs * SLOW).toLong())
            anim.animateTo(target, tween((durationMs * SLOW).toInt(), easing = FastOutSlowInEasing))
        }
    }
    return anim.value
}

@Composable
private fun Label(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.85f), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Headline(text: String) {
    Text(text, color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black, lineHeight = 40.sp)
}

@Composable
private fun Body(text: String, center: Boolean = false) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.9f),
        fontSize = 18.sp,
        lineHeight = 25.sp,
        textAlign = if (center) TextAlign.Center else TextAlign.Start
    )
}

@Composable
private fun StatPill(value: String, label: String) {
    Column(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
    }
}

@Composable
private fun FactRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun GenreBar(name: String, share: Float, highlight: Boolean, delayMs: Int) {
    val grow = animatedGrow(share.coerceIn(0.04f, 1f), delayMs + 200, 900)
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(percent(share), color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.15f))
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(grow)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (highlight) Brush.horizontalGradient(listOf(Color(0xFFFF4081), Color(0xFFFFEA00)))
                        else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.45f)))
                    )
            )
        }
    }
}

@Composable
private fun RankRow(rank: Int, imageUrl: String?, title: String, subtitle: String, circle: Boolean, highlight: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$rank",
            color = if (highlight) Color(0xFFFFEA00) else Color.White,
            fontSize = if (highlight) 30.sp else 24.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.width(40.dp)
        )
        val shape = if (circle) CircleShape else RoundedCornerShape(10.dp)
        Artwork(imageUrl, Modifier.size(if (highlight) 60.dp else 50.dp).clip(shape))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = if (highlight) 19.sp else 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Artwork(url: String?, modifier: Modifier) {
    Box(modifier.background(Color.White.copy(alpha = 0.12f))) {
        if (!url.isNullOrBlank()) {
            val candidates = remember(url) { artworkCandidates(url) }
            var attempt by remember(url) { mutableIntStateOf(0) }
            AsyncImage(
                model = candidates[attempt.coerceAtMost(candidates.lastIndex)],
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                onError = { if (attempt < candidates.lastIndex) attempt++ },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Sharpest artwork first, then progressively safer fallbacks for thumbnails that have no large version. */
private fun artworkCandidates(url: String): List<String> =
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

// endregion

// region Formatting

private fun formatNumber(n: Long): String = NumberFormat.getIntegerInstance().format(n)
private fun formatNumber(n: Int): String = formatNumber(n.toLong())

private fun percent(share: Float): String = "${(share * 100).toInt().coerceIn(0, 100)}%"

private fun monthShort(index: Int): String = DateFormatSymbols.getInstance().shortMonths[index.coerceIn(0, 11)]
private fun monthLong(index: Int): String = DateFormatSymbols.getInstance().months[index.coerceIn(0, 11)]

private fun hourLabel(hour: Int): String = when {
    hour == 0 -> "12 AM"
    hour < 12 -> "$hour AM"
    hour == 12 -> "12 PM"
    else -> "${hour - 12} PM"
}

private fun genreLabel(name: String): String = when (name) {
    "r&b" -> "R&B"
    "k-pop" -> "K-Pop"
    "lo-fi" -> "Lo-Fi"
    "hip-hop" -> "Hip-Hop"
    else -> name.replaceFirstChar { it.titlecase() }
}

// endregion

internal object Palettes {
    val intro = listOf(Color(0xFF2B0A3D), Color(0xFFFF2E63), Color(0xFFFF8A00))
    val minutes = listOf(Color(0xFF0B1E4A), Color(0xFF3D5AFE), Color(0xFF00E5FF))
    val days = listOf(Color(0xFF0E2A1F), Color(0xFF00C853), Color(0xFFB2FF59))
    val first = listOf(Color(0xFF001F3F), Color(0xFF40C4FF), Color(0xFFB388FF))
    val genres = listOf(Color(0xFF2A0F3F), Color(0xFFD500F9), Color(0xFFFF4081))
    val topArtist = listOf(Color(0xFF1A1A1A), Color(0xFFFF3D00), Color(0xFFFFC400))
    val artists = listOf(Color(0xFF1B1035), Color(0xFF7C4DFF), Color(0xFF18FFFF))
    val topSong = listOf(Color(0xFF140A0A), Color(0xFFFF1744), Color(0xFFFF9100))
    val songs = listOf(Color(0xFF04232B), Color(0xFF00BFA5), Color(0xFF64FFDA))
    val album = listOf(Color(0xFF2B1B00), Color(0xFFFFAB00), Color(0xFFFF6D00))
    val months = listOf(Color(0xFF0A1931), Color(0xFF2979FF), Color(0xFFD500F9))
    val clock = listOf(Color(0xFF0D0221), Color(0xFF6200EA), Color(0xFF00B0FF))
    val discovery = listOf(Color(0xFF002B1F), Color(0xFF1DE9B6), Color(0xFFC6FF00))
    val oldFavourite = listOf(Color(0xFF2D1600), Color(0xFFFF6E40), Color(0xFFFFD740))
    val skipped = listOf(Color(0xFF1F1F1F), Color(0xFF757575), Color(0xFFFF5252))
    val personality = listOf(Color(0xFF1A0033), Color(0xFFFF00A0), Color(0xFF7C4DFF))
    val summary = listOf(Color(0xFF101010), Color(0xFFFF2E63), Color(0xFF3D5AFE))
    val banner = listOf(Color(0xFF2B0A3D), Color(0xFFFF2E63), Color(0xFF7C4DFF))
}
