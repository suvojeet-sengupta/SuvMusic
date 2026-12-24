package com.suvojeet.suvmusic.ui.screens


import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koin.compose.viewmodel.koinViewModel
import coil3.compose.AsyncImage
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.ui.components.DominantColors
import com.suvojeet.suvmusic.ui.components.rememberDominantColors
import com.suvojeet.suvmusic.ui.viewmodel.DownloadItem
import com.suvojeet.suvmusic.ui.viewmodel.DownloadsViewModel
import com.suvojeet.suvmusic.ui.viewmodel.SongStatus

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect

@Composable
fun DownloadsScreen(
    onBackClick: () -> Unit,
    onSongClick: (List<Song>, Int) -> Unit,
    onPlayAll: (List<Song>) -> Unit = {},
    onShufflePlay: (List<Song>) -> Unit = {},
    viewModel: DownloadsViewModel = koinViewModel()
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val downloadedSongs by viewModel.downloadedSongs.collectAsStateWithLifecycle()
    val downloadedVideos by viewModel.downloadedVideos.collectAsStateWithLifecycle()
    val downloadItems by viewModel.downloadItems.collectAsStateWithLifecycle()
    val isSelectionMode by viewModel.isSelectionMode.collectAsStateWithLifecycle()
    val selectedSongIds by viewModel.selectedSongIds.collectAsStateWithLifecycle()
    val pendingIntent by viewModel.pendingIntent.collectAsStateWithLifecycle()
    
    // Launcher for Scoped Storage permission requests (Android 10+)
    val intentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            // Permission granted, refresh or retry delete
            viewModel.refreshDownloads()
        }
        viewModel.consumePendingIntent()
    }

    LaunchedEffect(pendingIntent) {
        pendingIntent?.let { intent ->
            try {
                intentSenderLauncher.launch(
                    IntentSenderRequest.Builder(intent).build()
                )
            } catch (e: Exception) {
                e.printStackTrace()
                viewModel.consumePendingIntent()
            }
        }
    }
    
    var showMenu by remember { mutableStateOf(false) }
    // 0 = Songs, 1 = Videos
    var selectedTab by remember { mutableStateOf(0) }

    // Navigation state for collections
    var openedCollection by remember { mutableStateOf<DownloadItem.CollectionItem?>(null) }
    
    // Predictive Back states
    var predictiveBackScale by remember { mutableFloatStateOf(1f) }
    var predictiveBackAlpha by remember { mutableFloatStateOf(1f) }

    PredictiveBackHandler(enabled = openedCollection != null) { backEvent ->
        try {
            backEvent.collect { event ->
                predictiveBackScale = 1f - (event.progress * 0.05f)
                predictiveBackAlpha = 1f - (event.progress * 0.1f)
            }
            openedCollection = null
            predictiveBackScale = 1f
            predictiveBackAlpha = 1f
        } catch (e: Exception) {
            predictiveBackScale = 1f
            predictiveBackAlpha = 1f
        }
    }

    // Theme detection - match PlayerScreen approach
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val backgroundColor = if (isDarkTheme) Color.Black else Color.White

    // Extract dominant colors from first song's artwork
    val firstSongThumbnail = downloadedSongs.firstOrNull()?.thumbnailUrl
    val dominantColors = rememberDominantColors(
        imageUrl = firstSongThumbnail,
        isDarkTheme = isDarkTheme
    )

    // Delete confirmation dialog state
    var showDeleteDialog by remember { mutableStateOf(false) }
    var pendingDeleteSong by remember { mutableStateOf<Song?>(null) }
    
    // Logic to handle deleting from main list
    fun deleteSong(song: Song) {
         pendingDeleteSong = song
         showDeleteDialog = true
    }

    // If a collection is opened, show detail view
    if (openedCollection != null) {
        // Find the most recent version of this collection from the flow to show live progress
        val currentCollection = downloadItems.filterIsInstance<DownloadItem.CollectionItem>()
            .find { it.id == openedCollection!!.id } ?: openedCollection!!

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = predictiveBackScale
                    scaleY = predictiveBackScale
                    alpha = predictiveBackAlpha
                }
        ) {
            DownloadedCollectionDetail(
                collection = currentCollection,
                onBackClick = { openedCollection = null },
                onSongClick = onSongClick,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
                onDeleteSong = { song -> 
                     viewModel.deleteDownload(song.id)
                },
                onRetrySong = { song -> viewModel.retryDownload(song.id) },
                dominantColors = dominantColors,
                isDarkTheme = isDarkTheme
            )
        }
        return
    }

    // Main Screen Content
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 100 }
    }

    // Calculate total duration
    val totalDuration = downloadedSongs.sumOf { it.duration }
    val durationText = formatDuration(totalDuration)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        // Dynamic gradient background - like PlayerScreen
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            dominantColors.secondary,
                            dominantColors.primary,
                            backgroundColor
                        ),
                        startY = 0f,
                        endY = 1200f
                    )
                )
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 140.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Header section (Same as before)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    // Top bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSelectionMode) {
                            IconButton(onClick = { viewModel.clearSelection() }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = dominantColors.onBackground
                                )
                            }
                            
                            Text(
                                text = "${selectedSongIds.size} Selected",
                                style = MaterialTheme.typography.titleMedium,
                                color = dominantColors.onBackground,
                                fontWeight = FontWeight.SemiBold
                            )
                            
                            Row {
                                IconButton(onClick = { viewModel.selectAll() }) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Select All",
                                        tint = dominantColors.onBackground
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteSelected() }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete Selected",
                                        tint = dominantColors.onBackground
                                    )
                                }
                            }
                        } else {
                            IconButton(onClick = onBackClick) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = dominantColors.onBackground
                                )
                            }
                            
                            Text(
                                text = "DOWNLOADS",
                                style = MaterialTheme.typography.labelMedium,
                                color = dominantColors.onBackground.copy(alpha = 0.7f),
                                letterSpacing = 2.sp
                            )
                            
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "Menu",
                                        tint = dominantColors.onBackground
                                    )
                                }
                                
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false },
                                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Delete All", color = MaterialTheme.colorScheme.onSurface) },
                                        onClick = { 
                                            showMenu = false
                                            viewModel.deleteAll() 
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Collage or single artwork
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        if (downloadedSongs.size >= 4) {
                            // 2x2 Collage Grid
                            CollageArtwork(
                                songs = downloadedSongs.take(4),
                                dominantColors = dominantColors
                            )
                        } else if (downloadedSongs.isNotEmpty()) {
                            // Single artwork
                            SingleArtwork(
                                song = downloadedSongs.first(),
                                dominantColors = dominantColors
                            )
                        } else {
                            // Empty state icon
                            EmptyArtworkPlaceholder(dominantColors = dominantColors)
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Title
                    Text(
                        text = "Downloaded",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = dominantColors.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Song count and duration
                    Text(
                        text = "${downloadedSongs.size} song${if (downloadedSongs.size != 1) "s" else ""} • $durationText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = dominantColors.onBackground.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Play and Shuffle buttons
                    if (downloadedSongs.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { onPlayAll(downloadedSongs) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .shadow(
                                        elevation = 8.dp,
                                        shape = RoundedCornerShape(26.dp),
                                        spotColor = dominantColors.accent.copy(alpha = 0.3f)
                                    ),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = dominantColors.accent,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Play", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            }

                            Button(
                                onClick = { onShufflePlay(downloadedSongs) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isDarkTheme) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.08f),
                                    contentColor = dominantColors.onBackground
                                ),
                                shape = RoundedCornerShape(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shuffle,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Shuffle", fontWeight = FontWeight.Medium, fontSize = 15.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Memoize tab counts so we don't re-filter the list on every recomposition.
                    val songsCount = remember(downloadedSongs) { downloadedSongs.count { !it.isVideo } }
                    val videosCount = downloadedVideos.size

                    // Songs / Videos tab strip
                    SecondaryTabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Color.Transparent,
                        contentColor = dominantColors.accent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = {
                                Text(
                                    text = "Songs ($songsCount)",
                                    fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = {
                                Text(
                                    text = "Videos ($videosCount)",
                                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.VideoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            // Songs tab content
            if (selectedTab == 0) {
                // List of Download Items (Collections + Singles). Collections share the list
                // with singles, so the track number and the queue built on tap both have to
                // come from the singles alone — using the mixed list's position numbered the
                // first song after the collection cards and queued songs that aren't shown.
                val audioItems = downloadItems.filter { item ->
                    when (item) {
                        is DownloadItem.SongItem -> !item.song.isVideo
                        is DownloadItem.CollectionItem -> true
                    }
                }
                val visibleSingles = audioItems.filterIsInstance<DownloadItem.SongItem>().map { it.song }
                val downloadedIds = downloadedSongs.mapTo(HashSet()) { it.id }
                val playableSingles = visibleSingles.filter { single -> single.id in downloadedIds }
                val visibleIndexById = HashMap<String, Int>(visibleSingles.size).apply {
                    visibleSingles.forEachIndexed { i, song -> putIfAbsent(song.id, i) }
                }
                itemsIndexed(audioItems, key = { _, item ->
                    when (item) {
                        is DownloadItem.SongItem -> "song_${item.song.id}"
                        is DownloadItem.CollectionItem -> "col_${item.id}"
                    }
                }) { _, item ->
                    when (item) {
                        is DownloadItem.CollectionItem -> {
                            DownloadedCollectionCard(
                                collection = item,
                                onClick = { openedCollection = item },
                                dominantColors = dominantColors,
                                isDarkTheme = isDarkTheme
                            )
                        }
                        is DownloadItem.SongItem -> {
                            DownloadedSongCard(
                                song = item.song,
                                index = (visibleIndexById[item.song.id] ?: -1) + 1,
                                isDownloading = item.isDownloading,
                                progress = item.progress,
                                failureReason = item.failureReason,
                                onRetryClick = { viewModel.retryDownload(item.song.id) },
                                onClick = {
                                    if (isSelectionMode) {
                                        viewModel.toggleSelection(item.song.id)
                                    } else {
                                        val realIndex = playableSingles.indexOfFirst { it.id == item.song.id }
                                        if (realIndex != -1) {
                                            onSongClick(playableSingles, realIndex)
                                        }
                                    }
                                },
                                onLongClick = { viewModel.toggleSelection(item.song.id) },
                                onDeleteClick = { deleteSong(item.song) },
                                isSelectionMode = isSelectionMode,
                                isSelected = selectedSongIds.contains(item.song.id),
                                onSelectionChange = { viewModel.toggleSelection(item.song.id) },
                                dominantColors = dominantColors,
                                isDarkTheme = isDarkTheme
                            )
                        }
                    }
                }
            }

            // Videos tab content
            if (selectedTab == 1) {
                if (downloadedVideos.isEmpty()) {
                    item {
                        Column(
                            modifier = androidx.compose.ui.Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoLibrary,
                                contentDescription = null,
                                tint = dominantColors.onBackground.copy(alpha = 0.3f),
                                modifier = androidx.compose.ui.Modifier.size(64.dp)
                            )
                            Spacer(modifier = androidx.compose.ui.Modifier.height(16.dp))
                            Text(
                                text = "No downloaded videos yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = dominantColors.onBackground.copy(alpha = 0.6f)
                            )
                            Text(
                                text = "Download a video from the fullscreen player",
                                style = MaterialTheme.typography.bodySmall,
                                color = dominantColors.onBackground.copy(alpha = 0.4f),
                                textAlign = TextAlign.Center,
                                modifier = androidx.compose.ui.Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(downloadedVideos, key = { index, video -> "download_${index}_${video.id}" }) { index, video ->
                        VideoDownloadCard(
                            video = video,
                            index = index + 1,
                            onClick = {
                                video.localUri?.let { uriString ->
                                    try {
                                        val uri = android.net.Uri.parse(uriString)
                                        val mimeType = context.contentResolver.getType(uri)
                                            ?: if (uriString.substringBefore('?').endsWith(".webm", ignoreCase = true)) {
                                                "video/webm"
                                            } else {
                                                "video/mp4"
                                            }
                                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, mimeType)
                                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        // No app to play video - ignore
                                    }
                                }
                            },
                            onDeleteClick = { viewModel.deleteDownload(video.id) },
                            dominantColors = dominantColors,
                            isDarkTheme = isDarkTheme
                        )
                    }
                }
            }


            // Empty state handling
            if (downloadItems.isEmpty()) {
                 item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DownloadDone,
                            contentDescription = null,
                            tint = dominantColors.onBackground.copy(alpha = 0.4f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.suvojeet.suvmusic.R.string.msg_no_downloads),
                            style = MaterialTheme.typography.titleMedium,
                            color = dominantColors.onBackground.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.suvojeet.suvmusic.R.string.msg_downloads_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = dominantColors.onBackground.copy(alpha = 0.5f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Collapsing header bar
        AnimatedVisibility(
            visible = isScrolled,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                dominantColors.primary,
                                dominantColors.primary.copy(alpha = 0.95f)
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = dominantColors.onBackground
                        )
                    }

                    Text(
                        text = "Downloaded",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = dominantColors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }

    // Delete confirmation dialog
    if (showDeleteDialog && pendingDeleteSong != null) {
        AlertDialog(
            onDismissRequest = {
                showDeleteDialog = false
                pendingDeleteSong = null
            },
            title = { Text("Delete Download?", fontWeight = FontWeight.SemiBold) },
            text = { Text("\"${pendingDeleteSong?.title}\" will be removed from your device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteSong?.let { viewModel.deleteDownload(it.id) }
                        showDeleteDialog = false
                        pendingDeleteSong = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        pendingDeleteSong = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * 2x2 Collage artwork grid
 */
@Composable
private fun CollageArtwork(
    songs: List<Song>,
    dominantColors: DominantColors
) {
    Box(
        modifier = Modifier
            .size(200.dp)
            .shadow(
                elevation = 24.dp,
                shape = RoundedCornerShape(20.dp),
                spotColor = dominantColors.primary.copy(alpha = 0.5f)
            )
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column {
            Row(modifier = Modifier.weight(1f)) {
                songs.getOrNull(0)?.let { song ->
                    ArtworkTile(song = song, modifier = Modifier.weight(1f))
                }
                songs.getOrNull(1)?.let { song ->
                    ArtworkTile(song = song, modifier = Modifier.weight(1f))
                }
            }
            Row(modifier = Modifier.weight(1f)) {
                songs.getOrNull(2)?.let { song ->
                    ArtworkTile(song = song, modifier = Modifier.weight(1f))
                }
                songs.getOrNull(3)?.let { song ->
                    ArtworkTile(song = song, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ArtworkTile(song: Song, modifier: Modifier = Modifier) {
    Box(modifier = modifier.aspectRatio(1f)) {
        val thumbnailUrl = song.thumbnailUrl
        if (thumbnailUrl != null) {
            val imageModel = if (thumbnailUrl.startsWith("file://")) {
                android.net.Uri.parse(thumbnailUrl)
            } else if (thumbnailUrl.startsWith("/")) {
                java.io.File(thumbnailUrl)
            } else {
                thumbnailUrl
            }
            AsyncImage(
                model = imageModel,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

/**
 * Single artwork display
 */
@Composable
private fun SingleArtwork(
    song: Song,
    dominantColors: DominantColors
) {
    Box(
        modifier = Modifier
            .size(200.dp)
            .shadow(
                elevation = 24.dp,
                shape = RoundedCornerShape(20.dp),
                spotColor = dominantColors.primary.copy(alpha = 0.5f)
            )
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val thumbnailUrl = song.thumbnailUrl
        if (thumbnailUrl != null) {
            val imageModel = if (thumbnailUrl.startsWith("file://")) {
                android.net.Uri.parse(thumbnailUrl)
            } else if (thumbnailUrl.startsWith("/")) {
                java.io.File(thumbnailUrl)
            } else {
                thumbnailUrl
            }
            AsyncImage(
                model = imageModel,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(80.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Empty state artwork placeholder
 */
@Composable
private fun EmptyArtworkPlaceholder(dominantColors: DominantColors) {
    Box(
        modifier = Modifier
            .size(200.dp)
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(20.dp),
                spotColor = dominantColors.accent.copy(alpha = 0.3f)
            )
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        dominantColors.accent.copy(alpha = 0.3f),
                        dominantColors.primary.copy(alpha = 0.5f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.DownloadDone,
            contentDescription = null,
            tint = dominantColors.onBackground.copy(alpha = 0.5f),
            modifier = Modifier.size(80.dp)
        )
    }
}

/**
 * Glassmorphism song card
 */
@Composable
private fun DownloadedSongCard(
    song: Song,
    index: Int,
    isDownloading: Boolean = false,
    progress: Float = 1.0f,
    failureReason: String? = null,
    onRetryClick: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onDeleteClick: () -> Unit,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onSelectionChange: (Boolean) -> Unit = {},
    dominantColors: DominantColors,
    isDarkTheme: Boolean
) {
    val cardBackground = when {
        isSelected -> dominantColors.primary.copy(alpha = 0.2f)
        isDarkTheme -> Color.White.copy(alpha = 0.08f)
        else -> Color.Black.copy(alpha = 0.04f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(cardBackground)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = onSelectionChange,
                    colors = CheckboxDefaults.colors(
                        checkedColor = dominantColors.accent,
                        uncheckedColor = dominantColors.onBackground.copy(alpha = 0.6f)
                    )
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else {
                // Index number with accent styling
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(dominantColors.accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = index.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = dominantColors.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
            }

            // Thumbnail with shadow
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .shadow(
                        elevation = 4.dp,
                        shape = RoundedCornerShape(8.dp),
                        spotColor = dominantColors.primary.copy(alpha = 0.3f)
                    )
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                val thumbnailUrl = song.thumbnailUrl
                if (thumbnailUrl != null) {
                    val imageModel = if (thumbnailUrl.startsWith("file://")) {
                        android.net.Uri.parse(thumbnailUrl)
                    } else if (thumbnailUrl.startsWith("/")) {
                        java.io.File(thumbnailUrl)
                    } else {
                        thumbnailUrl
                    }
                    AsyncImage(
                        model = imageModel,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                if (isDownloading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.4f)),
                        contentAlignment = Alignment.Center
                    ) {
                        LoadingIndicator(
                            modifier = Modifier.size(24.dp),
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Song info
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = dominantColors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isDownloading) {
                        Text(
                            text = "Downloading... ${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = dominantColors.accent,
                            maxLines = 1
                        )
                    } else if (failureReason != null) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = failureReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = dominantColors.accent,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = song.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = dominantColors.onBackground.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Delete button
            if (failureReason != null && !isSelectionMode && !isDownloading) {
                IconButton(onClick = onRetryClick) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Retry download",
                        tint = dominantColors.accent
                    )
                }
            } else if (!isSelectionMode && !isDownloading) {
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = dominantColors.onBackground.copy(alpha = 0.6f)
                    )
                }
            } else if (isDownloading) {
                 IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel",
                        tint = dominantColors.onBackground.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadedCollectionCard(
    collection: DownloadItem.CollectionItem,
    onClick: () -> Unit,
    dominantColors: DominantColors,
    isDarkTheme: Boolean
) {
    val cardBackground = if (isDarkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(cardBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Folder Icon / Thumbnail
        Box(
            modifier = Modifier
                .size(52.dp)
                .shadow(
                    elevation = 4.dp,
                    shape = RoundedCornerShape(8.dp),
                    spotColor = dominantColors.primary.copy(alpha = 0.3f)
                )
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (collection.thumbnailUrl != null) {
                AsyncImage(
                    model = collection.thumbnailUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                 Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = collection.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = dominantColors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            
            val isDownloading = collection.songs.any { it.isDownloading }
            val downloadedCount = collection.songs.count { !it.isDownloading && it.progress >= 1.0f }
            val totalCount = collection.songs.size
            
            Text(
                text = if (isDownloading) "Downloading $downloadedCount / $totalCount" else "$totalCount songs",
                style = MaterialTheme.typography.bodySmall,
                color = if (isDownloading) dominantColors.accent else dominantColors.onBackground.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
            contentDescription = null,
            tint = dominantColors.onBackground.copy(alpha = 0.4f),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun DownloadedCollectionDetail(
    collection: DownloadItem.CollectionItem,
    onBackClick: () -> Unit,
    onSongClick: (List<Song>, Int) -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShufflePlay: (List<Song>) -> Unit,
    onDeleteSong: (Song) -> Unit,
    onRetrySong: (Song) -> Unit = {},
    dominantColors: DominantColors,
    isDarkTheme: Boolean
) {
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 100 }
    }
    
    // Calculate duration
    val totalDuration = collection.songs.sumOf { it.song.duration }
    val durationText = formatDuration(totalDuration)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 80.dp, bottom = 120.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Header
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(180.dp)
                            .shadow(16.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                         if (collection.thumbnailUrl != null) {
                            AsyncImage(
                                model = collection.thumbnailUrl,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize().padding(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Text(
                        text = collection.title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = dominantColors.onBackground,
                        textAlign = TextAlign.Center
                    )
                    
                    Text(
                        text = "${collection.songs.size} songs • $durationText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = dominantColors.onBackground.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                     Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { onPlayAll(collection.songs.map { it.song }) },
                            modifier = Modifier.weight(1f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = dominantColors.accent),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Play")
                        }
                        
                         Button(
                            onClick = { onShufflePlay(collection.songs.map { it.song }) },
                            modifier = Modifier.weight(1f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDarkTheme) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.1f),
                                contentColor = dominantColors.onBackground
                            ),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Icon(Icons.Default.Shuffle, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Shuffle")
                        }
                    }
                }
            }
            
            itemsIndexed(collection.songs) { index, songStatus ->
                DownloadedSongCard(
                    song = songStatus.song,
                    index = index + 1,
                    isDownloading = songStatus.isDownloading,
                    progress = songStatus.progress,
                    failureReason = songStatus.failureReason,
                    onRetryClick = { onRetrySong(songStatus.song) },
                    onClick = { onSongClick(collection.songs.map { it.song }, index) },
                    onDeleteClick = { onDeleteSong(songStatus.song) },
                    isSelectionMode = false,
                    dominantColors = dominantColors,
                    isDarkTheme = isDarkTheme
                )
            }
        }
        
        // Sticky Top Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
                .background(
                    if (isScrolled) dominantColors.primary.copy(alpha = 0.95f) else Color.Transparent
                )
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = dominantColors.onBackground
                )
            }
            
            AnimatedVisibility(
                visible = isScrolled,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.padding(start = 56.dp)
            ) {
                 Text(
                    text = collection.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = dominantColors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0) return "0 min"
    val totalSeconds = durationMs / 1000
    val minutes = (totalSeconds / 60).toInt()
    val seconds = (totalSeconds % 60).toInt()

    return if (minutes >= 60) {
        val hours = minutes / 60
        val remainingMinutes = minutes % 60
        "$hours hr $remainingMinutes min"
    } else {
        "$minutes min $seconds sec"
    }
}

@Composable
private fun VideoDownloadCard(
    video: com.suvojeet.suvmusic.core.model.Song,
    index: Int,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
    dominantColors: DominantColors,
    isDarkTheme: Boolean
) {
    val cardBg = if (isDarkTheme) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.04f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Thumbnail with video badge overlay
        Box(modifier = Modifier.size(56.dp)) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            // Video badge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "MP4",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    fontSize = 8.sp
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = dominantColors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = video.artist,
                style = MaterialTheme.typography.bodySmall,
                color = dominantColors.onBackground.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Play indicator
        Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = "Play Video",
            tint = dominantColors.accent.copy(alpha = 0.8f),
            modifier = Modifier
                .size(20.dp)
                .padding(end = 4.dp)
        )

        IconButton(onClick = onDeleteClick, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Delete",
                tint = dominantColors.onBackground.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
