package com.suvojeet.suvmusic.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koin.compose.viewmodel.koinViewModel
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.ui.components.SharpArtwork
import com.suvojeet.suvmusic.ui.screens.viewmodel.HistoryEntry
import androidx.compose.ui.graphics.graphicsLayer
import com.suvojeet.suvmusic.ui.components.AddToPlaylistSheet
import com.suvojeet.suvmusic.ui.components.CreatePlaylistDialog
import com.suvojeet.suvmusic.ui.screens.viewmodel.RecentsViewModel
import com.suvojeet.suvmusic.ui.viewmodel.PlaylistManagementViewModel
import java.text.SimpleDateFormat
import java.util.*

import com.suvojeet.suvmusic.ui.components.SongMenuBottomSheet

/**
 * Recents screen showing listening history with YT Music-inspired UI.
 * Now includes Incognito Mode and Multi-select functionality.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun RecentsScreen(
    onSongClick: (List<Song>, Int) -> Unit,
    onBack: () -> Unit,
    viewModel: RecentsViewModel = koinViewModel(),
    playlistViewModel: PlaylistManagementViewModel = koinViewModel()
) {
    val groups by viewModel.history.collectAsState()
    val selectedSongIds by viewModel.selectedSongs.collectAsState()
    val incognitoModeEnabled by viewModel.incognitoModeEnabled.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    
    var searchQuery by remember { mutableStateOf("") }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    
    // Song Menu State
    var showSongMenu by remember { mutableStateOf(false) }
    var selectedSong: Song? by remember { mutableStateOf(null) }
    
    // Compact bar: the large collapsing title left a big empty gap above the list.
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())
    val haptic = LocalHapticFeedback.current
    
    val allGroups = groups.orEmpty()
    val filteredGroups = remember(allGroups, searchQuery) {
        if (searchQuery.isBlank()) allGroups
        else allGroups.mapNotNull { group ->
            val hits = group.entries.filter {
                it.song.title.contains(searchQuery, ignoreCase = true) ||
                    it.song.artist.contains(searchQuery, ignoreCase = true)
            }
            if (hits.isEmpty()) null else group.copy(entries = hits)
        }
    }
    // Queue for playback: every song in the visible history, newest first, each once.
    val queue = remember(filteredGroups) {
        filteredGroups.flatMap { g -> g.entries.map { it.song } }.distinctBy { it.id }
    }
    val queueIndex = remember(queue) { queue.withIndex().associate { (i, song) -> song.id to i } }

    val isSelectionMode = selectedSongIds.isNotEmpty()

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear history?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
            text = { Text("This will remove all songs from your listening history. This action cannot be undone.", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearHistory(); showClearConfirmDialog = false }) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { showClearConfirmDialog = false }) { Text("Cancel") } },
            shape = RoundedCornerShape(28.dp)
        )
    }
    
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            if (isSelectionMode) {
                TopAppBar(
                    title = { Text("${selectedSongIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = { viewModel.clearSelection() }) {
                            Icon(Icons.Default.Clear, "Clear Selection")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            val selectedSongs = queue.filter { selectedSongIds.contains(it.id) }
                            playlistViewModel.showAddToPlaylistSheet(selectedSongs)
                        }) {
                            Icon(Icons.Default.PlaylistAdd, "Add to Playlist")
                        }
                        IconButton(onClick = { viewModel.removeFromHistory(selectedSongIds) }) {
                            Icon(Icons.Default.DeleteOutline, "Remove from history")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            } else {
                TopAppBar(
                    title = { Text(text = "History", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        // Pause/resume saving history (incognito). A bare eye icon didn't say
                        // what it did, so use the history-off icon and confirm with a toast.
                        IconButton(onClick = {
                            val enable = !incognitoModeEnabled
                            viewModel.setIncognitoMode(enable)
                            android.widget.Toast.makeText(
                                context,
                                if (enable) "History paused — plays won't be saved" else "History is being saved again",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }) {
                            Icon(
                                imageVector = Icons.Default.HistoryToggleOff,
                                contentDescription = if (incognitoModeEnabled) "Resume history" else "Pause history",
                                tint = if (incognitoModeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        
                        if (allGroups.isNotEmpty()) {
                            IconButton(onClick = { showClearConfirmDialog = true }) {
                                Icon(Icons.Default.DeleteOutline, "Clear")
                            }
                        }
                    },
                    scrollBehavior = scrollBehavior
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier.fillMaxSize().padding(paddingValues)
        ) {
            // Incognito Indicator
            AnimatedVisibility(
                visible = incognitoModeEnabled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.VisibilityOff, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            text = "Incognito Mode is on. Your listening history is not being saved.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Search history") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    { IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Clear, null) } }
                } else null,
                shape = CircleShape,
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                )
            )

            if (groups == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
            } else if (filteredGroups.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(imageVector = Icons.Default.History, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                        Text(
                            text = if (searchQuery.isEmpty()) "Nothing played yet" else "No songs match \"$searchQuery\"",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Songs you play show up here for 90 days.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
                    if (!isSelectionMode) {
                        item(key = "actions") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = { if (queue.isNotEmpty()) onSongClick(queue, 0) },
                                    shape = CircleShape
                                ) {
                                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play all")
                                }
                                OutlinedButton(
                                    onClick = { if (queue.isNotEmpty()) onSongClick(queue.shuffled(), 0) },
                                    shape = CircleShape
                                ) {
                                    Icon(Icons.Default.Shuffle, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shuffle")
                                }
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = if (queue.size == 1) "1 song" else "${queue.size} songs",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    filteredGroups.forEach { group ->
                        stickyHeader(key = "header_${group.label}") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.background
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Text(
                                        text = group.label,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val count = group.entries.size
                                    Text(
                                        text = if (count == 1) "1 song" else "$count songs",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        items(group.entries, key = { "${group.label}_${it.song.id}" }) { entry ->
                            val isSelected = selectedSongIds.contains(entry.song.id)
                            HistoryRow(
                                entry = entry,
                                timeLabel = timeLabel(entry.lastPlayedAt, group.label),
                                isSelected = isSelected,
                                isSelectionMode = isSelectionMode,
                                onClick = {
                                    if (isSelectionMode) viewModel.toggleSelection(entry.song.id)
                                    else onSongClick(queue, queueIndex[entry.song.id] ?: 0)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleSelection(entry.song.id)
                                },
                                onMoreClick = {
                                    selectedSong = entry.song
                                    showSongMenu = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Song Menu
    if (showSongMenu && selectedSong != null) {
        SongMenuBottomSheet(
            isVisible = true,
            onDismiss = { showSongMenu = false },
            song = selectedSong!!,
            onPlayNext = { viewModel.playNext(selectedSong!!) },
            onAddToQueue = { viewModel.addToQueue(selectedSong!!) },
            onAddToPlaylist = { playlistViewModel.showAddToPlaylistSheet(selectedSong!!) },
            onDownload = { viewModel.downloadSong(selectedSong!!) },
            onShare = { 
                val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, "Listen to ${selectedSong!!.title} by ${selectedSong!!.artist} on SuvMusic")
                }
                context.startActivity(android.content.Intent.createChooser(shareIntent, "Share song"))
            }
        )
    }

    // Add to Playlist Sheet
    val playlistMgmtState by playlistViewModel.uiState.collectAsState()
    if (playlistMgmtState.showAddToPlaylistSheet && playlistMgmtState.selectedSongs.isNotEmpty()) {
        AddToPlaylistSheet(
            songs = playlistMgmtState.selectedSongs,
            isVisible = true,
            playlists = playlistMgmtState.userPlaylists,
            isLoading = playlistMgmtState.isLoadingPlaylists || playlistMgmtState.isAddingSong,
            onDismiss = { playlistViewModel.hideAddToPlaylistSheet() },
            onAddToPlaylist = { playlistId -> 
                playlistViewModel.addSongsToPlaylist(playlistId)
                viewModel.clearSelection()
            },
            onCreateNewPlaylist = { playlistViewModel.showCreatePlaylistDialog() }
        )
    }

    if (playlistMgmtState.showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            isVisible = true,
            isCreating = playlistMgmtState.isCreatingPlaylist,
            onDismiss = { playlistViewModel.hideCreatePlaylistDialog() },
            onCreate = { title, desc, private, sync -> playlistViewModel.createPlaylist(title, desc, private, sync) },
            isLoggedIn = true
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    timeLabel: String,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            SharpArtwork(
                url = entry.song.thumbnailUrl,
                large = false,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .graphicsLayer { alpha = if (isSelected) 0.45f else 1f }
            )
            if (isSelected) {
                Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.song.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            // Only the artist may be cut short — the time and play count used to vanish
            // entirely behind long artist lists ("Arijit Singh, Tanishk Bagchi & Manoj…").
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.song.artist,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = buildString {
                        append(" \u2022 ")
                        append(timeLabel)
                        if (entry.plays > 1) append(" \u2022 ${entry.plays} plays")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    softWrap = false,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!isSelectionMode) {
            IconButton(onClick = onMoreClick) {
                Icon(imageVector = Icons.Default.MoreVert, contentDescription = "More options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun timeLabel(timestamp: Long, group: String): String {
    val pattern = when (group) {
        "Today", "Yesterday" -> "h:mm a"
        "This week" -> "EEE, h:mm a"
        else -> "d MMM"
    }
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestamp))
}
