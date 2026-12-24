package com.suvojeet.suvmusic.ui.viewmodel
import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvojeet.suvmusic.core.model.Playlist
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SortOrder
import com.suvojeet.suvmusic.core.model.SortType
import com.suvojeet.suvmusic.core.domain.repository.LibraryRepository
import com.suvojeet.suvmusic.data.repository.YouTubeRepository
import com.suvojeet.suvmusic.navigation.Destination
import com.suvojeet.suvmusic.util.PlaylistExportHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URLDecoder
import java.util.UUID
import javax.inject.Inject

data class PlaylistUiState(
    val playlist: Playlist? = null,
    val originalSongs: List<Song> = emptyList(),
    val sortType: SortType = SortType.CUSTOM,
    val sortOrder: SortOrder = SortOrder.ASCENDING,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val totalSongCount: Int? = null,
    val error: String? = null,
    val isEditable: Boolean = false,
    val isRenaming: Boolean = false,
    val isCreating: Boolean = false,
    val isDeleting: Boolean = false,
    val deleteSuccess: Boolean = false,
    val isLoggedIn: Boolean = false,
    val isSaved: Boolean = false,
    val userPlaylists: List<com.suvojeet.suvmusic.core.model.PlaylistDisplayItem> = emptyList(),
    val isLoadingPlaylists: Boolean = false,
    val showAddToPlaylistSheet: Boolean = false,
    val showCreatePlaylistDialog: Boolean = false,
    val isCreatingPlaylist: Boolean = false,
    val selectedSong: Song? = null,
    val selectedSongIds: Set<String> = emptySet(),
    val isSelectionMode: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null
) {
    val isUserPlaylist: Boolean
        get() = isEditable // Alias for clarity
}

