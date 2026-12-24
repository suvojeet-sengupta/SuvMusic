package com.suvojeet.suvmusic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.suvojeet.suvmusic.core.model.PlaylistDisplayItem
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.ui.theme.SquircleShape
import com.suvojeet.suvmusic.ui.theme.PillShape
import com.suvojeet.suvmusic.ui.viewmodel.DuplicatePrompt
import com.suvojeet.suvmusic.ui.viewmodel.ImportState
import com.suvojeet.suvmusic.ui.viewmodel.PlaylistManagementViewModel
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization

/** Above this many playlists the sheet offers a filter field. */
private const val PLAYLIST_FILTER_THRESHOLD = 8

private val RowThumbShape = RoundedCornerShape(8.dp)

/**
 * Bottom sheet to add songs to an existing playlist or to a new one.
 *
 * "New playlist" sits at the top of the list; each playlist shows where it lives (on this
 * device or YouTube Music), its song count, and a checkmark when it already holds the
 * song(s). A filter field appears once the list gets long.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    songs: List<Song>,
    isVisible: Boolean,
    playlists: List<PlaylistDisplayItem>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onAddToPlaylist: (playlistId: String) -> Unit,
    onCreateNewPlaylist: () -> Unit,
    containingPlaylistIds: Set<String> = emptySet(),
    addingToPlaylistId: String? = null,
    isLoggedIn: Boolean = true
) {
    if (!isVisible) return
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(playlists, query) {
        val q = query.trim()
        if (q.isEmpty()) playlists else playlists.filter { it.name.contains(q, ignoreCase = true) }
    }
    val busy = addingToPlaylistId != null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        contentWindowInsets = { androidx.compose.foundation.layout.WindowInsets(0) },
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            // Header: what is being added.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val first = songs.firstOrNull()
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RowThumbShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    if (!first?.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = first.thumbnailUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (songs.size <= 1) "Add to playlist" else "Add ${songs.size} songs to playlist",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            first == null -> ""
                            songs.size == 1 -> listOf(first.title, first.artist).filter { it.isNotBlank() }.joinToString(" · ")
                            else -> "${first.title} and ${songs.size - 1} more"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!isLoggedIn) {
                Text(
                    text = "You're signed out, so playlists are saved on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
                )
            }

            if (playlists.size > PLAYLIST_FILTER_THRESHOLD) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Find a playlist") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            androidx.compose.material3.IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = PillShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
            ) {
                item(key = "new_playlist") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy, onClick = onCreateNewPlaylist)
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RowThumbShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = "New playlist",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                when {
                    isLoading && playlists.isEmpty() -> item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LoadingIndicator(
                                modifier = Modifier.size(32.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    playlists.isEmpty() -> item(key = "empty") {
                        Text(
                            text = "No playlists yet. Create one to start collecting songs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
                        )
                    }
                    filtered.isEmpty() -> item(key = "no_match") {
                        Text(
                            text = "No playlists match \"${query.trim()}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
                        )
                    }
                    else -> items(items = filtered, key = { it.id }) { playlist ->
                        PlaylistTargetRow(
                            playlist = playlist,
                            alreadyContains = playlist.id in containingPlaylistIds,
                            isAdding = playlist.id == addingToPlaylistId,
                            enabled = !busy,
                            onClick = { onAddToPlaylist(playlist.getPlaylistId()) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistTargetRow(
    playlist: PlaylistDisplayItem,
    alreadyContains: Boolean,
    isAdding: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val isLocal = playlist.id.startsWith("local_")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RowThumbShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (!playlist.thumbnailUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlaylistSourceTag(playlist.id, modifier = Modifier.padding(end = 6.dp))
                Text(
                    text = when {
                        playlist.songCount > 0 -> com.suvojeet.suvmusic.util.TimeUtil.songCount(playlist.songCount)
                        isLocal -> "No songs yet"
                        else -> "YouTube Music"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            when {
                isAdding -> LoadingIndicator(
                    modifier = Modifier.size(24.dp),
                    color = MaterialTheme.colorScheme.primary
                )
                alreadyContains -> Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Already in this playlist",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * Dialog to create a playlist, on YouTube Music or on this device.
 *
 * Signed in, the user picks where it goes (YouTube Music by default); signed out it's
 * always created on this device and the dialog says so. The name is trimmed and checked
 * by the ViewModel, whose [errorMessage] is shown here so a failure never loses what was
 * typed.
 */
