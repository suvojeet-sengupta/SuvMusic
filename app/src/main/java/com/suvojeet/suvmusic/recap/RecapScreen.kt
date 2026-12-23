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
import androidx.compose.foundation.layout.aspectRatio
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.qualifier.named
import java.io.File
import java.text.DateFormatSymbols
import java.text.NumberFormat
import kotlin.math.roundToInt

class RecapViewModel(
    private val generator: RecapGenerator,
    private val youTubeRepository: YouTubeRepository,
    private val remoteAudioRepository: RemoteAudioRepository
) : ViewModel() {
    private val _report = MutableStateFlow<RecapReport?>(null)
    val report: StateFlow<RecapReport?> = _report.asStateFlow()

    init {
        viewModelScope.launch {
            val report = generator.generate(RecapSchedule.availableYear())
            _report.value = report
            if (report.topArtists.isNotEmpty()) {
                val artists = withArtistPhotos(report.topArtists)
                _report.value = _report.value?.copy(topArtists = artists)
            }
        }
    }

    /**
     * Listening history only keeps song covers, so an artist would otherwise be shown with
     * one of their album covers. Looks up each top artist's own photo, matching the name
     * exactly so a similarly named channel never stands in for them.
     */
    private suspend fun withArtistPhotos(artists: List<RecapArtist>): List<RecapArtist> =
        withContext(Dispatchers.IO) {
            artists.map { artist ->
                async {
                    val photo = runCatching {
                        val wanted = artist.name.trim()
                        val yt = youTubeRepository.searchArtists(wanted)
                            .firstOrNull { it.name.trim().equals(wanted, ignoreCase = true) }
                            ?.thumbnailUrl
                        yt ?: remoteAudioRepository.searchArtists(wanted)
                            .firstOrNull { it.name.trim().equals(wanted, ignoreCase = true) }
                            ?.thumbnailUrl
                    }.getOrNull()
                    if (photo.isNullOrBlank()) artist else artist.copy(imageUrl = photo)
                }
            }.awaitAll()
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
                headline = "Getting your Recap ready",
                body = "This only takes a few seconds."
            )
            !current.hasData -> RecapMessage(
                palette = Palettes.minutes,
                headline = "Your ${current.year} Recap isn't ready yet",
                body = "Listen to a bit more music and check back later."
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

/** The one accent colour of the page being shown. */
private val LocalAccent = compositionLocalOf { Color.White }

/** YouTube's dark surface and secondary text grey. */
private val Base = Color(0xFF0F0F0F)
private val Muted = Color(0xFFAAAAAA)
private val Hairline = Color.White.copy(alpha = 0.12f)

@Composable
private fun RecapPageContent(page: RecapPage, r: RecapReport, onReplay: () -> Unit, onDownload: () -> Unit) {
    CompositionLocalProvider(LocalAccent provides page.palette[1]) {
        when (page) {
            RecapPage.Intro -> IntroPage(r)
            RecapPage.Minutes -> MinutesPage(r)
            RecapPage.Days -> DaysPage(r)
            is RecapPage.FirstSong -> SongHeroPage(
                label = if (r.firstSongIsDiscovery) "Your first new song of ${r.year}" else "The first song of your ${r.year}",
                song = page.song,
                footer = "${plural(page.song.plays, "play")} this year"
            )
            RecapPage.Genres -> GenresPage(r)
            is RecapPage.TopArtist -> TopArtistPage(page.artist, r)
            RecapPage.Artists -> ArtistsPage(r)
            is RecapPage.TopSong -> SongHeroPage(
                label = "Your top song",
                song = page.song,
                footer = "${plural(page.song.plays, "play")} · ${plural(page.song.minutes, "minute")}"
            )
            RecapPage.Songs -> SongsPage(r)
            is RecapPage.Album -> AlbumPage(page.album)
            RecapPage.Months -> MonthsPage(r)
            RecapPage.Clock -> ClockPage(r)
            RecapPage.Discovery -> DiscoveryPage(r)
            is RecapPage.OldFavourite -> SongHeroPage(
                label = "An old favourite",
                song = page.song,
                footer = listOfNotNull(
                    page.song.firstHeardYear?.let { "First played in $it" },
                    "${plural(page.song.plays, "play")} this year"
                ).joinToString(" · ")
            )
            is RecapPage.Skipped -> SongHeroPage(
                label = "Your most skipped song",
                song = page.song,
                footer = "Skipped ${plural(page.song.skips, "time")}"
            )
            RecapPage.Personality -> PersonalityPage(r)
            RecapPage.Summary -> SummaryPage(r, onReplay, onDownload)
        }
    }
}

// endregion

// region Pages

@Composable
private fun IntroPage(r: RecapReport) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        val covers = r.topSongs.mapNotNull { it.thumbnailUrl }.distinct().take(4)
        if (covers.size >= 2) {
            Reveal(0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    covers.forEach { Artwork(it, Modifier.size(72.dp).clip(RoundedCornerShape(8.dp))) }
                }
            }
            Spacer(Modifier.height(36.dp))
        }
        Reveal(150) {
            Text("${r.year}", color = Color.White, fontSize = 112.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 112.sp, letterSpacing = (-4).sp)
        }
        Reveal(300) {
            Text("Your Recap", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold, lineHeight = 44.sp)
        }
        Spacer(Modifier.height(20.dp))
        Reveal(600) {
            Body("${plural(r.totalPlays, "play")}, ${plural(r.uniqueSongs, "song")} and ${plural(r.uniqueArtists, "artist")}. Here's how your year sounded.")
        }
        Spacer(Modifier.height(40.dp))
        Reveal(1000) { Text("Tap to continue", color = Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
    }
}

@Composable
private fun MinutesPage(r: RecapReport) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("Minutes listened") }
        Reveal(150) { CountUpText(r.totalMinutes, 96.sp) }
        val hours = r.totalMinutes / 60
        if (hours >= 1) {
            Spacer(Modifier.height(8.dp))
            Reveal(700) { Body("That's about ${plural(hours, "hour")} of music.") }
        }
        Spacer(Modifier.height(40.dp))
        Reveal(1000) {
            StatLine(
                formatNumber(r.totalPlays) to "plays",
                formatNumber(r.uniqueSongs) to "songs",
                formatNumber(r.uniqueArtists) to "artists"
            )
        }
        if (r.isEstimated) {
            Spacer(Modifier.height(28.dp))
            Reveal(1300) {
                Text("Early-year numbers are estimated from your listening history.", color = Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun DaysPage(r: RecapReport) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("Days you listened") }
        Reveal(150) { CountUpText((r.daysListened ?: 0).toLong(), 112.sp) }
        Spacer(Modifier.height(36.dp))
        r.longestStreak?.takeIf { it > 1 }?.let {
            Reveal(700) { FactRow("Longest streak", "$it days in a row") }
        }
        r.biggestDay?.let { d ->
            Reveal(900) { FactRow("Most listened day", "${monthShort(d.month)} ${d.day} · ${formatNumber(d.minutes)} min") }
        }
    }
}