class PlaylistViewModel @Inject constructor(
    private val youTubeRepository: YouTubeRepository,
    private val remoteAudioRepository: com.suvojeet.suvmusic.data.repository.RemoteAudioRepository,
    private val sessionManager: com.suvojeet.suvmusic.data.SessionManager,
    private val musicPlayer: com.suvojeet.suvmusic.player.MusicPlayer,
    private val downloadRepository: com.suvojeet.suvmusic.data.repository.DownloadRepository,
    private val localAudioRepository: com.suvojeet.suvmusic.data.repository.LocalAudioRepository,
    private val libraryRepository: LibraryRepository,
    private val cache: androidx.media3.datasource.cache.Cache,
    private val listeningHistoryDao: com.suvojeet.suvmusic.core.data.local.dao.ListeningHistoryDao,
    private val listeningHistoryRepository: com.suvojeet.suvmusic.data.repository.ListeningHistoryRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val playlistId: String = checkNotNull(savedStateHandle[Destination.Playlist.ARG_PLAYLIST_ID])
    private val initialName: String? = savedStateHandle.get<String>(Destination.Playlist.ARG_NAME)?.let { 
        try { URLDecoder.decode(it, "UTF-8").takeIf { decoded -> decoded.isNotBlank() } } catch (e: Exception) { null }
    }
    private val initialThumbnail: String? = savedStateHandle.get<String>(Destination.Playlist.ARG_THUMBNAIL)?.let {
        try { URLDecoder.decode(it, "UTF-8").takeIf { decoded -> decoded.isNotBlank() } } catch (e: Exception) { null }
    }
    
    private val _uiState = MutableStateFlow(PlaylistUiState())
    val uiState: StateFlow<PlaylistUiState> = _uiState.asStateFlow()

    private var localReorderJob: Job? = null
    private val remoteReorderMutex = Mutex()
    
    val batchProgress = downloadRepository.batchProgress

    init {
        viewModelScope.launch {
            // Load saved sort settings
            val sortTypeStr = sessionManager.getPlaylistSortType()
            val sortOrderAsc = sessionManager.getPlaylistSortOrder()
            val savedSortType = try { SortType.valueOf(sortTypeStr) } catch (e: Exception) { SortType.CUSTOM }
            val savedSortOrder = if (sortOrderAsc) SortOrder.ASCENDING else SortOrder.DESCENDING
            
            _uiState.update { it.copy(
                isLoggedIn = sessionManager.isLoggedIn(),
                sortType = savedSortType,
                sortOrder = savedSortOrder
            ) }

            // Show initial data from navigation immediately
            if (initialName != null || initialThumbnail != null) {
                _uiState.update {
                    it.copy(
                        playlist = Playlist(
                            id = playlistId,
                            title = initialName ?: "Loading...",
                            author = "",
                            thumbnailUrl = initialThumbnail,
                            songs = emptyList()
                        ),
                        isLoading = true
                    )
                }
            }
            loadPlaylist()
            observePlaylistChanges()
        }
        checkLibraryStatus()
    }

    private fun observePlaylistChanges() {
        if (playlistId.startsWith("local_") || playlistId == "LM" || playlistId == "CACHED_ALL") {
            viewModelScope.launch {
                libraryRepository.getCachedPlaylistSongsFlow(playlistId).collect { songs ->
                    if (localReorderJob?.isActive == true) return@collect
                    if (songs == _uiState.value.originalSongs) return@collect

                    _uiState.update { state ->
                        val updatedPlaylist = state.playlist?.copy(songs = songs)
                        state.copy(
                            playlist = updatedPlaylist,
                            originalSongs = songs
                        )
                    }
                    applySort()
                }            }
        }
    }

    private fun checkLibraryStatus() {
        viewModelScope.launch {
            libraryRepository.isPlaylistSaved(playlistId).collect { isSaved ->
                _uiState.update { it.copy(isSaved = isSaved) }
            }
        }
    }

    fun toggleSaveToLibrary() {
        viewModelScope.launch {
            val playlist = _uiState.value.playlist ?: return@launch
            val isCurrentlySaved = _uiState.value.isSaved
            
            // Sync with YouTube if logged in
            if (sessionManager.isLoggedIn()) {
                val rating = if (isCurrentlySaved) "INDIFFERENT" else "LIKE"
                launch {
                    youTubeRepository.ratePlaylist(playlist.id, rating)
                }
            }

            if (isCurrentlySaved) {
                libraryRepository.removePlaylist(playlist.id)
            } else {
                libraryRepository.savePlaylist(playlist)
            }
        }
    }

    /**
     * Public refresh method for pull-to-refresh and post-modification reloads.
     */
    fun refreshPlaylist() {
        // One load at a time: an older load still paging would otherwise overwrite
        // this one's newer result (e.g. bring back a song that was just removed).
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                loadPlaylistInternal()
            } finally {
                _uiState.update { it.copy(isRefreshing = false, isLoadingMore = false) }
            }
        }
    }

    private var loadJob: Job? = null

    private fun loadPlaylist() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                loadPlaylistInternal()
            } finally {
                _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    private suspend fun loadPlaylistInternal() {
        // Fast Load Strategy: Show local version from database first (if it exists)
        val localVersion = if (playlistId != "CACHED_ALL" && playlistId != "DEVICE_SONGS" && playlistId != "TOP_50" && playlistId != REPLAY_MIX_ID) {
             try {
                 val item = libraryRepository.getPlaylistById(playlistId)
                 val songs = libraryRepository.getCachedPlaylistSongs(playlistId)
                 if (songs.isNotEmpty() || item != null) {
                    Playlist(
                        id = playlistId,
                        title = item?.title ?: (if (playlistId == "LM") "Liked" else "Local Playlist"),
                        author = item?.subtitle ?: (if (playlistId == "LM") "You" else "You"),
                        thumbnailUrl = initialThumbnail ?: item?.thumbnailUrl ?: songs.firstOrNull()?.thumbnailUrl,
                        songs = songs
                    )
                 } else {
                     null
                 }
             } catch (e: Exception) { null }
        } else null

        if (localVersion != null) {
            _uiState.update { 
                it.copy(
                    playlist = localVersion,
                    originalSongs = localVersion.songs,
                    isLoading = false // Hide loader since we have some content
                )
            }
            applySort()
        }

        try {
            // Smart loading based on the playlist's OWN origin (its id), not the playback
            // source preference — HQ Audio only swaps playback, not where listings load from.
            val playlist = if (playlistId == "LM") {
                // Liked Songs - Load from local library (already handled above but for consistency)
                val songs = libraryRepository.getCachedPlaylistSongs("LM")
                Playlist(
                    id = "LM",
                    title = "Liked",
                    author = "You",
                    thumbnailUrl = initialThumbnail ?: songs.firstOrNull()?.thumbnailUrl,
                    songs = songs
                )
            } else if (localVersion != null && youTubeRepository.isLocalPlaylist(playlistId)) {
                // A playlist that only exists on this device: the database is the source.
                // YouTube playlists saved to the library also have a row, but that is just a
                // snapshot shown above while the fresh copy loads below.
                val songs = libraryRepository.getCachedPlaylistSongs(playlistId)
                localVersion.copy(songs = songs)
            } else if (playlistId == "CACHED_ALL") {
                // Cached Songs - Now including ALL cached items from player cache
                val songs = loadAllCachedSongs()
                Playlist(
                    id = "CACHED_ALL",
                    title = "Cached Songs",
                    author = "Local Device",
                    thumbnailUrl = initialThumbnail ?: songs.firstOrNull()?.thumbnailUrl,
                    songs = songs
                )
            } else if (playlistId == REPLAY_MIX_ID) {
                val songs = listeningHistoryRepository.replayMix()
                Playlist(
                    id = REPLAY_MIX_ID,
                    title = "Replay Mix",
                    author = "SuvMusic",
                    thumbnailUrl = songs.firstOrNull()?.thumbnailUrl,
                    songs = songs
                )
            } else if (playlistId == "TOP_50") {
                // My Top 50 (Mapped to Supermix RTM)
                val supermix = try {
                    youTubeRepository.getPlaylist("RTM")
                } catch (e: Exception) {
                    Playlist("TOP_50", "My Top 50", "YouTube Music", null, emptyList())
                }
                supermix.copy(
                    id = "TOP_50",
                    title = "My Top 50", // Override title
                    author = "You"
                )
            } else if (playlistId == "DEVICE_SONGS") {
                // Device Local Songs
                val songs = localAudioRepository.getAllLocalSongs()
                Playlist(
                    id = "DEVICE_SONGS",
                    title = "Device files",
                    author = "Local Storage",
                    thumbnailUrl = null,
                    songs = songs
                )
            } else {
                // Route by the playlist's OWN id: RemoteAudio (HQ) playlist ids are numeric,
                // YouTube ids are alphanumeric. A YouTube playlist must keep loading from
                // YouTube even under HQ Audio source — otherwise RemoteAudio can't resolve
                // it and the playlist shows 0 songs.
                val isRemotePlaylist = playlistId.toLongOrNull() != null
                if (playlistId.startsWith(com.suvojeet.suvmusic.data.repository.RemoteAudioRepository.ARTIST_SONGS_PREFIX)) {
                    // HQ artist → Top songs → See all: every song, paged from the HQ API.
                    val all = remoteAudioRepository.getArtistSongsPlaylist(playlistId)
                        ?: throw Exception("Failed to load artist songs")
                    all.copy(title = initialName ?: all.title)
                } else if (isRemotePlaylist) {
                    remoteAudioRepository.getPlaylist(playlistId) ?: throw Exception("Failed to load playlist from REMOTE")
                } else {
                    // Playlists always load from YouTube — HQ Audio source only swaps playback.
                    // Use getPlaylistFlow for staged loading.
                    try {
                        var emitted = false
                        youTubeRepository.getPlaylistFlow(playlistId, autoSave = true).collect { stagedPlaylist ->
                            emitted = true
                            val finalPlaylist = stagedPlaylist.copy(
                                title = if (stagedPlaylist.title == "Unknown Playlist" && initialName != null) initialName else stagedPlaylist.title,
                                thumbnailUrl = initialThumbnail ?: stagedPlaylist.thumbnailUrl,
                                author = stagedPlaylist.author.takeIf { it.isNotBlank() } ?: ""
                            )
                            
                            _uiState.update { 
                                it.copy(
                                    playlist = finalPlaylist,
                                    originalSongs = finalPlaylist.songs,
                                    totalSongCount = finalPlaylist.totalSongCount,
                                    isLoading = false,
                                    isLoadingMore = finalPlaylist.totalSongCount != null && finalPlaylist.songs.size < finalPlaylist.totalSongCount!!
                                )
                            }
                            applySort()
                        }
                        
                        if (!emitted) {
                            // Nothing came back (offline with no cache, private or deleted
                            // playlist). Without this the screen sat empty with no Retry.
                            throw IllegalStateException("Couldn't load this playlist")
                        }
                        
                        // Re-check editability now that we have author info
                        checkEditable()
                        return // Collected all, exit method
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    }
                }
            }
            
            // Merge with initial data (for one-shot loads like RemoteAudio or Local)
            val finalPlaylist = playlist.copy(
                title = if (playlist.title == "Unknown Playlist" && initialName != null) initialName else playlist.title,
                thumbnailUrl = initialThumbnail ?: playlist.thumbnailUrl,
                author = playlist.author.takeIf { it.isNotBlank() } ?: ""
            )
            
            _uiState.update { 
                it.copy(
                    playlist = finalPlaylist,
                    originalSongs = finalPlaylist.songs,
                    isLoading = false
                )
            }
            // Re-check editability now that we have author info
            checkEditable()
            // Re-apply current sort if any
            applySort()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only show error if we don't even have cached content. A playlist with a
            // library row but no songs (e.g. one just created) is empty, not broken.
            if (localVersion != null) checkEditable()
            if (_uiState.value.playlist == null ||
                (_uiState.value.playlist?.songs?.isEmpty() == true && localVersion == null)
            ) {
                _uiState.update { 
                    it.copy(
                        error = e.message,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun setSort(sortType: SortType) {
        _uiState.update { it.copy(sortType = sortType) }
        viewModelScope.launch {
            sessionManager.setPlaylistSortType(sortType.name)
        }
        applySort()
    }

    fun toggleSortOrder() {
        val nextOrder = if (_uiState.value.sortOrder == SortOrder.ASCENDING) SortOrder.DESCENDING else SortOrder.ASCENDING
        _uiState.update { it.copy(sortOrder = nextOrder) }
        viewModelScope.launch {
            sessionManager.setPlaylistSortOrder(nextOrder == SortOrder.ASCENDING)
        }
        applySort()
    }

    private fun applySort() {
        val state = _uiState.value
        val currentPlaylist = state.playlist ?: return
        val originalSongs = state.originalSongs
        
        if (state.sortType == SortType.CUSTOM) {
            _uiState.update { 
                it.copy(playlist = currentPlaylist.copy(songs = originalSongs))
            }
            return
        }

        val sortedSongs = when (state.sortType) {
            SortType.TRACK_NAME -> originalSongs.sortedBy { it.title.lowercase() }
            SortType.ARTIST_NAME -> originalSongs.sortedBy { it.artist.lowercase() }
            SortType.ALBUM_NAME -> originalSongs.sortedBy { it.album.lowercase() }
            SortType.PLAY_TIME -> originalSongs.sortedBy { it.duration }
            SortType.DATE_ADDED -> originalSongs.sortedBy { it.addedAt } 
            else -> originalSongs
        }

        val finalSongs = if (state.sortOrder == SortOrder.ASCENDING) sortedSongs else sortedSongs.reversed()

        _uiState.update { 
            it.copy(playlist = currentPlaylist.copy(songs = finalSongs))
        }
    }


    private fun checkEditable() {
        if (playlistId == REPLAY_MIX_ID) return
        viewModelScope.launch {
            try {
                // A library row alone does not make a playlist ours: saved YouTube playlists have one too.
                val isLocal = youTubeRepository.isLocalPlaylist(playlistId)
                val userPlaylists = youTubeRepository.getUserEditablePlaylists()
                val isYtEditable = userPlaylists.any { it.id == playlistId }
                
                // Fallback: If not in the "editable" list but uploader is "You", it's likely editable
                val playlistAuthor = _uiState.value.playlist?.author
                // Exact match: "contains You" also matched "YouTube Music" auto playlists.
                val isAuthorYou = playlistAuthor == "You" || playlistAuthor == "YouTube User"

                _uiState.update {
                    it.copy(isEditable = isLocal || isYtEditable || isAuthorYou || playlistId == "LM" || hasRemovableSongs())
                }
            } catch (e: Exception) {
                // If uploader is "You", still try to enable editing even if API check fails
                val playlistAuthor = _uiState.value.playlist?.author
                val isAuthorYou = playlistAuthor == "You" || playlistAuthor == "YouTube User"
                _uiState.update { it.copy(isEditable = isAuthorYou || playlistId == "LM" || hasRemovableSongs()) }
            }
        }
    }

    /**
     * Auto-generated playlists like My Top 50 aren't "owned" by anyone, so no ownership
     * check will ever mark them editable — but YouTube does hand out per-item removal
     * tokens for them, and the presence of those tokens is what says removal is allowed.
     */
    private fun hasRemovableSongs(): Boolean =
        _uiState.value.playlist?.songs?.any { it.removalFeedbackToken != null } == true

    fun createPlaylist(title: String, description: String, isPrivate: Boolean, syncWithYt: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCreatingPlaylist = true) }
            
            val song = _uiState.value.selectedSong
            try {
                val playlistId = if (syncWithYt && sessionManager.canPushToYouTube()) {
                    val privacyStatus = if (isPrivate) "PRIVATE" else "PUBLIC"
                    youTubeRepository.createPlaylist(title, description, privacyStatus)
                } else {
                    // Create Local Playlist
                    val id = "local_" + UUID.randomUUID().toString()
                    val playlist = Playlist(
                        id = id, 
                        title = title, 
                        author = "You", 
                        thumbnailUrl = song?.thumbnailUrl, 
                        songs = emptyList()
                    )
                    libraryRepository.savePlaylist(playlist)
                    id
                }

                if (playlistId != null && song != null) {
                    if (syncWithYt && sessionManager.canPushToYouTube()) {
                        youTubeRepository.addSongToPlaylist(playlistId, song.id)
                    } else {
                        libraryRepository.addSongToPlaylist(playlistId, song)
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Failed to create playlist: ${e.message}") }
            } finally {
                _uiState.update { it.copy(isCreatingPlaylist = false) }
                hideCreatePlaylistDialog()
            }
        }
    }

    fun updatePlaylistThumbnail(thumbnailUrl: String?) {
        if (!playlistId.startsWith("local_")) return

        viewModelScope.launch {
            try {
                libraryRepository.updatePlaylistThumbnail(playlistId, thumbnailUrl)
                _uiState.update { state ->
                    state.copy(
                        playlist = state.playlist?.copy(thumbnailUrl = thumbnailUrl),
                        successMessage = "Playlist cover updated"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Failed to update playlist cover") }
            }
        }
    }

    fun renamePlaylist(newName: String) {
        if (newName.isBlank()) return
        
        viewModelScope.launch {
            _uiState.update { it.copy(isRenaming = true) }
            
            // Only "local_" playlists live solely in the database. Opened YouTube playlists
            // also have a library row, and treating that as "local" renamed only the cache.
            val name = newName.trim().replace(Regex("\\s+"), " ")
            val isLocal = youTubeRepository.isLocalPlaylist(playlistId) || playlistId == "LM"
            val success = if (isLocal) {
                try {
                    libraryRepository.updatePlaylistName(playlistId, name)
                    true
                } catch (e: Exception) {
                    false
                }
            } else {
                youTubeRepository.renamePlaylist(playlistId, name).also { renamed ->
                    if (renamed) {
                        runCatching {
                            if (libraryRepository.getPlaylistById(playlistId) != null) {
                                libraryRepository.updatePlaylistName(playlistId, name)
                            }
                        }
                    }
                }
            }
            
            if (success) {
                // Refresh data to show new name
                loadPlaylist()
            } else {
                val message = sessionManager.youTubeWriteError("Failed to rename playlist")
                _uiState.update { it.copy(error = message) }
            }
            _uiState.update { it.copy(isRenaming = false) }
        }
    }

    fun reorderSong(fromIndex: Int, toIndex: Int) {
        val currentPlaylist = _uiState.value.playlist ?: return
        val songs = currentPlaylist.songs.toMutableList()
        if (fromIndex !in songs.indices || toIndex !in songs.indices) return
        
        // Optimistic update
        val movedSong = songs.removeAt(fromIndex)
        songs.add(toIndex, movedSong)
        
        _uiState.update { 
            it.copy(
                playlist = currentPlaylist.copy(songs = songs),
                originalSongs = songs // Update originalSongs too so SortType.CUSTOM respects it
            )
        }
        
        val isLocalId = playlistId.startsWith("local_") || playlistId == "LM"
        if (isLocalId) {
            persistLocalOrder(songs)
            return
        }

        // Fair mutex taken before the first suspension keeps the per-step moves in drag order.
        viewModelScope.launch {
            remoteReorderMutex.withLock {
                // Keep the cached copy's order in step, then still sync to YouTube: an
                // opened YouTube playlist has a library row too, which used to stop here.
                if (libraryRepository.getPlaylistById(playlistId) != null) {
                    persistLocalOrder(songs)
                }
                if (!sessionManager.isLoggedIn()) return@withLock
                if (sessionManager.isYouTubePullOnlyEnabled()) {
                    _uiState.update { it.copy(errorMessage = com.suvojeet.suvmusic.data.SessionManager.YOUTUBE_PULL_ONLY_MESSAGE) }
                    return@withLock
                }

                val setVideoId = movedSong.setVideoId ?: return@withLock
                val predecessorId = if (toIndex > 0) songs[toIndex - 1].setVideoId else null
                youTubeRepository.moveSongInPlaylist(playlistId, setVideoId, predecessorId)
            }
        }
    }

    // A drag fires one reorder per row crossed; writing each step lets the DB flow
    // echo stale intermediate orders back into the list mid-drag, so only the
    // settled order is written.
    private fun persistLocalOrder(songs: List<Song>) {
        localReorderJob?.cancel()
        localReorderJob = viewModelScope.launch {
            delay(600)
            libraryRepository.replacePlaylistSongs(playlistId, songs)
        }
    }

    fun deletePlaylist() {
        viewModelScope.launch {
            _uiState.update { it.copy(isDeleting = true) }
            
            // See renamePlaylist: a library row alone doesn't make a YouTube playlist local.
            val isLocal = youTubeRepository.isLocalPlaylist(playlistId) || playlistId == "LM"
            val success = if (isLocal) {
                try {
                    libraryRepository.removePlaylist(playlistId)
                    true
                } catch (e: Exception) {
                    false
                }
            } else {
                val ytSuccess = youTubeRepository.deletePlaylist(playlistId)
                if (ytSuccess) {
                    libraryRepository.removePlaylist(playlistId)
                }
                ytSuccess
            }
            
            val deleteError = if (!success) sessionManager.youTubeWriteError("Failed to delete playlist") else null
            _uiState.update { 
                it.copy(
                    isDeleting = false, 
                    deleteSuccess = success,
                    error = deleteError
                ) 
            }
        }
    }

    fun playNext(songs: List<Song>) {
        musicPlayer.playNext(songs)
    }

    fun addToQueue(songs: List<Song>) {
        musicPlayer.addToQueue(songs)
    }

    fun playNext(song: Song) {
        musicPlayer.playNext(listOf(song))
    }

    fun addToQueue(song: Song) {
        musicPlayer.addToQueue(listOf(song))
    }

    fun downloadPlaylist(playlist: Playlist) {
        viewModelScope.launch {
            downloadRepository.downloadPlaylist(playlist)
        }
    }

    fun downloadSong(song: Song) {
        viewModelScope.launch {
            downloadRepository.downloadSong(song)
        }
    }
    
    fun exportPlaylistToM3U(context: android.content.Context) {
        val playlist = _uiState.value.playlist ?: return
        PlaylistExportHelper.exportPlaylistToM3U(context, playlist)
    }

    fun exportPlaylistToSUV(context: android.content.Context) {
        val playlist = _uiState.value.playlist ?: return
        PlaylistExportHelper.exportPlaylistToSUV(context, playlist)
    }
    
    fun addToPlaylist(song: Song) {
        showAddToPlaylistSheet(song)
    }

    // Add to Playlist management
    fun showAddToPlaylistSheet(song: Song) {
        _uiState.update { 
            it.copy(
                showAddToPlaylistSheet = true,
                selectedSong = song
            )
        }
        loadUserPlaylists()
    }

    fun hideAddToPlaylistSheet() {
        _uiState.update { 
            it.copy(
                showAddToPlaylistSheet = false,
                selectedSong = null
            )
        }
    }

    private fun loadUserPlaylists() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPlaylists = true) }
            val playlists = youTubeRepository.getUserEditablePlaylists()
            _uiState.update { 
                it.copy(
                    userPlaylists = playlists,
                    isLoadingPlaylists = false
                )
            }
        }
    }

    fun addSongToPlaylist(targetPlaylistId: String) {
        val song = _uiState.value.selectedSong ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPlaylists = true) }

            val result = youTubeRepository.addSongsToAnyPlaylist(targetPlaylistId, listOf(song))
            val success = result.isSuccess
            val message = result.describe(listOf(song))

            _uiState.update {
                it.copy(
                    isLoadingPlaylists = false,
                    showAddToPlaylistSheet = false,
                    selectedSong = null,
                    successMessage = if (success) message else null,
                    errorMessage = if (!success) message else null
                )
            }

            // Reload if the song was added to the currently viewed playlist
            if (success && targetPlaylistId == playlistId) {
                refreshPlaylist()
            }
        }
    }

    fun showCreatePlaylistDialog() {
        _uiState.update { it.copy(showCreatePlaylistDialog = true) }
    }

    fun hideCreatePlaylistDialog() {
        _uiState.update { it.copy(showCreatePlaylistDialog = false) }
    }

    fun removeSongFromPlaylist(song: Song) {
        viewModelScope.launch {
            val success: Boolean
            val message: String

            if (isLocallyBackedPlaylist()) {
                success = try {
                    libraryRepository.removeSongFromPlaylist(playlistId, song.id)
                    true
                } catch (e: Exception) {
                    false
                }
                message = if (success) "Removed ${song.title} from playlist" else "Failed to remove ${song.title}"
            } else {
                val setVideoId = song.setVideoId
                when {
                    // Auto-generated playlists (My Top 50 and friends) reject the normal
                    // remove action, so their per-item feedback token is the only way out.
                    song.removalFeedbackToken != null &&
                        (youTubeRepository.isAutoGeneratedPlaylist(playlistId) || setVideoId == null) -> {
                        success = youTubeRepository.removeSongsFromAutoPlaylist(listOf(song))
                        message = if (success) "Removed ${song.title}" else sessionManager.youTubeWriteError("Couldn't remove ${song.title}")
                    }
                    setVideoId != null -> {
                        success = youTubeRepository.removeSongFromPlaylist(playlistId, setVideoId)
                        message = if (success) "Removed ${song.title} from playlist"
                        else sessionManager.youTubeWriteError("Failed to remove from YouTube playlist")
                    }
                    !youTubeRepository.isOnline() -> {
                        success = false
                        message = "You're offline. Connect to remove songs from YouTube Music playlists"
                    }
                    else -> {
                        success = false
                        message = "This playlist doesn't allow removing songs"
                    }
                }
                if (success) {
                    // Drop it from the cached copy too, or the local-first load shows it again.
                    runCatching { libraryRepository.removeSongFromPlaylist(playlistId, song.id) }
                }
            }

            if (success) {
                refreshPlaylist()
            }

            _uiState.update {
                it.copy(
                    successMessage = if (success) message else null,
                    errorMessage = if (!success) message else null
                )
            }
        }
    }

    /** Playlists whose songs live in the local database rather than on YouTube. */
    private fun isLocallyBackedPlaylist(): Boolean =
        playlistId.startsWith("local_") || playlistId == "LM" ||
            playlistId == "CACHED_ALL" || playlistId == "DEVICE_SONGS"

    fun clearMessages() {
        _uiState.update { it.copy(successMessage = null, errorMessage = null) }
    }

    fun toggleSongSelection(song: Song) {
        val id = song.setVideoId ?: song.id
        val currentSelected = _uiState.value.selectedSongIds.toMutableSet()
        
        if (currentSelected.contains(id)) {
            currentSelected.remove(id)
        } else {
            currentSelected.add(id)
        }
        
        _uiState.update { 
            it.copy(
                selectedSongIds = currentSelected,
                isSelectionMode = currentSelected.isNotEmpty()
            )
        }
    }

    fun clearSelection() {
        _uiState.update { 
            it.copy(
                selectedSongIds = emptySet(),
                isSelectionMode = false
            )
        }
    }

    fun moveSelectedSongs(toIndex: Int) {
        val selectedIds = _uiState.value.selectedSongIds
        if (selectedIds.isEmpty()) return
        
        val currentPlaylist = _uiState.value.playlist ?: return
        val songs = currentPlaylist.songs.toMutableList()
        
        // Find songs to move
        val songsToMove = songs.filter { (it.setVideoId ?: it.id) in selectedIds }
        
        // Remove them from current positions
        songs.removeAll(songsToMove)
        
        // Insert at target index
        val safeToIndex = toIndex.coerceIn(0, songs.size)
        songs.addAll(safeToIndex, songsToMove)
        
        _uiState.update { 
            it.copy(
                playlist = currentPlaylist.copy(songs = songs),
                originalSongs = songs // Update original as well for CUSTOM sort
            )
        }
        
        // If it's a remote playlist, we might need multiple API calls or a batch reorder
        // For now, let's at least update local state and clear selection
        viewModelScope.launch {
            // Note: Implementing batch move for YouTube might be complex, 
            // but for local playlists it's straightforward (already updated originalSongs)
            if (playlistId.startsWith("local_") || playlistId == "LM") {
                libraryRepository.replacePlaylistSongs(playlistId, songs)
            } else {
                // For YT, we might need to sync the whole order or use move multiple times
                // Simplest is to reload for now to ensure consistency with server
                // loadPlaylist() 
            }
        }
        clearSelection()
    }

    fun playNextSelectedSongs() {
        val selectedIds = _uiState.value.selectedSongIds
        val currentPlaylist = _uiState.value.playlist ?: return
        val selectedSongs = currentPlaylist.songs.filter { (it.setVideoId ?: it.id) in selectedIds }
        if (selectedSongs.isNotEmpty()) {
            musicPlayer.playNext(selectedSongs)
            clearSelection()
        }
    }

    fun addToQueueSelectedSongs() {
        val selectedIds = _uiState.value.selectedSongIds
        val currentPlaylist = _uiState.value.playlist ?: return
        val selectedSongs = currentPlaylist.songs.filter { (it.setVideoId ?: it.id) in selectedIds }
        if (selectedSongs.isNotEmpty()) {
            musicPlayer.addToQueue(selectedSongs)
            clearSelection()
        }
    }

    fun removeSelectedSongs() {
        val selectedIds = _uiState.value.selectedSongIds
        if (selectedIds.isEmpty()) return
        val selectedSongs = _uiState.value.playlist?.songs.orEmpty()
            .filter { (it.setVideoId ?: it.id) in selectedIds }

        viewModelScope.launch {
            val success = if (isLocallyBackedPlaylist()) {
                try {
                    selectedIds.forEach { songId ->
                        libraryRepository.removeSongFromPlaylist(playlistId, songId)
                    }
                    true
                } catch (e: Exception) {
                    false
                }
            } else {
                // Songs carrying a feedback token belong to an auto-generated playlist and
                // have to go through /feedback; the rest use the normal playlist edit.
                val byToken = selectedSongs.filter { it.removalFeedbackToken != null }
                val bySetVideoId = selectedSongs.mapNotNull { it.setVideoId }
                    .filter { it in selectedIds }

                val tokenRemoved = byToken.isEmpty() ||
                    youTubeRepository.removeSongsFromAutoPlaylist(byToken)
                val editRemoved = bySetVideoId.isEmpty() ||
                    youTubeRepository.removeSongsFromPlaylist(playlistId, bySetVideoId)

                (tokenRemoved && editRemoved && (byToken.isNotEmpty() || bySetVideoId.isNotEmpty())).also { removed ->
                    if (removed) {
                        runCatching {
                            selectedSongs.forEach { libraryRepository.removeSongFromPlaylist(playlistId, it.id) }
                        }
                    }
                }
            }

            if (success) {
                clearSelection()
                refreshPlaylist()
            } else {
                val message = sessionManager.youTubeWriteError("Couldn't remove the selected songs")
                _uiState.update { it.copy(errorMessage = message) }
            }
        }
    }

    private suspend fun loadAllCachedSongs(): List<Song> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val allKeys = cache.keys
        val allHistory = listeningHistoryDao.getAllHistory()
        val cachedSongs = mutableListOf<Song>()

        // Map history by song ID for fast lookup
        val historyMap = allHistory.associateBy { it.songId }

        for (key in allKeys) {
            // Keys can be direct songId or "audio_songId" or "video_songId"
            val songId = key.removePrefix("audio_").removePrefix("video_").substringBefore("_")
            
            val history = historyMap[songId]
            if (history != null) {
                // Verify if the resource is actually fully or substantially cached
                // For simplicity, we assume if the key exists, it's partially cached and playable
                val song = Song(
                    id = history.songId,
                    title = history.songTitle,
                    artist = history.artist,
                    album = history.album,
                    duration = history.duration,
                    thumbnailUrl = history.thumbnailUrl,
                    source = try { 
                        com.suvojeet.suvmusic.core.model.SongSource.valueOf(history.source) 
                    } catch (e: Exception) { 
                        com.suvojeet.suvmusic.core.model.SongSource.YOUTUBE 
                    },
                    localUri = history.localUri,
                    artistId = history.artistId
                )
                if (cachedSongs.none { it.id == song.id }) {
                    cachedSongs.add(song)
                }
            }
        }
        
        // Also include downloaded songs which might not be in player cache but are local
        val downloaded = downloadRepository.downloadedSongs.value
        downloaded.forEach { song ->
            if (cachedSongs.none { it.id == song.id }) {
                cachedSongs.add(song)
            }
        }

        cachedSongs.sortedByDescending { historyMap[it.id]?.lastPlayed ?: 0L }
    }
}

const val REPLAY_MIX_ID = "REPLAY_MIX"
