package com.suvojeet.suvmusic.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvojeet.suvmusic.core.domain.repository.LibraryRepository
import com.suvojeet.suvmusic.core.model.Playlist
import com.suvojeet.suvmusic.core.model.PlaylistDisplayItem
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.data.repository.YouTubeRepository
import com.suvojeet.suvmusic.data.repository.youtube.playlist.AddToPlaylistResult
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where a new playlist is created. */
enum class PlaylistDestination { YOUTUBE_MUSIC, DEVICE }

/** Shown when some of the songs being added are already in the chosen playlist. */
data class DuplicatePrompt(
    val playlistId: String,
    val playlistName: String,
    val songs: List<Song>,
    val duplicates: List<Song>
) {
    val allDuplicates: Boolean get() = duplicates.size >= songs.distinctBy { it.id }.size
}

data class PlaylistManagementUiState(
    val userPlaylists: List<PlaylistDisplayItem> = emptyList(),
    /** Playlists that already hold every selected song (checkmark in the sheet). */
    val containingPlaylistIds: Set<String> = emptySet(),
    val isLoadingPlaylists: Boolean = false,
    val isCreatingPlaylist: Boolean = false,
    val isAddingSong: Boolean = false,
    /** The playlist an add is in flight for, so its row shows progress and taps are ignored. */
    val addingToPlaylistId: String? = null,
    val showAddToPlaylistSheet: Boolean = false,
    val showCreatePlaylistDialog: Boolean = false,
    val selectedSongs: List<Song> = emptyList(),
    val duplicatePrompt: DuplicatePrompt? = null,
    val isLoggedIn: Boolean = false,
    /** Signed in and allowed to write to YouTube Music. */
    val canCreateOnYouTube: Boolean = false,
    /** Shown inside the create dialog; the dialog stays open so nothing typed is lost. */
    val createError: String? = null,
    /** Bumped after every successful add or create, with the playlist it touched. */
    val lastChangedPlaylistId: String? = null,
    val changeVersion: Int = 0,
    val successMessage: String? = null,
    val errorMessage: String? = null,
    /** The failed action behind [errorMessage] can be retried with [PlaylistManagementViewModel.retryLastAction]. */
    val canRetry: Boolean = false
)

/**
 * ViewModel for managing playlist operations like creation and adding songs.
 * Separate from PlaylistViewModel which is for viewing a specific playlist.
 *
 * Works the same signed in or out: local ("local_…") playlists live in the library
 * database and always work, offline included; YouTube Music playlists are offered only
 * when the account can be written to.
 */