@Composable
private fun GenresPage(r: RecapReport) {
    val top = r.topGenres.first()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("Your top genre") }
        Reveal(150) { BigTitle(genreLabel(top.name)) }
        if (r.topGenres.size > 1) {
            Spacer(Modifier.height(36.dp))
            r.topGenres.forEachIndexed { i, g ->
                Reveal(500 + i * 150) { GenreBar(genreLabel(g.name), g.share, i == 0, 500 + i * 150) }
                Spacer(Modifier.height(18.dp))
            }
        } else {
            Spacer(Modifier.height(12.dp))
            Reveal(500) { Body("${percent(top.share)} of everything you played.") }
        }
    }
}

@Composable
private fun TopArtistPage(artist: RecapArtist, r: RecapReport) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("Your top artist") }
        Spacer(Modifier.height(20.dp))
        Reveal(150) {
            Artwork(artist.imageUrl, Modifier.fillMaxWidth(0.72f).aspectRatio(1f).clip(CircleShape))
        }
        Spacer(Modifier.height(24.dp))
        Reveal(400) { BigTitle(artist.name, size = 40.sp) }
        Spacer(Modifier.height(6.dp))
        Reveal(600) { Body("${plural(artist.plays, "play")} · ${plural(artist.minutes, "minute")}") }
        Spacer(Modifier.height(4.dp))
        Reveal(800) {
            Text(
                "${percent(r.topArtistShare)} of all your plays · Most played: ${artist.topSongTitle}",
                color = Muted,
                fontSize = 15.sp,
                lineHeight = 21.sp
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
            Reveal(200 + i * 120) {
                RankRow(i + 1, a.imageUrl, a.name, plural(a.plays, "play"), circle = true)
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
            Reveal(200 + i * 100) {
                RankRow(i + 1, s.thumbnailUrl, s.title, "${s.artist} · ${plural(s.plays, "play")}", circle = false)
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SongHeroPage(label: String, song: RecapSong, footer: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label(label) }
        Spacer(Modifier.height(20.dp))
        Reveal(150) {
            Artwork(
                song.thumbnailUrl,
                Modifier
                    .fillMaxWidth(0.82f)
                    .aspectRatio(1f)
                    .shadow(24.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
            )
        }
        Spacer(Modifier.height(24.dp))
        Reveal(400) { BigTitle(song.title, size = 32.sp, maxLines = 2) }
        Spacer(Modifier.height(4.dp))
        Reveal(550) { Text(song.artist, color = Muted, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Spacer(Modifier.height(16.dp))
        Reveal(800) { Body(footer) }
    }
}

@Composable
private fun AlbumPage(album: RecapAlbum) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("Your top album") }
        Spacer(Modifier.height(20.dp))
        Reveal(150) {
            Artwork(
                album.thumbnailUrl,
                Modifier
                    .fillMaxWidth(0.82f)
                    .aspectRatio(1f)
                    .shadow(24.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
            )
        }
        Spacer(Modifier.height(24.dp))
        Reveal(400) { BigTitle(album.title, size = 32.sp, maxLines = 2) }
        Spacer(Modifier.height(4.dp))
        Reveal(550) { Text(album.artist, color = Muted, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Spacer(Modifier.height(16.dp))
        Reveal(800) { Body("${plural(album.plays, "play")} across the album") }
    }
}

@Composable
private fun MonthsPage(r: RecapReport) {
    val months = r.monthlyMinutes ?: return
    val top = r.topMonth ?: return
    val max = (months.maxOrNull() ?: 1L).coerceAtLeast(1L)
    val grow = animatedGrow(1f, 400, 1200)
    val accent = LocalAccent.current
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("Your biggest month") }
        Reveal(150) { BigTitle(monthLong(top)) }
        Reveal(350) { Body("${formatNumber(months[top])} minutes") }
        Spacer(Modifier.height(40.dp))
        Row(
            Modifier.fillMaxWidth().height(200.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            months.forEachIndexed { i, m ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val h = (m.toFloat() / max) * grow
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((176f * h).coerceAtLeast(3f).dp)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(if (i == top) accent else Color.White.copy(alpha = 0.22f))
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        monthShort(i).take(1),
                        color = if (i == top) Color.White else Muted,
                        fontSize = 12.sp,
                        fontWeight = if (i == top) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun ClockPage(r: RecapReport) {
    val peak = r.peakHour ?: return
    val grow = animatedGrow(1f, 500, 1100)
    val maxShare = (r.hourlyShare.maxOrNull() ?: 1f).coerceAtLeast(0.0001f)
    val accent = LocalAccent.current
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("You listened most around") }
        Reveal(150) { Text(hourLabel(peak), color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 100.sp, letterSpacing = (-3).sp) }
        Spacer(Modifier.height(8.dp))
        Reveal(400) {
            Body("${percent(r.hourlyShare.getOrElse(peak) { 0f })} of your listening happened between ${hourLabel(peak)} and ${hourLabel((peak + 1) % 24)}.")
        }
        Spacer(Modifier.height(40.dp))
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
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (h == peak) accent else Color.White.copy(alpha = 0.22f))
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("12 AM", "6 AM", "12 PM", "6 PM", "11 PM").forEach {
                Text(it, color = Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun DiscoveryPage(r: RecapReport) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("New to you in ${r.year}") }
        Spacer(Modifier.height(8.dp))
        Reveal(150) {
            Row(verticalAlignment = Alignment.Bottom) {
                CountUpText(r.newSongs.toLong(), 88.sp)
                Spacer(Modifier.width(12.dp))
                Text("songs", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 14.dp))
            }
        }
        if (r.newArtists > 0) {
            Reveal(400) {
                Row(verticalAlignment = Alignment.Bottom) {
                    CountUpText(r.newArtists.toLong(), 64.sp)
                    Spacer(Modifier.width(12.dp))
                    Text("artists", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Reveal(800) { Body("${percent(r.discoveryShare)} of the songs you played were new to you.") }
        if (r.likedSongs > 0 || r.playlistsAdded > 0) {
            Spacer(Modifier.height(36.dp))
            Reveal(1100) {
                StatLine(
                    *listOfNotNull(
                        r.likedSongs.takeIf { it > 0 }?.let { formatNumber(it) to "songs liked" },
                        r.playlistsAdded.takeIf { it > 0 }?.let { formatNumber(it) to "playlists saved" }
                    ).toTypedArray()
                )
            }
        }
    }
}

/** A plain, checkable reason for the listening type instead of a slogan. */
private fun personalityReason(r: RecapReport): String = when (r.personality) {
    RecapPersonality.DEVOTEE -> r.topArtists.firstOrNull()
        ?.let { "${percent(r.topArtistShare)} of your plays were ${it.name}." }
        ?: "Most of your plays went to one artist."
    RecapPersonality.EXPLORER -> "${percent(r.discoveryShare)} of the songs you played were new to you."
    RecapPersonality.REPLAYER -> "You played each song about ${(r.totalPlays.toFloat() / r.uniqueSongs.coerceAtLeast(1)).roundToInt()} times."
    RecapPersonality.NIGHT_OWL, RecapPersonality.EARLY_RISER ->
        r.peakHour?.let { "You listened most around ${hourLabel(it)}." } ?: r.personality.tagline
    RecapPersonality.GENRE_HOPPER -> r.topGenres.firstOrNull()
        ?.let { "No genre took more than ${percent(it.share)} of your listening." }
        ?: r.personality.tagline
    RecapPersonality.CURATOR -> "${plural(r.uniqueSongs, "song")} from ${plural(r.uniqueArtists, "artist")}, nothing dominating."
}

@Composable
private fun PersonalityPage(r: RecapReport) {
    val p = r.personality
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Reveal(0) { Label("Your listening type") }
        Reveal(150) { BigTitle(p.title) }
        Spacer(Modifier.height(10.dp))
        Reveal(450) { Body(personalityReason(r)) }
        Spacer(Modifier.height(36.dp))
        Reveal(800) {
            Column {
                r.topArtists.firstOrNull()?.let { FactRow("Top artist", it.name) }
                r.topSongs.firstOrNull()?.let { FactRow("Top song", it.title) }
                r.topGenres.firstOrNull()?.let { FactRow("Top genre", genreLabel(it.name)) }
                r.peakHour?.let { FactRow("Busiest hour", hourLabel(it)) }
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
        Spacer(Modifier.height(24.dp))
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
                    Text("Share", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onDownload,
                    shape = RoundedCornerShape(50),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save video", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Reveal(600) {
            TextButton(onClick = onReplay) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = Muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Watch again", color = Muted)
            }
        }
    }
}

@Composable
private fun RecapShareCard(r: RecapReport, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    val heroImage = r.topArtists.firstOrNull()?.imageUrl ?: r.topSongs.firstOrNull()?.thumbnailUrl
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1C1C1C))
    ) {
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.45f), Color.Transparent)))
        )
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(heroImage, Modifier.size(56.dp).clip(CircleShape))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("SuvMusic Recap", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("${r.year}", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 36.sp)
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    CardHeading("Top artists")
                    r.topArtists.take(5).forEachIndexed { i, a -> CardLine(i + 1, a.name) }
                }
                Column(Modifier.weight(1f)) {
                    CardHeading("Top songs")
                    r.topSongs.take(5).forEachIndexed { i, s -> CardLine(i + 1, s.title) }
                }
            }
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    CardHeading("Minutes")
                    Text(formatNumber(r.totalMinutes), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    CardHeading("Top genre")
                    Text(
                        r.topGenres.firstOrNull()?.let { genreLabel(it.name) } ?: "Mixed",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CardHeading(text: String) {
    Text(text, color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun CardLine(rank: Int, text: String) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text("$rank", color = Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(18.dp))
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// endregion

// region Building blocks

/**
 * YouTube-dark backdrop: the page's artwork, heavily blurred, or a single soft glow of the
 * page's accent colour — never a mix of colours.
 */
@Composable
internal fun RecapBackdrop(palette: List<Color>, imageUrl: String?) {
    val accent = palette[1]
    Box(Modifier.fillMaxSize().background(Base)) {
        if (!imageUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val request = remember(imageUrl) {
                ImageRequest.Builder(context).data(imageUrl).size(96).build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.55f,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(60.dp) else Modifier)
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.maxDimension * 0.75f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.12f), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.1f),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(size.width * 0.15f, size.height * 0.1f)
                )
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.1f), Color.Black.copy(alpha = 0.7f)))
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
        enter = fadeIn(tween(700)) + slideInVertically(tween(800, easing = FastOutSlowInEasing)) { it / 6 }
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
        else anim.animateTo(target.toFloat(), tween(1800, easing = FastOutSlowInEasing))
    }
    Text(
        formatNumber(anim.value.toLong()),
        color = Color.White,
        fontSize = fontSize,
        fontWeight = FontWeight.ExtraBold,
        lineHeight = fontSize * 1.05f,
        letterSpacing = (-0.03f * fontSize.value).sp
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
    Text(text, color = Color.White.copy(alpha = 0.75f), fontSize = 18.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun Headline(text: String) {
    Text(text, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp)
}

@Composable
private fun BigTitle(text: String, size: TextUnit = 56.sp, maxLines: Int = 2) {
    Text(
        text,
        color = Color.White,
        fontSize = size,
        fontWeight = FontWeight.ExtraBold,
        lineHeight = size * 1.08f,
        letterSpacing = (-0.02f * size.value).sp,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun Body(text: String, center: Boolean = false) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.88f),
        fontSize = 17.sp,
        lineHeight = 24.sp,
        textAlign = if (center) TextAlign.Center else TextAlign.Start
    )
}

@Composable
private fun StatLine(vararg stats: Pair<String, String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        stats.forEach { (value, label) ->
            Column {
                Text(value, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(label, color = Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun FactRow(label: String, value: String) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Muted, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(16.dp))
            Text(value, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
    }
}

@Composable
private fun GenreBar(name: String, share: Float, highlight: Boolean, delayMs: Int) {
    val grow = animatedGrow(share.coerceIn(0.02f, 1f), delayMs + 200, 900)
    val accent = LocalAccent.current
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(percent(share), color = Muted, fontSize = 15.sp)
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(grow)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (highlight) accent else Color.White.copy(alpha = 0.45f))
            )
        }
    }
}

@Composable
private fun RankRow(rank: Int, imageUrl: String?, title: String, subtitle: String, circle: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$rank",
            color = if (rank == 1) Color.White else Muted,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(32.dp)
        )
        val shape = if (circle) CircleShape else RoundedCornerShape(6.dp)
        Artwork(imageUrl, Modifier.size(56.dp).clip(shape))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Artwork(url: String?, modifier: Modifier) {
    com.suvojeet.suvmusic.ui.components.SharpArtwork(url, modifier, placeholder = Color.White.copy(alpha = 0.12f))
}

// endregion

// region Formatting

private fun formatNumber(n: Long): String = NumberFormat.getIntegerInstance().format(n)
private fun formatNumber(n: Int): String = formatNumber(n.toLong())

private fun plural(n: Long, unit: String): String = "${formatNumber(n)} ${if (n == 1L) unit else unit + "s"}"
private fun plural(n: Int, unit: String): String = plural(n.toLong(), unit)

private fun percent(share: Float): String = "${(share * 100).roundToInt().coerceIn(0, 100)}%"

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

/**
 * Each page gets one accent; index 0 is the base and index 2 a darker shade, kept so
 * callers can still read a three-colour palette.
 */
internal object Palettes {
    private fun accent(c: Long) = Color(c).let { listOf(Color(0xFF0F0F0F), it, it.copy(alpha = 0.6f)) }

    val intro = accent(0xFFFF0033)
    val minutes = accent(0xFF3D7BFF)
    val days = accent(0xFF00B884)
    val first = accent(0xFF00A3FF)
    val genres = accent(0xFFB04CFF)
    val topArtist = accent(0xFFFF6A00)
    val artists = accent(0xFF7C5CFF)
    val topSong = accent(0xFFFF0033)
    val songs = accent(0xFF00B3A1)
    val album = accent(0xFFFFB300)
    val months = accent(0xFF3D7BFF)
    val clock = accent(0xFF00C2FF)
    val discovery = accent(0xFF2BD96A)
    val oldFavourite = accent(0xFFFF8A3D)
    val skipped = accent(0xFF9E9E9E)
    val personality = accent(0xFFFF3D8B)
    val summary = accent(0xFFFF0033)
    val banner = accent(0xFFFF0033)
}