@Composable
fun CreatePlaylistDialog(
    isVisible: Boolean,
    isCreating: Boolean,
    onDismiss: () -> Unit,
    onCreate: (title: String, description: String, isPrivate: Boolean, syncWithYt: Boolean) -> Unit,
    isLoggedIn: Boolean = true,
    canSyncToYouTube: Boolean? = null,
    errorMessage: String? = null,
    songCount: Int = 0,
    onInputChanged: () -> Unit = {}
) {
    if (!isVisible) return

    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var isPrivate by rememberSaveable { mutableStateOf(true) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val sessionManager = remember { com.suvojeet.suvmusic.data.SessionManager(context) }
    val pullOnly by sessionManager.youtubePullOnlyFlow.collectAsState(initial = false)
    val canSync = canSyncToYouTube ?: (isLoggedIn && !pullOnly)

    // Default to YouTube Music whenever it's available, until the user picks for themselves.
    var userPicked by rememberSaveable { mutableStateOf(false) }
    var toYouTube by rememberSaveable { mutableStateOf(canSync) }
    LaunchedEffect(canSync) {
        if (!canSync) toYouTube = false else if (!userPicked) toYouTube = true
    }

    val trimmedLength = title.trim().length
    val tooLong = trimmedLength > 150
    val canSubmit = trimmedLength > 0 && !tooLong && !isCreating
    val submit = {
        if (canSubmit) onCreate(title.trim(), description.trim(), isPrivate, toYouTube && canSync)
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        val _ = runCatching { focusRequester.requestFocus() }
    }

    Dialog(onDismissRequest = { if (!isCreating) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
            ) {
                Text(
                    text = "New playlist",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (songCount > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (songCount == 1) "The song will be added to it" else "$songCount songs will be added to it",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.replace('\n', ' ')
                        onInputChanged()
                    },
                    label = { Text("Name") },
                    singleLine = true,
                    enabled = !isCreating,
                    isError = tooLong,
                    supportingText = if (trimmedLength > 120) {
                        { Text("$trimmedLength / 150") }
                    } else null,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )

                if (toYouTube && canSync) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = description,
                        onValueChange = {
                            description = it
                            onInputChanged()
                        },
                        label = { Text("Description (optional)") },
                        minLines = 2,
                        maxLines = 4,
                        enabled = !isCreating,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                if (isLoggedIn) {
                    Text(
                        text = "Save to",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    DestinationOption(
                        title = "YouTube Music",
                        subtitle = when {
                            canSync -> "Synced with your account"
                            pullOnly -> "Off while \"YouTube Music to app only\" is on"
                            else -> "Not available right now"
                        },
                        selected = toYouTube && canSync,
                        enabled = canSync && !isCreating,
                        onSelect = {
                            userPicked = true
                            toYouTube = true
                            onInputChanged()
                        }
                    )
                    DestinationOption(
                        title = "This device",
                        subtitle = "Works offline. Stays on this phone",
                        selected = !(toYouTube && canSync),
                        enabled = !isCreating,
                        onSelect = {
                            userPicked = true
                            toYouTube = false
                            onInputChanged()
                        }
                    )
                    if (toYouTube && canSync) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isCreating) { isPrivate = !isPrivate }
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Private", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (isPrivate) "Only you can see it" else "Anyone can find it",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            androidx.compose.material3.Switch(
                                checked = isPrivate,
                                onCheckedChange = { isPrivate = it },
                                enabled = !isCreating
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Saved on this device. Sign in to YouTube Music to create playlists that sync.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, enabled = !isCreating) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { submit() },
                        enabled = canSubmit,
                        shape = PillShape
                    ) {
                        if (isCreating) {
                            LoadingIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("Create")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onSelect
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Asks what to do when the chosen playlist already has some of the songs. */
@Composable
fun DuplicateSongsDialog(
    prompt: DuplicatePrompt,
    onAddAnyway: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit
) {
    val where = prompt.playlistName.takeIf { it.isNotBlank() }?.let { "\"$it\"" } ?: "this playlist"
    val message = when {
        prompt.songs.size == 1 -> "${prompt.songs.first().title} is already in $where. Add it again?"
        prompt.allDuplicates -> "All ${prompt.songs.size} songs are already in $where."
        prompt.duplicates.size == 1 -> "${prompt.duplicates.first().title} is already in $where."
        else -> "${prompt.duplicates.size} of these songs are already in $where."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Already in playlist") },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onAddAnyway) { Text("Add anyway") }
        },
        dismissButton = {
            TextButton(onClick = if (prompt.allDuplicates) onDismiss else onSkip) {
                Text(if (prompt.allDuplicates) "Cancel" else "Skip duplicates")
            }
        }
    )
}

/**
 * Everything the add-to-playlist flow shows, wired to one [PlaylistManagementViewModel]:
 * the sheet, the create dialog, the duplicate prompt, and the result messages (with Retry
 * on a failed add). Screens drop this in instead of wiring each piece themselves.
 */
@Composable
fun PlaylistManagementHost(
    viewModel: PlaylistManagementViewModel,
    showMessages: Boolean = true
) {
    val state by viewModel.uiState.collectAsState()

    AddToPlaylistSheet(
        songs = state.selectedSongs,
        isVisible = state.showAddToPlaylistSheet && state.selectedSongs.isNotEmpty(),
        playlists = state.userPlaylists,
        isLoading = state.isLoadingPlaylists,
        onDismiss = { viewModel.hideAddToPlaylistSheet() },
        onAddToPlaylist = { playlistId -> viewModel.addSongsToPlaylist(playlistId) },
        onCreateNewPlaylist = { viewModel.showCreatePlaylistDialog() },
        containingPlaylistIds = state.containingPlaylistIds,
        addingToPlaylistId = state.addingToPlaylistId,
        isLoggedIn = state.isLoggedIn
    )

    CreatePlaylistDialog(
        isVisible = state.showCreatePlaylistDialog,
        isCreating = state.isCreatingPlaylist,
        onDismiss = { viewModel.hideCreatePlaylistDialog() },
        onCreate = { title, description, isPrivate, toYouTube ->
            viewModel.createPlaylist(title, description, isPrivate, toYouTube)
        },
        isLoggedIn = state.isLoggedIn,
        canSyncToYouTube = state.canCreateOnYouTube,
        errorMessage = state.createError,
        songCount = state.selectedSongs.size,
        onInputChanged = { if (state.createError != null) viewModel.clearCreateError() }
    )

    state.duplicatePrompt?.let { prompt ->
        DuplicateSongsDialog(
            prompt = prompt,
            onAddAnyway = { viewModel.confirmAddDuplicates() },
            onSkip = { viewModel.skipDuplicates() },
            onDismiss = { viewModel.dismissDuplicatePrompt() }
        )
    }

    if (showMessages) {
        LaunchedEffect(state.successMessage, state.errorMessage) {
            state.successMessage?.let {
                com.suvojeet.suvmusic.util.SnackbarUtil.showMessage(it)
                viewModel.clearMessages()
            }
            state.errorMessage?.let { message ->
                if (state.canRetry) {
                    com.suvojeet.suvmusic.util.SnackbarUtil.showMessageWithAction(
                        message = message,
                        actionText = "Retry",
                        action = { viewModel.retryLastAction() }
                    )
                } else {
                    com.suvojeet.suvmusic.util.SnackbarUtil.showError(message)
                }
                viewModel.clearMessages()
            }
        }
    }
}

/**
 * Dialog to rename a playlist.
 * Styled with Material 3 Expressive aesthetics.
 */
@Composable
fun RenamePlaylistDialog(
    isVisible: Boolean,
    currentName: String,
    isRenaming: Boolean,
    onDismiss: () -> Unit,
    onRename: (newName: String) -> Unit
) {
    if (isVisible) {
        var title by remember(currentName) { mutableStateOf(currentName) }
        
        Dialog(
            onDismissRequest = { if (!isRenaming) onDismiss() }
        ) {
            Surface(
                shape = SquircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Rename Playlist",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 24.dp)
                    )

                    // Title Input
                    CompositionLocalProvider(
                        LocalTextSelectionColors provides TextSelectionColors(
                            handleColor = MaterialTheme.colorScheme.primary,
                            backgroundColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        )
                    ) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            ),
                            singleLine = true,
                            enabled = !isRenaming,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 24.dp),
                            shape = SquircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                cursorColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }

                    // Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isRenaming,
                            modifier = Modifier.weight(1f),
                            shape = SquircleShape
                        ) {
                            Text(
                                "Cancel",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = { 
                                if (title.isNotBlank() && title != currentName) {
                                    onRename(title)
                                } else {
                                    onDismiss()
                                }
                            },
                            enabled = title.isNotBlank() && !isRenaming,
                            modifier = Modifier.weight(1f),
                            shape = SquircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            if (isRenaming) {
                                LoadingIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text(
                                    "Rename",
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


/**
 * Dialog to delete a playlist.
 * Styled with Material 3 Expressive aesthetics.
 */
@Composable
fun DeletePlaylistDialog(
    isVisible: Boolean,
    playlistTitle: String,
    isDeleting: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit
) {
    if (isVisible) {
        Dialog(
            onDismissRequest = { if (!isDeleting) onDismiss() }
        ) {
            Surface(
                shape = SquircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .size(48.dp)
                            .padding(bottom = 16.dp)
                    )

                    Text(
                        text = "Delete Playlist?",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    Text(
                        text = "Are you sure you want to delete \"$playlistTitle\"? This action cannot be undone.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 24.dp)
                    )

                    // Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isDeleting,
                            modifier = Modifier.weight(1f),
                            shape = SquircleShape
                        ) {
                            Text(
                                "Cancel", 
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = onDelete,
                            enabled = !isDeleting,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            shape = SquircleShape
                        ) {
                            if (isDeleting) {
                                LoadingIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onError
                                )
                            } else {
                                Text("Delete", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