class PlaylistManagementViewModel @Inject constructor(
    private val youTubeRepository: YouTubeRepository,
    private val libraryRepository: LibraryRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlaylistManagementUiState())
    val uiState: StateFlow<PlaylistManagementUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var retryAction: (() -> Unit)? = null

    /**
     * Load the playlists songs can be added to: local ones, plus the user's own YouTube
     * Music playlists when signed in.
     */
    fun loadUserPlaylists() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            refreshAccountState()
            // Only show the spinner when there is nothing to show yet.
            _uiState.update { it.copy(isLoadingPlaylists = it.userPlaylists.isEmpty()) }
            val playlists = try {
                youTubeRepository.getUserEditablePlaylists()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value.userPlaylists
            }
            _uiState.update { it.copy(userPlaylists = playlists, isLoadingPlaylists = false) }
            refreshContaining()
        }
    }

    private suspend fun refreshContaining() {
        val state = _uiState.value
        val songs = state.selectedSongs
        if (songs.isEmpty() || state.userPlaylists.isEmpty()) {
            _uiState.update { it.copy(containingPlaylistIds = emptySet()) }
            return
        }
        val ids = state.userPlaylists.map { it.id }
        val containing = try {
            youTubeRepository.playlistsContainingAll(ids, songs)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptySet<String>()
        }
        _uiState.update { it.copy(containingPlaylistIds = containing) }
    }

    private suspend fun refreshAccountState() {
        val loggedIn = sessionManager.isLoggedIn()
        val canPush = try { sessionManager.canPushToYouTube() } catch (e: Exception) { false }
        _uiState.update { it.copy(isLoggedIn = loggedIn, canCreateOnYouTube = canPush) }
    }

    /**
     * Show the Add to Playlist sheet for a song.
     */
    fun showAddToPlaylistSheet(song: Song) {
        showAddToPlaylistSheet(listOf(song))
    }

    /**
     * Show the Add to Playlist sheet for multiple songs (selection mode, a whole album…).
     */
    fun showAddToPlaylistSheet(songs: List<Song>) {
        if (songs.isEmpty()) return
        _uiState.update {
            it.copy(
                showAddToPlaylistSheet = true,
                selectedSongs = songs,
                containingPlaylistIds = emptySet(),
                duplicatePrompt = null
            )
        }
        loadUserPlaylists()
    }

    /**
     * Opens the sheet for every song of a saved playlist (Library → playlist menu).
     */
    fun showAddToPlaylistSheetForPlaylist(playlistId: String) {
        viewModelScope.launch {
            val songs = try {
                libraryRepository.getCachedPlaylistSongs(playlistId).ifEmpty {
                    if (youTubeRepository.isLocalPlaylist(playlistId)) emptyList<Song>()
                    else youTubeRepository.getPlaylist(playlistId).songs
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList<Song>()
            }
            if (songs.isEmpty()) {
                _uiState.update { it.copy(errorMessage = "This playlist has no songs to add", canRetry = false) }
            } else {
                showAddToPlaylistSheet(songs)
            }
        }
    }

    /**
     * Hide the Add to Playlist sheet.
     */
    fun hideAddToPlaylistSheet() {
        _uiState.update {
            it.copy(
                showAddToPlaylistSheet = false,
                // Keep the songs while the create dialog still needs them.
                selectedSongs = if (it.showCreatePlaylistDialog) it.selectedSongs else emptyList(),
                duplicatePrompt = null
            )
        }
    }

    /**
     * Show the Create Playlist dialog. Opened from the sheet, the new playlist receives the
     * sheet's songs in the same step.
     */
    fun showCreatePlaylistDialog() {
        _uiState.update { it.copy(showCreatePlaylistDialog = true, createError = null) }
        viewModelScope.launch { refreshAccountState() }
    }

    /**
     * Hide the Create Playlist dialog.
     */
    fun hideCreatePlaylistDialog() {
        if (_uiState.value.isCreatingPlaylist) return
        _uiState.update {
            it.copy(
                showCreatePlaylistDialog = false,
                createError = null,
                selectedSongs = if (it.showAddToPlaylistSheet) it.selectedSongs else emptyList()
            )
        }
    }

    fun clearCreateError() {
        _uiState.update { it.copy(createError = null) }
    }

    /**
     * Kept for existing callers: `syncWithYt` picks YouTube Music, otherwise the device.
     */
    fun createPlaylist(title: String, description: String, isPrivate: Boolean, syncWithYt: Boolean) {
        createPlaylist(
            title = title,
            description = description,
            isPrivate = isPrivate,
            destination = if (syncWithYt) PlaylistDestination.YOUTUBE_MUSIC else PlaylistDestination.DEVICE
        )
    }

    /**
     * Create a playlist and, when it was opened from the sheet, add the sheet's songs to it.
     *
     * The name is trimmed and validated here; on failure the dialog stays open with the
     * reason so the user can retry or switch to the device.
     */
    fun createPlaylist(
        title: String,
        description: String,
        isPrivate: Boolean,
        destination: PlaylistDestination
    ) {
        if (_uiState.value.isCreatingPlaylist) return
        val name = title.trim().replace(WHITESPACE, " ")
        val about = description.trim()
        when {
            name.isEmpty() -> {
                _uiState.update { it.copy(createError = "Enter a name for the playlist") }
                return
            }
            name.length > MAX_TITLE_LENGTH -> {
                _uiState.update { it.copy(createError = "Keep the name under $MAX_TITLE_LENGTH characters") }
                return
            }
            about.length > MAX_DESCRIPTION_LENGTH -> {
                _uiState.update { it.copy(createError = "Keep the description under $MAX_DESCRIPTION_LENGTH characters") }
                return
            }
        }

        _uiState.update { it.copy(isCreatingPlaylist = true, createError = null) }
        viewModelScope.launch {
            val songs = _uiState.value.selectedSongs
            val onYouTube = destination == PlaylistDestination.YOUTUBE_MUSIC

            if (onYouTube) {
                val blocker = when {
                    !sessionManager.isLoggedIn() -> "Sign in to YouTube Music to create a synced playlist"
                    !sessionManager.canPushToYouTube() -> SessionManager.YOUTUBE_PULL_ONLY_MESSAGE
                    !youTubeRepository.isOnline() -> "You're offline. Create it on this device, or try again when you're back online"
                    else -> null
                }
                if (blocker != null) {
                    _uiState.update { it.copy(isCreatingPlaylist = false, createError = blocker) }
                    return@launch
                }
            }

            val playlistId: String? = try {
                if (onYouTube) {
                    youTubeRepository.createPlaylist(name, about, if (isPrivate) "PRIVATE" else "PUBLIC")
                } else {
                    "local_" + UUID.randomUUID().toString()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }

            if (playlistId == null) {
                _uiState.update {
                    it.copy(
                        isCreatingPlaylist = false,
                        createError = "Couldn't create the playlist on YouTube Music. Try again, or create it on this device"
                    )
                }
                return@launch
            }

            // Write the library row first so the playlist shows up in the Library and in
            // the sheet straight away — YouTube takes a while to list a new playlist.
            val saved = try {
                libraryRepository.savePlaylist(
                    Playlist(
                        id = playlistId,
                        title = name,
                        author = "You",
                        thumbnailUrl = songs.firstOrNull()?.thumbnailUrl,
                        songs = emptyList(),
                        description = about.takeIf { it.isNotEmpty() }
                    )
                )
                true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            if (!saved && !onYouTube) {
                _uiState.update {
                    it.copy(isCreatingPlaylist = false, createError = "Couldn't save the playlist on this device")
                }
                return@launch
            }

            val newItem = PlaylistDisplayItem(
                id = playlistId,
                name = name,
                url = "https://music.youtube.com/playlist?list=$playlistId",
                uploaderName = "You",
                thumbnailUrl = songs.firstOrNull()?.thumbnailUrl,
                songCount = 0
            )
            _uiState.update { state ->
                state.copy(userPlaylists = listOf(newItem) + state.userPlaylists.filterNot { it.id == playlistId })
            }

            if (songs.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isCreatingPlaylist = false,
                        showCreatePlaylistDialog = false,
                        lastChangedPlaylistId = playlistId,
                        changeVersion = it.changeVersion + 1,
                        successMessage = "Created \"$name\"",
                        errorMessage = null,
                        canRetry = false
                    )
                }
                return@launch
            }

            val result = try {
                youTubeRepository.addSongsToAnyPlaylist(playlistId, songs, isNewPlaylist = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AddToPlaylistResult.Failed("Couldn't add the songs")
            }
            val added = result.isSuccess
            val message = if (added) {
                val count = when (result) {
                    is AddToPlaylistResult.Added -> result.count
                    is AddToPlaylistResult.PartiallyAdded -> result.count
                    else -> 0
                }
                val what = when {
                    count == 1 && songs.size == 1 -> songs.first().title
                    count == 1 -> "1 song"
                    else -> "$count songs"
                }
                val missing = (result as? AddToPlaylistResult.Added)?.unavailable?.takeIf { it > 0 }
                    ?.let { " · $it not on YouTube Music" }.orEmpty()
                "Created \"$name\" and added $what$missing"
            } else {
                "Created \"$name\", but couldn't add the songs. ${result.describe(songs, name)}"
            }
            retryAction = if (!added) {
                { addToPlaylist(playlistId, name, songs, allowDuplicates = false) }
            } else null
            _uiState.update {
                it.copy(
                    isCreatingPlaylist = false,
                    showCreatePlaylistDialog = false,
                    showAddToPlaylistSheet = false,
                    selectedSongs = emptyList(),
                    userPlaylists = if (added) {
                        it.userPlaylists.map { p -> if (p.id == playlistId) p.copy(songCount = songs.size) else p }
                    } else it.userPlaylists,
                    lastChangedPlaylistId = playlistId,
                    changeVersion = it.changeVersion + 1,
                    successMessage = if (added) message else null,
                    errorMessage = if (!added) message else null,
                    canRetry = !added
                )
            }
        }
    }

    /**
     * Add selected songs to an existing playlist. Songs already in it are asked about
     * first; the rest go in as one batch with a single result message.
     */
    fun addSongsToPlaylist(playlistId: String) {
        val state = _uiState.value
        val songs = state.selectedSongs
        if (songs.isEmpty() || state.addingToPlaylistId != null) return
        val name = state.userPlaylists.firstOrNull { it.id == playlistId }?.name.orEmpty()

        _uiState.update { it.copy(addingToPlaylistId = playlistId, isAddingSong = true) }
        viewModelScope.launch {
            val duplicates = try {
                youTubeRepository.findSongsAlreadyInPlaylist(playlistId, songs).distinctBy { it.id }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList<Song>()
            }
            if (duplicates.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        addingToPlaylistId = null,
                        isAddingSong = false,
                        duplicatePrompt = DuplicatePrompt(playlistId, name, songs, duplicates)
                    )
                }
                return@launch
            }
            addToPlaylist(playlistId, name, songs, allowDuplicates = false)
        }
    }

    /** "Add anyway" in the duplicate prompt. */
    fun confirmAddDuplicates() {
        val prompt = _uiState.value.duplicatePrompt ?: return
        _uiState.update { it.copy(duplicatePrompt = null) }
        addToPlaylist(prompt.playlistId, prompt.playlistName, prompt.songs, allowDuplicates = true)
    }

    /** "Skip" in the duplicate prompt: adds only the songs not there yet. */
    fun skipDuplicates() {
        val prompt = _uiState.value.duplicatePrompt ?: return
        _uiState.update { it.copy(duplicatePrompt = null) }
        // Nothing new to add: leave the sheet open to pick another playlist.
        if (prompt.allDuplicates) {
            val where = prompt.playlistName.takeIf { it.isNotBlank() }?.let { "\"$it\"" } ?: "this playlist"
            _uiState.update { it.copy(successMessage = "Nothing added. Already in $where", canRetry = false) }
            return
        }
        addToPlaylist(prompt.playlistId, prompt.playlistName, prompt.songs, allowDuplicates = false)
    }

    fun dismissDuplicatePrompt() {
        _uiState.update { it.copy(duplicatePrompt = null) }
    }

    /**
     * Optimistic add: the sheet closes and the target's count and checkmark update at once;
     * if the write fails they're rolled back and the error offers a retry.
     */
    private fun addToPlaylist(
        playlistId: String,
        playlistName: String,
        songs: List<Song>,
        allowDuplicates: Boolean
    ) {
        val before = _uiState.value
        _uiState.update { state ->
            state.copy(
                addingToPlaylistId = playlistId,
                isAddingSong = true,
                showAddToPlaylistSheet = false,
                userPlaylists = state.userPlaylists.map {
                    if (it.id == playlistId) it.copy(songCount = it.songCount + songs.size) else it
                },
                containingPlaylistIds = state.containingPlaylistIds + playlistId
            )
        }

        viewModelScope.launch {
            val result = try {
                youTubeRepository.addSongsToAnyPlaylist(playlistId, songs, allowDuplicates)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AddToPlaylistResult.Failed("Couldn't add to the playlist")
            }
            val success = result.isSuccess
            val message = result.describe(songs, playlistName)

            if (success) {
                retryAction = null
                _uiState.update {
                    it.copy(
                        addingToPlaylistId = null,
                        isAddingSong = false,
                        selectedSongs = if (it.showCreatePlaylistDialog) it.selectedSongs else emptyList(),
                        lastChangedPlaylistId = playlistId,
                        changeVersion = it.changeVersion + 1,
                        successMessage = message,
                        errorMessage = null,
                        canRetry = false
                    )
                }
            } else {
                // "Already there" isn't worth retrying; a real failure is.
                val retryable = result is AddToPlaylistResult.Failed
                retryAction = if (retryable) {
                    { addToPlaylist(playlistId, playlistName, songs, allowDuplicates) }
                } else null
                _uiState.update {
                    it.copy(
                        addingToPlaylistId = null,
                        isAddingSong = false,
                        userPlaylists = before.userPlaylists,
                        containingPlaylistIds = before.containingPlaylistIds,
                        selectedSongs = if (it.showCreatePlaylistDialog) it.selectedSongs else emptyList(),
                        successMessage = if (!retryable) message else null,
                        errorMessage = if (retryable) message else null,
                        canRetry = retryable
                    )
                }
            }
        }
    }

    /** Re-runs the add that last failed (the "Retry" on the error message). */
    fun retryLastAction() {
        val action = retryAction ?: return
        if (_uiState.value.addingToPlaylistId != null) return
        retryAction = null
        action()
    }

    /**
     * Clear any messages.
     */
    fun clearMessages() {
        _uiState.update { it.copy(successMessage = null, errorMessage = null, canRetry = false) }
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")

        /** YouTube's own limits; local playlists follow them so a later sync can't fail. */
        const val MAX_TITLE_LENGTH = 150
        const val MAX_DESCRIPTION_LENGTH = 5000
    }
}
