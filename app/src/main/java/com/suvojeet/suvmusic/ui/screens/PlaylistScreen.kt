package com.suvojeet.suvmusic.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koin.compose.viewmodel.koinViewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.suvojeet.suvmusic.util.ImageUtils
import com.suvojeet.suvmusic.core.model.Playlist
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SortOrder
import com.suvojeet.suvmusic.core.model.SortType
import com.suvojeet.suvmusic.ui.components.BounceButton
import com.suvojeet.suvmusic.ui.components.PremiumLoadingScreen
import com.suvojeet.suvmusic.ui.components.SongMenuBottomSheet
import com.suvojeet.suvmusic.ui.components.rememberDominantColors
import com.suvojeet.suvmusic.ui.theme.PillShape
import com.suvojeet.suvmusic.ui.theme.SquircleShape
import com.suvojeet.suvmusic.ui.viewmodel.PlaylistViewModel
import com.suvojeet.suvmusic.util.dpadFocusable
import androidx.compose.ui.platform.LocalHapticFeedback
import com.suvojeet.suvmusic.ui.components.ReorderableSongRow

@Composable
fun PlaylistScreen(
    onBackClick: () -> Unit,
    onSongClick: (List<Song>, Int) -> Unit,
    onPlayAll: (List<Song>) -> Unit = {},
    onShufflePlay: (List<Song>) -> Unit = {},
    onAddSongsClick: () -> Unit = {},
    currentSong: Song? = null,
    viewModel: PlaylistViewModel = koinViewModel(),
    playlistMgmtViewModel: com.suvojeet.suvmusic.ui.viewmodel.PlaylistManagementViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val batchProgress by viewModel.batchProgress.collectAsState()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var playlistSearchQuery by rememberSaveable { mutableStateOf("") }
    val playlist = uiState.playlist
    val filteredSongs = remember(playlist?.songs, playlistSearchQuery) {
        val seen = HashMap<String, Int>()
        playlist?.songs.orEmpty()
            .mapIndexed { index, song ->
                val base = song.setVideoId ?: song.id
                val occ = seen.getOrDefault(base, 0)
                seen[base] = occ + 1
                Triple(index, song, "$base#$occ")
            }
            .filter { (_, song, _) ->
                val query = playlistSearchQuery.trim()
                query.isBlank() || song.title.contains(query, ignoreCase = true) ||
                    song.artist.contains(query, ignoreCase = true) ||
                    song.album.contains(query, ignoreCase = true)
            }
    }

    // Check if we are in dark theme based on background luminance (consistent with PlayerScreen)
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // Define colors based on theme
    val backgroundColor = if (isDarkTheme) Color(0xFF0D0D0D) else Color.White
    val contentColor = if (isDarkTheme) Color.White else Color.Black
    val secondaryContentColor = if (isDarkTheme) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.7f)

    // Dynamic colors from playlist thumbnail
    val dominantColors = rememberDominantColors(playlist?.thumbnailUrl)
    
    // Track scroll position for collapsing header
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 100 }
    }

    // Scroll Direction Tracking for Hiding TopBar
    var isScrollingDown by remember { mutableStateOf(false) }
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
    
    // Always shown: hiding it on scroll-down let the list run under the status bar
    // with nothing behind the clock and battery icons.
    val isTopBarVisible = true

    // Dialog states
    var showCreateDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showMediaMenu by remember { mutableStateOf(false) }

    val coverArtPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some document providers do not offer persistable permissions.
            }
            viewModel.updatePlaylistThumbnail(uri.toString())
        }
    }
    
    // Song Menu State
    var showSongMenu by remember { mutableStateOf(false) }
    var selectedSong: Song? by remember { mutableStateOf(null) }

    // Selection mode cleanup when leaving screen
    val currentViewModel by rememberUpdatedState(viewModel)
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            currentViewModel.clearSelection()
        }
    }

    androidx.activity.compose.BackHandler(enabled = uiState.isSelectionMode) {
        viewModel.clearSelection()
    }

    // Handle messages from ViewModel
    androidx.compose.runtime.LaunchedEffect(uiState.successMessage, uiState.errorMessage) {
        uiState.successMessage?.let {
            com.suvojeet.suvmusic.util.SnackbarUtil.showMessage(it)
            viewModel.clearMessages()
        }
        uiState.errorMessage?.let {
            com.suvojeet.suvmusic.util.SnackbarUtil.showError(it)
            viewModel.clearMessages()
        }
    }

    // Handle delete success
    androidx.compose.runtime.LaunchedEffect(uiState.deleteSuccess) {
        if (uiState.deleteSuccess) {
            onBackClick()
        }
    }

    val sharePlaylist: (Playlist) -> Unit = { playlistToShare ->
        val shareText = "Check out this playlist: ${playlistToShare.title} by ${playlistToShare.author}\n\nhttps://music.youtube.com/playlist?list=${playlistToShare.id}"
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareText)
            type = "text/plain"
        }
        val shareIntent = Intent.createChooser(sendIntent, "Share Playlist")
        context.startActivity(shareIntent)
    }

    val shareSong: (Song) -> Unit = { song ->
        val shareText = "Check out this song: ${song.title} by ${song.artist}\n\nhttps://music.youtube.com/watch?v=${song.id}"
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareText)
            type = "text/plain"
        }
        val shareIntent = Intent.createChooser(sendIntent, "Share Song")
        context.startActivity(shareIntent)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        // ... (existing blurred background and LazyColumn)
        
        // Blurred background image - Full screen like Apple Music
        if (playlist?.thumbnailUrl != null) {
            val ctx = LocalContext.current
            val blurredHighRes = remember(playlist.thumbnailUrl) {
                ImageUtils.getHighResThumbnailUrl(playlist.thumbnailUrl, size = 720) ?: playlist.thumbnailUrl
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

            // Gradient overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDarkTheme) {
                                // Dark theme
                                listOf(
                                    Color.Transparent,
                                    Color(0xFF0D0D0D).copy(alpha = 0.8f),
                                    Color(0xFF0D0D0D)
                                )
                            } else {
                                // Light theme
                                listOf(
                                    Color.White.copy(alpha = 0.3f),
                                    Color.White.copy(alpha = 0.8f),
                                    Color.White
                                )
                            }
                        )
                    )
            )
        }

        // Content
        if (uiState.isLoading) {
            PremiumLoadingScreen(
                thumbnailUrl = playlist?.thumbnailUrl,
                onBackClick = onBackClick
            )
        } else if (playlist != null) {
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { viewModel.refreshPlaylist() },
                modifier = Modifier.fillMaxSize()
            ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 60.dp, bottom = 100.dp), // Top padding for TopBar
                modifier = Modifier.fillMaxSize()
            ) {
                // Playlist Header (scrolls with content)
                item {
                    PlaylistHeader(
                        playlist = playlist,
                        batchProgress = batchProgress,
                        isSaved = uiState.isSaved,
                        sortType = uiState.sortType,
                        sortOrder = uiState.sortOrder,
                        onSortChange = viewModel::setSort,
                        onToggleSortOrder = viewModel::toggleSortOrder,
                        onPlayAll = { onPlayAll(playlist.songs) },
                        onShufflePlay = { onShufflePlay(playlist.songs) },
                        onToggleSave = {
                            viewModel.toggleSaveToLibrary()
                            val message = if (uiState.isSaved) "Removed from Library" else "Saved to Library"
                            com.suvojeet.suvmusic.util.SnackbarUtil.showMessage(message)
                        },
                        onDownload = { viewModel.downloadPlaylist(playlist) },
                        onShare = { sharePlaylist(playlist) },
                        onMoreClick = { showMediaMenu = true },
                        onEditArtwork = if (uiState.isEditable && playlist.id.startsWith("local_")) {
                            { coverArtPicker.launch(arrayOf("image/*")) }
                        } else null,
                        isLoadingMore = uiState.isLoadingMore,
                        totalSongCount = uiState.totalSongCount,
                        contentColor = contentColor,
                        secondaryContentColor = secondaryContentColor,
                        isDarkTheme = isDarkTheme
                    )
                }
                
                if (playlist.songs.isNotEmpty()) {
                    item {
                        PlaylistSearchField(
                            query = playlistSearchQuery,
                            onQueryChange = { playlistSearchQuery = it },
                            resultCount = filteredSongs.size,
                            totalCount = playlist.songs.size,
                            contentColor = contentColor,
                            secondaryContentColor = secondaryContentColor
                        )
                    }
                }

                // Empty State or Song List
                if (playlist.songs.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp, horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(88.dp)
                                    .clip(SquircleShape)
                                    .background(
                                        if (isDarkTheme) Color.White.copy(alpha = 0.1f)
                                        else Color.Black.copy(alpha = 0.05f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = secondaryContentColor,
                                    modifier = Modifier.size(44.dp)
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(20.dp))
                            
                            Text(
                                text = androidx.compose.ui.res.stringResource(com.suvojeet.suvmusic.R.string.msg_no_songs_yet),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = contentColor,
                                textAlign = TextAlign.Center
                            )
                            
                            Text(
                                text = androidx.compose.ui.res.stringResource(com.suvojeet.suvmusic.R.string.msg_add_songs_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = secondaryContentColor,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
                            )
                            
                            Button(
                                onClick = onAddSongsClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                shape = PillShape,
                                modifier = Modifier.height(52.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = androidx.compose.ui.res.stringResource(com.suvojeet.suvmusic.R.string.action_add_songs),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                } else if (filteredSongs.isEmpty()) {
                    item {
                        Text(
                            text = "No songs match \"${playlistSearchQuery.trim()}\"",
                            color = secondaryContentColor,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp)
                        )
                    }
                } else {
                    // Keep original indices so playback and editing still target
                    // the correct entry while search is active.
                    items(filteredSongs, key = { it.third }) { (originalIndex, song, _) ->
                        val isSelected = uiState.selectedSongIds.contains(song.setVideoId ?: song.id)
                        ReorderableSongRow(
                            song = song,
                            isSelected = isSelected,
                            isSelectionMode = uiState.isSelectionMode,
                            // Only where the order is really saved: on a mix or someone else's
                            // playlist the handle moved rows that snapped back on reload.
                            // Auto lists (Liked, Top 50, Replay Mix, Cached, Device) have no
                            // hand-made order, so no handles there either.
                            onReorder = if (playlistSearchQuery.isBlank() && uiState.isEditable && uiState.sortType == SortType.CUSTOM &&
                                playlist.id !in AutoPlaylistIds) {
                                { fromIndex, toIndex -> viewModel.reorderSong(fromIndex, toIndex) }
                            } else null,
                            index = originalIndex,
                            totalSongs = playlist.songs.size,
                            onClick = {
                                if (uiState.isSelectionMode) {
                                    viewModel.toggleSongSelection(song)
                                } else {
                                    onSongClick(playlist.songs, originalIndex)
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
                        onDeleteClick = { viewModel.removeSelectedSongs() },
                        onPlayNextClick = { viewModel.playNextSelectedSongs() },
                        onAddToQueueClick = { viewModel.addToQueueSelectedSongs() },
                        onAddToPlaylistClick = { 
                            val selectedSongs = playlist.songs.filter { (it.setVideoId ?: it.id) in uiState.selectedSongIds }
                            selectedSong = null // Clear single selection
                            // Trigger playlist selection sheet for multiple songs
                            // (We need to ensure showMediaMenu or similar works for multiple)
                            playlistMgmtViewModel.showAddToPlaylistSheet(selectedSongs)
                        },
                        onMoveToTopClick = { viewModel.moveSelectedSongs(0) },
                        contentColor = contentColor,
                        isDarkTheme = isDarkTheme
                    )
                } else {
                    TopBar(
                        title = playlist.title,
                        isScrolled = isScrolled,
                        onBackClick = onBackClick,
                        contentColor = contentColor,
                        isDarkTheme = isDarkTheme
                    )
                }
            }
            
            // Media Menu Bottom Sheet
            if (showMediaMenu) {
                com.suvojeet.suvmusic.ui.components.MediaMenuBottomSheet(
                    isVisible = showMediaMenu,
                    onDismiss = { showMediaMenu = false },
                    title = playlist.title,
                    subtitle = "${playlist.songs.size} songs",
                    thumbnailUrl = playlist.thumbnailUrl,
                    onShuffle = { onShufflePlay(playlist.songs) },
                    onStartRadio = { onShufflePlay(playlist.songs) },
                    onPlayNext = { viewModel.playNext(playlist.songs) },
                    onAddToQueue = { viewModel.addToQueue(playlist.songs) },
                    onAddToPlaylist = { 
                        if (playlist.songs.isNotEmpty()) {
                            playlistMgmtViewModel.showAddToPlaylistSheet(playlist.songs)
                        }
                    },
                    onDownload = { viewModel.downloadPlaylist(playlist) },
                    onShare = { sharePlaylist(playlist) },
                    onExport = { showExportDialog = true },
                    onRename = { showRenameDialog = true },
                    onDelete = { showDeleteDialog = true },
                    showShare = playlist.id != "CACHED_ALL" && playlist.id != "DEVICE_SONGS" && playlist.id != com.suvojeet.suvmusic.ui.viewmodel.REPLAY_MIX_ID
                )
            }
            } // End PullToRefreshBox
        } else {
            // Error or empty state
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
                    text = uiState.error ?: "Could not load playlist",
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = { viewModel.refreshPlaylist() },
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

        // Song Menu
        if (showSongMenu && selectedSong != null) {
            val song = selectedSong!!
            SongMenuBottomSheet(
                isVisible = showSongMenu,
                onDismiss = { showSongMenu = false },
                song = song,
                isCurrentlyPlaying = song.id == currentSong?.id,
                onPlayNext = { viewModel.playNext(song) },
                onAddToQueue = { viewModel.addToQueue(song) },
                onAddToPlaylist = { playlistMgmtViewModel.showAddToPlaylistSheet(song) },
                onDownload = { viewModel.downloadSong(song) },
                onShare = { shareSong(song) },
                onRemoveFromPlaylist = if (uiState.isEditable) {
                    { viewModel.removeSongFromPlaylist(song) }
                } else null,
                onMoveUp = if (uiState.isEditable && (playlist?.songs?.indexOf(song) ?: -1) > 0) {
                    { 
                        val currentIndex = playlist?.songs?.indexOf(song) ?: -1
                        if (currentIndex > 0) {
                            viewModel.reorderSong(currentIndex, currentIndex - 1)
                        }
                    }
                } else null,
                onMoveDown = if (uiState.isEditable && (playlist?.songs?.indexOf(song) ?: -1) != -1 && (playlist?.songs?.indexOf(song) ?: -1) < (playlist?.songs?.size ?: 0) - 1) {
                    { 
                        val currentIndex = playlist?.songs?.indexOf(song) ?: -1
                        if (currentIndex != -1 && currentIndex < (playlist?.songs?.size ?: 0) - 1) {
                            viewModel.reorderSong(currentIndex, currentIndex + 1)
                        }
                    }
                } else null,
                showShare = playlist?.id != "CACHED_ALL" && playlist?.id != "DEVICE_SONGS" && playlist?.id != com.suvojeet.suvmusic.ui.viewmodel.REPLAY_MIX_ID
            )
        }

        // Global Add to Playlist Sheet
        val playlistMgmtState by playlistMgmtViewModel.uiState.collectAsState()

        // Auto-refresh when PlaylistManagementViewModel reports a successful add
        androidx.compose.runtime.LaunchedEffect(playlistMgmtState.successMessage) {
            if (playlistMgmtState.successMessage != null) {
                viewModel.refreshPlaylist()
                playlistMgmtViewModel.clearMessages()
            }
        }

        if (playlistMgmtState.showAddToPlaylistSheet && playlistMgmtState.selectedSongs.isNotEmpty()) {
            com.suvojeet.suvmusic.ui.components.AddToPlaylistSheet(
                songs = playlistMgmtState.selectedSongs,
                isVisible = playlistMgmtState.showAddToPlaylistSheet,
                playlists = playlistMgmtState.userPlaylists,
                isLoading = playlistMgmtState.isLoadingPlaylists,
                onDismiss = { playlistMgmtViewModel.hideAddToPlaylistSheet() },
                onAddToPlaylist = { playlistId -> playlistMgmtViewModel.addSongsToPlaylist(playlistId) },
                onCreateNewPlaylist = { playlistMgmtViewModel.showCreatePlaylistDialog() }
            )
        }

        // Dialogs
        if (showCreateDialog || playlistMgmtState.showCreatePlaylistDialog) {
            com.suvojeet.suvmusic.ui.components.CreatePlaylistDialog(
                isVisible = showCreateDialog || playlistMgmtState.showCreatePlaylistDialog,
                isCreating = uiState.isCreating || playlistMgmtState.isCreatingPlaylist,
                onDismiss = { 
                    showCreateDialog = false
                    playlistMgmtViewModel.hideCreatePlaylistDialog()
                },
                onCreate = { title, desc, isPrivate, syncWithYt ->
                    if (showCreateDialog) {
                        viewModel.createPlaylist(title, desc, isPrivate, syncWithYt)
                        showCreateDialog = false
                    } else {
                        playlistMgmtViewModel.createPlaylist(title, desc, isPrivate, syncWithYt)
                    }
                },
                isLoggedIn = uiState.isLoggedIn
            )
        }

        
        if (showRenameDialog && playlist != null) {
            com.suvojeet.suvmusic.ui.components.RenamePlaylistDialog(
                isVisible = showRenameDialog,
                currentName = playlist.title,
                isRenaming = uiState.isRenaming,
                onDismiss = { showRenameDialog = false },
                onRename = { newName ->
                    viewModel.renamePlaylist(newName)
                    showRenameDialog = false
                }
            )
        }
        
        if (showDeleteDialog && playlist != null) {
            com.suvojeet.suvmusic.ui.components.DeletePlaylistDialog(
                isVisible = showDeleteDialog,
                playlistTitle = playlist.title,
                isDeleting = uiState.isDeleting,
                onDismiss = { showDeleteDialog = false },
                onDelete = {
                    viewModel.deletePlaylist()
                }
            )
        }

        if (showExportDialog && playlist != null) {
            com.suvojeet.suvmusic.ui.components.ExportPlaylistDialog(
                isVisible = showExportDialog,
                onDismiss = { showExportDialog = false },
                onExportM3U = { viewModel.exportPlaylistToM3U(context) },
                onExportSUV = { viewModel.exportPlaylistToSUV(context) }
            )
        }
    }
}

@Composable
private fun TopBar(
    title: String,
    isScrolled: Boolean,
    onBackClick: () -> Unit,
    contentColor: Color,
    isDarkTheme: Boolean
) {
    // Determine background color when scrolled
    val scrolledColor = if (isDarkTheme) Color(0xFF1D1D1D).copy(alpha = 0.98f) else Color.White.copy(alpha = 0.98f)
    val targetColor = if (isScrolled) scrolledColor else Color.Transparent
    val backgroundColor by androidx.compose.animation.animateColorAsState(targetValue = targetColor, label = "TopBarBackground")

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
    }
}

@Composable
private fun PlaylistHeader(
    playlist: Playlist,
    batchProgress: Pair<Int, Int>,
    isSaved: Boolean,
    sortType: SortType,
    sortOrder: SortOrder,
    onSortChange: (SortType) -> Unit,
    onToggleSortOrder: () -> Unit,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onToggleSave: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onMoreClick: () -> Unit,
    onEditArtwork: (() -> Unit)? = null,
    isLoadingMore: Boolean = false,
    totalSongCount: Int? = null,
    contentColor: Color,
    secondaryContentColor: Color,
    isDarkTheme: Boolean
) {
    val (current, total) = batchProgress
    val isDownloading = total > 0 && current < total
    var showSortMenu by remember { mutableStateOf(false) }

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
            if (playlist.thumbnailUrl != null) {
                val ctx = LocalContext.current
                val coverHighRes = remember(playlist.thumbnailUrl) {
                    ImageUtils.getHighResThumbnailUrl(playlist.thumbnailUrl, size = 720) ?: playlist.thumbnailUrl
                }
                AsyncImage(
                    model = ImageRequest.Builder(ctx)
                        .data(coverHighRes)
                        .crossfade(true)
                        .size(720)
                        .build(),
                    contentDescription = playlist.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }

            if (onEditArtwork != null) {
                Surface(
                    onClick = onEditArtwork,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit playlist cover art",
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Playlist Title (below artwork)
        Text(
            text = playlist.title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold
            ),
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        
        Spacer(modifier = Modifier.height(4.dp))
        
        if (playlist.author.isNotBlank()) {
            Text(
                text = playlist.author,
                style = MaterialTheme.typography.bodyMedium,
                color = secondaryContentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Staged loading progress, under the author instead of in place of it
        if (isLoadingMore) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = secondaryContentColor
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Loading songs… ${playlist.songs.size}${totalSongCount?.let { " of $it" } ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryContentColor,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        
        // Sort and Info Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = com.suvojeet.suvmusic.util.TimeUtil.formatSongCountAndDuration(playlist.songs),
                style = MaterialTheme.typography.bodySmall,
                color = secondaryContentColor,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.width(8.dp))

            Box {
                Row(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(contentColor.copy(alpha = if (isDarkTheme) 0.1f else 0.06f))
                        .clickable { showSortMenu = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Sort,
                        contentDescription = "Sort",
                        tint = contentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = sortType.label(),
                        style = MaterialTheme.typography.labelMedium,
                        color = contentColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)),
                    shape = SquircleShape
                ) {
                    SortType.entries.forEach { type ->
                        DropdownMenuItem(
                            text = { 
                                Text(
                                    text = type.label(),
                                    fontWeight = if (sortType == type) FontWeight.Bold else FontWeight.Normal
                                ) 
                            },
                            onClick = {
                                onSortChange(type)
                                showSortMenu = false
                            },
                            leadingIcon = {
                                if (sortType == type) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        )
                    }
                }
            }

            if (sortType != SortType.CUSTOM) {
                IconButton(
                    onClick = onToggleSortOrder,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (sortOrder == SortOrder.ASCENDING) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                        contentDescription = "Toggle sort order",
                        tint = contentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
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

            // Save makes no sense on lists SuvMusic builds itself (Liked, Top 50, Replay Mix…)
            if (playlist.id !in AutoPlaylistIds) {
                ActionButton(
                    icon = if (isSaved) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                    label = if (isSaved) "Saved" else "Save",
                    onClick = onToggleSave,
                    contentColor = contentColor,
                    isDarkTheme = isDarkTheme
                )
            }
            
            // Share Button
            if (playlist.id != "CACHED_ALL" && playlist.id != "DEVICE_SONGS" && playlist.id != com.suvojeet.suvmusic.ui.viewmodel.REPLAY_MIX_ID) {
                ActionButton(
                    icon = Icons.Default.Share,
                    label = "Share",
                    onClick = onShare,
                    contentColor = contentColor,
                    isDarkTheme = isDarkTheme
                )
            }
            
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

@Composable
fun SelectionTopBar(
    selectedCount: Int,
    onCloseClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onPlayNextClick: () -> Unit = {},
    onAddToQueueClick: () -> Unit = {},
    onAddToPlaylistClick: () -> Unit = {},
    onMoveToTopClick: () -> Unit = {},
    contentColor: Color,
    isDarkTheme: Boolean
) {
    val scrolledColor = if (isDarkTheme) Color(0xFF1D1D1D).copy(alpha = 0.98f) else Color.White.copy(alpha = 0.98f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(scrolledColor)
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onCloseClick) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = contentColor)
        }

        Text(
            text = "$selectedCount",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = contentColor,
            modifier = Modifier.padding(start = 8.dp)
        )

        Spacer(modifier = Modifier.weight(1f))

        IconButton(onClick = onPlayNextClick) {
            Icon(Icons.Default.PlaylistPlay, "Play Next", tint = contentColor)
        }

        IconButton(onClick = onAddToQueueClick) {
            Icon(Icons.Default.QueueMusic, "Add to Queue", tint = contentColor)
        }

        IconButton(onClick = onAddToPlaylistClick) {
            Icon(Icons.Default.PlaylistAdd, "Add to Playlist", tint = contentColor)
        }

        IconButton(onClick = onMoveToTopClick) {
            Icon(
                imageVector = Icons.Default.VerticalAlignTop,
                contentDescription = "Move to top",
                tint = contentColor
            )
        }

        IconButton(onClick = onDeleteClick) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Delete selected",
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}


@Composable
private fun PlaylistSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    resultCount: Int,
    totalCount: Int,
    contentColor: Color,
    secondaryContentColor: Color
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        singleLine = true,
        placeholder = { Text("Search songs in this playlist") },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search playlist"
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear playlist search")
                }
            }
        },
        supportingText = if (query.isNotBlank()) {
            { Text("Showing $resultCount of $totalCount songs") }
        } else null,
        shape = SquircleShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = contentColor,
            unfocusedTextColor = contentColor,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = secondaryContentColor.copy(alpha = 0.35f)
        )
    )
}

/** Playlists whose order is computed, not arranged by the user. */
private val AutoPlaylistIds = setOf("LM", "TOP_50", "CACHED_ALL", "DEVICE_SONGS", com.suvojeet.suvmusic.ui.viewmodel.REPLAY_MIX_ID)

/** Plain names for the sort menu ("Custom" told nobody what order that was). */
private fun SortType.label(): String = when (this) {
    SortType.CUSTOM -> "Playlist order"
    SortType.DATE_ADDED -> "Date added"
    SortType.TRACK_NAME -> "Title"
    SortType.PLAY_TIME -> "Duration"
    SortType.ARTIST_NAME -> "Artist"
    SortType.ALBUM_NAME -> "Album"
}
