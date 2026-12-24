package com.suvojeet.suvmusic.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koin.compose.viewmodel.koinViewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.platform.LocalContext
import com.suvojeet.suvmusic.core.model.Album
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.ui.components.BounceButton
import com.suvojeet.suvmusic.ui.components.PremiumLoadingScreen
import com.suvojeet.suvmusic.ui.theme.PillShape
import com.suvojeet.suvmusic.ui.theme.SquircleShape
import com.suvojeet.suvmusic.ui.viewmodel.AlbumViewModel
import com.suvojeet.suvmusic.util.ImageUtils
import com.suvojeet.suvmusic.util.dpadFocusable
import androidx.compose.ui.platform.LocalHapticFeedback
import com.suvojeet.suvmusic.ui.components.ReorderableSongRow

@Composable
fun AlbumScreen(
    onBackClick: () -> Unit,
    onSongClick: (List<Song>, Int) -> Unit,
    onPlayAll: (List<Song>) -> Unit = {},
    onShufflePlay: (List<Song>) -> Unit = {},
    currentSong: Song? = null,
    viewModel: AlbumViewModel = koinViewModel(),
    playlistViewModel: com.suvojeet.suvmusic.ui.viewmodel.PlaylistManagementViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val batchProgress by viewModel.batchProgress.collectAsState()
    val album = uiState.album
    val albumSongKeys = remember(album?.songs) {
        val seen = HashMap<String, Int>()
        album?.songs.orEmpty().map { song ->
            val occ = seen.getOrDefault(song.id, 0)
            seen[song.id] = occ + 1
            "album_song_${song.id}#$occ"
        }
    }
    val focusedSongId = viewModel.selectedSongId ?: currentSong?.id
    val haptic = LocalHapticFeedback.current

    // Check if we are in dark theme based on background luminance
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // Define colors based on theme
    val backgroundColor = if (isDarkTheme) Color(0xFF0D0D0D) else Color.White
    val contentColor = if (isDarkTheme) Color.White else Color.Black
    val secondaryContentColor = if (isDarkTheme) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.7f)

    // Track scroll position for collapsing header
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 100 }
    }

    // Scroll Direction Tracking for Hiding TopBar
    var isScrollingDown by remember { androidx.compose.runtime.mutableStateOf(false) }
    var previousIndex by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var previousScrollOffset by remember { androidx.compose.runtime.mutableIntStateOf(0) }

    androidx.compose.runtime.LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow { 
            Pair(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) 
        }.collect { (currentIndex, currentOffset) ->
            if (currentIndex > previousIndex) {
                isScrollingDown = true
            } else if (currentIndex < previousIndex) {
                isScrollingDown = false
            } else {
                if (currentOffset > previousScrollOffset + 10) {
                    isScrollingDown = true
                } else if (currentOffset < previousScrollOffset - 10) {
                    isScrollingDown = false
                }
            }
            previousIndex = currentIndex
            previousScrollOffset = currentOffset
        }
    }
    
    // When an album is opened, bring the active track into view. The same effect
    // also follows track changes while the user remains on this album.
    LaunchedEffect(album?.id, focusedSongId, album?.songs?.size) {
        val currentIndex = album?.songs?.indexOfFirst { it.id == focusedSongId } ?: -1
        if (currentIndex >= 0) {
            listState.scrollToItem(currentIndex + 1) // item 0 is the album header
        }
    }

    // Always shown, as on the playlist screen: hidden, the list ran under the status bar.
    val isTopBarVisible = true
    
    // Dialog/Menu states
    var showMenu by remember { androidx.compose.runtime.mutableStateOf(false) }
    var showSongMenu by remember { androidx.compose.runtime.mutableStateOf(false) }
    var selectedSong: Song? by remember { androidx.compose.runtime.mutableStateOf(null) }
    
    val context = androidx.compose.ui.platform.LocalContext.current
    
    val shareAlbum: (Album) -> Unit = { albumToShare ->
        val shareText = "Check out this album: ${albumToShare.title} by ${albumToShare.artist}\n\nhttps://music.youtube.com/playlist?list=${albumToShare.id}"
        val sendIntent = android.content.Intent().apply {
            action = android.content.Intent.ACTION_SEND
            putExtra(android.content.Intent.EXTRA_TEXT, shareText)
            type = "text/plain"
        }
        val shareIntent = android.content.Intent.createChooser(sendIntent, "Share Album")
        androidx.core.content.ContextCompat.startActivity(context, shareIntent, null)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        // Blurred background image - Full screen like Apple Music
        if (album?.thumbnailUrl != null) {
            val ctx = LocalContext.current
            val blurredHighRes = remember(album.thumbnailUrl) {
                ImageUtils.getHighResThumbnailUrl(album.thumbnailUrl, size = 720) ?: album.thumbnailUrl
            }
            AsyncImage(
                model = ImageRequest.Builder(ctx)
                    .data(blurredHighRes)
                    .crossfade(true)
                    .size(720)
                    .build(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(100.dp),
                contentScale = ContentScale.Crop,
                alpha = if (isDarkTheme) 0.4f else 0.3f
            )
        }
        
        // Gradient overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = if (isDarkTheme) {
                            listOf(
                                Color.Transparent,
                                Color(0xFF0D0D0D).copy(alpha = 0.8f),
                                Color(0xFF0D0D0D)
                            )
                        } else {
                            listOf(
                                Color.White.copy(alpha = 0.3f),
                                Color.White.copy(alpha = 0.8f),
                                Color.White
                            )
                        }
                    )
                )
        )
        
        when {
            uiState.isLoading -> {
                PremiumLoadingScreen(
                    thumbnailUrl = album?.thumbnailUrl,
                    onBackClick = onBackClick
                )
            }
            uiState.error != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = secondaryContentColor,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = uiState.error ?: "Could not load album",
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { viewModel.retry() },
                        shape = PillShape
                    ) {
                        Text("Retry")
                    }
                    TextButton(
                        onClick = onBackClick,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text("Go Back", color = secondaryContentColor)
                    }
                }
            }
            album != null -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 60.dp, bottom = 100.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Album Header
                    item {
                        AlbumHeader(
                            album = album,
                            batchProgress = batchProgress,
                            isSaved = uiState.isSaved,
                            onPlayAll = { onPlayAll(album.songs) },
                            onShufflePlay = { onShufflePlay(album.songs) },
                            onToggleSave = { viewModel.toggleSaveToLibrary() },
                            onDownload = { viewModel.downloadAlbum(album) },
                            onShare = { shareAlbum(album) },
                            onMoreClick = { showMenu = true },
                            contentColor = contentColor,
                            secondaryContentColor = secondaryContentColor,
                            isDarkTheme = isDarkTheme
                        )
                    }
                    
                    // Song List
                    itemsIndexed(album.songs, key = { index, song -> albumSongKeys.getOrNull(index) ?: "album_song_${index}_${song.id}" }) { index, song ->
                        val isSelected = uiState.selectedSongIds.contains(song.id)
                        ReorderableSongRow(
                            song = song,
                            index = index,
                            totalSongs = album.songs.size,
                            isSelected = isSelected,
                            isCurrentlyPlaying = song.id == currentSong?.id,
                            isSelectionMode = uiState.isSelectionMode,
                            // Album track order is fixed; reordering here was never saved.
                            onReorder = null,
                            trackNumber = index + 1,
                            onClick = { 
                                if (uiState.isSelectionMode) {
                                    viewModel.toggleSongSelection(song)
                                } else {
                                    onSongClick(album.songs, index) 
                                }
                            },
                            onLongClick = {
                                if (!uiState.isSelectionMode) {
                                    viewModel.toggleSongSelection(song)
                                }
                            },
                            onMoreClick = { 
                                selectedSong = song
                                showSongMenu = true
                            },
                            titleColor = contentColor,
                            subtitleColor = secondaryContentColor
                        )
                    }
                }
                
                // Top Bar (Fixed at top)
                androidx.compose.animation.AnimatedVisibility(
                    visible = isTopBarVisible,
                    enter = androidx.compose.animation.slideInVertically(initialOffsetY = { -it }),
                    exit = androidx.compose.animation.slideOutVertically(targetOffsetY = { -it })
                ) {
                    if (uiState.isSelectionMode) {
                        SelectionTopBar(
                            selectedCount = uiState.selectedSongIds.size,
                            onCloseClick = { viewModel.clearSelection() },
                            onDeleteClick = { /* Not applicable for album */ },
                            onPlayNextClick = { viewModel.playNextSelectedSongs() },
                            onAddToQueueClick = { viewModel.addToQueueSelectedSongs() },
                            onAddToPlaylistClick = { 
                                val selectedSongs = album.songs.filter { it.id in uiState.selectedSongIds }
                                playlistViewModel.showAddToPlaylistSheet(selectedSongs)
                            },
                            onMoveToTopClick = { /* Not applicable for album */ },
                            contentColor = contentColor,
                            isDarkTheme = isDarkTheme
                        )
                    } else {
                        AlbumTopBar(
                            title = album.title,
                            isScrolled = isScrolled,
                            onBackClick = onBackClick,
                            isDarkTheme = isDarkTheme,
                            contentColor = contentColor
                        )
                    }
                }
                
                // Media Menu Bottom Sheet
                if (showMenu) {
                    com.suvojeet.suvmusic.ui.components.MediaMenuBottomSheet(
                        isVisible = showMenu,
                        onDismiss = { showMenu = false },
                        title = album.title,
                        subtitle = com.suvojeet.suvmusic.util.TimeUtil.songCount(album.songs.size),
                        thumbnailUrl = album.thumbnailUrl,
                        onShuffle = { onShufflePlay(album.songs) },
                        onStartRadio = { onShufflePlay(album.songs) },
                        onPlayNext = { viewModel.playNext(album.songs) },
                        onAddToQueue = { viewModel.addToQueue(album.songs) },
                        // The whole album, not just its first track.
                        onAddToPlaylist = { playlistViewModel.showAddToPlaylistSheet(album.songs) },
                        onDownload = { viewModel.downloadAlbum(album) },
                        onShare = { shareAlbum(album) }
                    )
                }
                
                // Song Menu Bottom Sheet
                selectedSong?.let { song ->
                    if (showSongMenu) {
                        com.suvojeet.suvmusic.ui.components.SongMenuBottomSheet(
                            isVisible = showSongMenu,
                            onDismiss = { showSongMenu = false },
                            song = song,
                            isCurrentlyPlaying = song.id == currentSong?.id,
                            onPlayNext = { viewModel.playNext(listOf(song)) },
                            onAddToQueue = { viewModel.addToQueue(listOf(song)) },
                            onAddToPlaylist = { playlistViewModel.showAddToPlaylistSheet(song) },
                            onDownload = { viewModel.downloadSong(song) },
                            onShare = { 
                                val shareText = "Check out this song: ${song.title} by ${song.artist}\n\nhttps://music.youtube.com/watch?v=${song.id}"
                                val sendIntent = android.content.Intent().apply {
                                    action = android.content.Intent.ACTION_SEND
                                    putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                    type = "text/plain"
                                }
                                val shareIntent = android.content.Intent.createChooser(sendIntent, "Share Song")
                                context.startActivity(shareIntent)
                            }
                        )
                    }
                }

                // Global Add to Playlist Sheet
                val playlistMgmtState by playlistViewModel.uiState.collectAsState()
                if (playlistMgmtState.showAddToPlaylistSheet && playlistMgmtState.selectedSongs.isNotEmpty()) {
                    com.suvojeet.suvmusic.ui.components.AddToPlaylistSheet(
                        songs = playlistMgmtState.selectedSongs,
                        isVisible = true,
                        playlists = playlistMgmtState.userPlaylists,
                        isLoading = playlistMgmtState.isLoadingPlaylists || playlistMgmtState.isAddingSong,
                        onDismiss = { playlistViewModel.hideAddToPlaylistSheet() },
                        onAddToPlaylist = { playlistId -> playlistViewModel.addSongsToPlaylist(playlistId) },
                        onCreateNewPlaylist = { playlistViewModel.showCreatePlaylistDialog() }
                    )
                }

                // Create Playlist Dialog
                if (playlistMgmtState.showCreatePlaylistDialog) {
                    com.suvojeet.suvmusic.ui.components.CreatePlaylistDialog(
                        isVisible = playlistMgmtState.showCreatePlaylistDialog,
                        isCreating = playlistMgmtState.isCreatingPlaylist,
                        onDismiss = { playlistViewModel.hideCreatePlaylistDialog() },
                        onCreate = { title, desc, isPrivate, syncWithYt ->
                            playlistViewModel.createPlaylist(title, desc, isPrivate, syncWithYt)
                        },
                        isLoggedIn = true // Assume logged in for now or get from session
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumTopBar(
    title: String,
    isScrolled: Boolean,
    onBackClick: () -> Unit,
    isDarkTheme: Boolean,
    contentColor: Color
) {
    // Determine background color when scrolled
    val scrolledColor = if (isDarkTheme) Color(0xFF1D1D1D).copy(alpha = 0.98f) else Color.White.copy(alpha = 0.98f)
    val targetColor = if (isScrolled) scrolledColor else Color.Transparent
    val backgroundColor by androidx.compose.animation.animateColorAsState(targetValue = targetColor, label = "AlbumTopBarBackground")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .dpadFocusable(
                    onClick = onBackClick,
                    shape = CircleShape,
                )
                .padding(8.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = contentColor
            )
        }
        
        // Show title when scrolled
        AnimatedVisibility(
            visible = isScrolled,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        
        if (!isScrolled) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun AlbumHeader(
    album: Album,
    batchProgress: Pair<Int, Int>,
    isSaved: Boolean,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onToggleSave: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onMoreClick: () -> Unit,
    contentColor: Color,
    secondaryContentColor: Color,
    isDarkTheme: Boolean
) {
    val (current, total) = batchProgress
    val isDownloading = total > 0 && current < total
    // Albums from this phone's storage: no YouTube page to save or share.
    val isDeviceAlbum = album.thumbnailUrl?.startsWith("content://") == true || album.id.all { it.isDigit() }
    val showArtist = album.artist.isNotBlank() && !album.artist.equals("Unknown artist", ignoreCase = true) &&
        album.artist != "<unknown>"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Centered Artwork
        Box(
            modifier = Modifier
                .size(210.dp)
                .shadow(
                    elevation = 24.dp,
                    shape = SquircleShape,
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                )
                .clip(SquircleShape)
                .background(if (isDarkTheme) Color(0xFF2A2A2A) else Color.LightGray)
        ) {
            // Shows through when there is no cover or it fails to load (common for device albums).
            Icon(
                imageVector = Icons.Default.Album,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.35f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp)
            )
            if (album.thumbnailUrl != null) {
                val ctx = LocalContext.current
                val coverHighRes = remember(album.thumbnailUrl) {
                    ImageUtils.getHighResThumbnailUrl(album.thumbnailUrl, size = 720) ?: album.thumbnailUrl
                }
                AsyncImage(
                    model = ImageRequest.Builder(ctx)
                        .data(coverHighRes)
                        .crossfade(true)
                        .size(720)
                        .build(),
                    contentDescription = album.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Album Title
        Text(
            text = album.title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold
            ),
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        
        Spacer(modifier = Modifier.height(4.dp))
        
        // Artist
        if (showArtist) {
            Text(
                text = album.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = secondaryContentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        
        // Year and song count
        Text(
            text = buildString {
                append("Album • ")
                album.year?.takeIf { it.isNotBlank() }?.let { append("$it • ") }
                append(com.suvojeet.suvmusic.util.TimeUtil.formatSongCountAndDuration(album.songs))
            },
            style = MaterialTheme.typography.bodySmall,
            color = secondaryContentColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp)
        )
        
        // Description (if available)
        val description = album.description
        if (!description.isNullOrBlank()) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = secondaryContentColor.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        // Batch Download Progress
        if (isDownloading) {
            Spacer(modifier = Modifier.height(16.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp)
            ) {
                Text(
                    text = "Downloading $current / $total",
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { if (total > 0) current.toFloat() / total.toFloat() else 0f },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(PillShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // YT Music inspired Play/Shuffle Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Play Button
            Button(
                onClick = onPlayAll,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDarkTheme) Color.White else Color.Black,
                    contentColor = if (isDarkTheme) Color.Black else Color.White
                ),
                contentPadding = PaddingValues(0.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Play",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            // Shuffle Button
            Button(
                onClick = onShufflePlay,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDarkTheme) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.05f),
                    contentColor = contentColor
                ),
                contentPadding = PaddingValues(0.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Shuffle",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Actions Row (Download, Save, Share, More)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Download Button
            ActionButton(
                icon = Icons.Default.Download,
                label = "Download",
                onClick = onDownload,
                contentColor = contentColor,
                isDarkTheme = isDarkTheme
            )

            // Save Button
            if (!isDeviceAlbum) ActionButton(
                // Same save control as the playlist screen: a bookmark, not a like.
                icon = if (isSaved) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                label = if (isSaved) "Saved" else "Save",
                onClick = onToggleSave,
                contentColor = contentColor,
                isDarkTheme = isDarkTheme
            )
            
            // Share Button
            if (!isDeviceAlbum) ActionButton(
                icon = Icons.Default.Share,
                label = "Share",
                onClick = onShare,
                contentColor = contentColor,
                isDarkTheme = isDarkTheme
            )
            
            // More Button
            ActionButton(
                icon = Icons.Default.MoreVert,
                label = "More",
                onClick = onMoreClick,
                contentColor = contentColor,
                isDarkTheme = isDarkTheme
            )
        }
        
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    contentColor: Color,
    isDarkTheme: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.7f)
        )
    }
}
