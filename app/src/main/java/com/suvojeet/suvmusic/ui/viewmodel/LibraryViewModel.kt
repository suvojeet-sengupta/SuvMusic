package com.suvojeet.suvmusic.ui.viewmodel

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.content.Context
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.core.model.Album
import com.suvojeet.suvmusic.core.model.Artist
import com.suvojeet.suvmusic.core.model.PlaylistDisplayItem
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.data.repository.DownloadRepository
import com.suvojeet.suvmusic.data.repository.RemoteAudioRepository
import com.suvojeet.suvmusic.core.domain.repository.LibraryRepository
import com.suvojeet.suvmusic.data.repository.LocalAudioRepository
import com.suvojeet.suvmusic.data.repository.YouTubeRepository
import com.suvojeet.suvmusic.player.MusicPlayer
import com.suvojeet.suvmusic.service.ImportStatus
import com.suvojeet.suvmusic.service.PlaylistImportService
import com.suvojeet.suvmusic.util.SpotifyImportHelper
import com.suvojeet.suvmusic.util.PlaylistImportHelper
import com.suvojeet.suvmusic.util.PlaylistExportHelper
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val playlists: List<PlaylistDisplayItem> = emptyList(),
    val userPlaylists: List<PlaylistDisplayItem> = emptyList(),
    val remotePlaylists: List<PlaylistDisplayItem> = emptyList(),
    val localSongs: List<Song> = emptyList(),
    val downloadedSongs: List<Song> = emptyList(),
    val likedSongs: List<Song> = emptyList(),
    val likedSongsCount: Int = 0,
    val libraryArtists: List<Artist> = emptyList(),
    val libraryAlbums: List<Album> = emptyList(),
    val savedAlbums: List<Album> = emptyList(),
    val localArtists: List<Artist> = emptyList(),
    val localAlbums: List<Album> = emptyList(),
    val localFolders: Map<String, List<Song>> = emptyMap(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val importState: ImportState = ImportState.Idle,
    val error: String? = null,
    val isLoggedIn: Boolean = false,
    val isSyncingLikedSongs: Boolean = false,
    val viewMode: LibraryViewMode = LibraryViewMode.GRID,
    val sortOption: LibrarySortOption = LibrarySortOption.DATE_ADDED,
    val librarySearchQuery: String = "",
    val selectedFilter: LibraryFilter = LibraryFilter.PLAYLISTS,
    val top50SongCount: Int = 0,
    val cachedSongCount: Int = 0
)

enum class LibraryViewMode {
    GRID, LIST
}

enum class LibrarySortOption {
    DATE_ADDED, NAME
}

enum class LibraryFilter(val title: String) {
    PLAYLISTS("Playlists"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FOLDERS("Folders")
}

sealed class ImportState {
    object Idle : ImportState()
    object Loading : ImportState()
    data class Processing(
        val currentSong: String,
        val currentArtist: String,
        val thumbnail: String?,
        val currentIndex: Int,
        val totalSongs: Int,
        val successCount: Int,
        val status: String // "Searching...", "Adding...", "Failed"
    ) : ImportState()
    data class Success(
        val successCount: Int,
        val totalCount: Int,
        val failedSongs: List<Pair<String, String>> = emptyList()
    ) : ImportState()
    data class Error(val message: String) : ImportState()
}

class LibraryViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: Context,
    private val youTubeRepository: YouTubeRepository,
    private val remoteAudioRepository: RemoteAudioRepository,
    private val localAudioRepository: LocalAudioRepository,
    private val downloadRepository: DownloadRepository,
    private val sessionManager: SessionManager,
    private val spotifyImportHelper: SpotifyImportHelper,
    private val playlistImportHelper: PlaylistImportHelper,
    private val libraryRepository: LibraryRepository,
    private val musicPlayer: MusicPlayer,
    private val workManager: androidx.work.WorkManager,
    private val cache: androidx.media3.datasource.cache.Cache,
    private val listeningHistoryDao: com.suvojeet.suvmusic.core.data.local.dao.ListeningHistoryDao
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()
    
    private var excludedPlaylists: Set<String> = emptySet()

    // Declared before init on purpose: the observers started in init can emit at once
    // (Main.immediate + hot flows), and a field declared further down was still null
    // then — opening Import (a second instance) crashed on rawPlaylists — and its
    // initializer later wiped whatever init had already stored.
    /** Unsorted, unfiltered source list — sort/search are presentation-only. */
    private var rawPlaylists: List<PlaylistDisplayItem> = emptyList()
    private var likedSongsJob: kotlinx.coroutines.Job? = null

    init {
        _uiState.update { it.copy(isLoggedIn = sessionManager.isLoggedIn()) }
        loadData()
        observeAuthState()
        observeDownloads()
        observeSyncedPlaylists()
        observeLibraryPlaylists()
        observeSavedAlbums()
        observeImportService()
        observeLikedSongs()
        observeSettings() // Renamed for broader scope
        schedulePeriodicSync()
    }

    /**
     * Authentication changes must refresh the remote playlist snapshot. Previously
     * the library loaded only during ViewModel creation, so logging out and back in
     * left the screen with an empty/stale remote list until the user manually
     * refreshed it. Local/imported playlists remain in the Room-backed userPlaylists
     * collection when the remote snapshot is cleared.
     */
    private fun observeAuthState() {
        viewModelScope.launch {
            var hasEmittedInitialState = false
            sessionManager.isLoggedInFlow
                .distinctUntilChanged()
                .collect { loggedIn ->
                    val cachedRemote = if (!loggedIn) {
                        sessionManager.getCachedLibraryPlaylistsSync()
                    } else {
                        emptyList()
                    }
                    _uiState.update { state ->
                        if (loggedIn) {
                            state.copy(isLoggedIn = true)
                        } else {
                            // Keep a read-only snapshot of the last account's remote
                            // playlists visible while signed out. Local/imported rows
                            // remain independently stored in Room and are merged too.
                            val combined = (cachedRemote + state.userPlaylists).distinctBy { it.id }
                            rawPlaylists = combined
                            state.copy(
                                isLoggedIn = false,
                                remotePlaylists = cachedRemote,
                                playlists = presentPlaylists(combined, state.sortOption, state.librarySearchQuery)
                            )
                        }
                    }
                    if (loggedIn && hasEmittedInitialState) {
                        loadData(forceRefresh = true)
                    }
                    hasEmittedInitialState = true
                }
        }
    }

    private fun observeSettings() {
        // Observe View Mode
        viewModelScope.launch {
            sessionManager.libraryViewModeFlow.collect { modeStr ->
                val mode = try { LibraryViewMode.valueOf(modeStr) } catch (e: Exception) { LibraryViewMode.GRID }
                _uiState.update { it.copy(viewMode = mode) }
            }
        }

        // Observe Duration Filter
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                sessionManager.filterLocalByDurationEnabledFlow,
                sessionManager.localDurationFilterThresholdFlow
            ) { enabled, threshold ->
                enabled to threshold
            }.collect {
                // Refresh local data when duration filter settings change
                loadLocalData()
            }
        }
    }

    private fun loadLocalData() {
        viewModelScope.launch {
            try {
                val local = localAudioRepository.getAllLocalSongs()
                val localAlbums = localAudioRepository.getAllLocalAlbums()
                val localArtists = localAudioRepository.getAllLocalArtists()
                val localFolders = local.groupBy { it.customFolderPath ?: "Root" }
                
                _uiState.update { it.copy(
                    localSongs = local,
                    localAlbums = localAlbums,
                    localArtists = localArtists,
                    localFolders = localFolders
                ) }
            } catch (e: Exception) { }
        }
    }

    private fun observeLikedSongs() {
        // Observe only the count for Library screen cards (lightweight)
        viewModelScope.launch {
            libraryRepository.getPlaylistSongCountFlow("LM").collect { count ->
                _uiState.update { it.copy(likedSongsCount = count) }
            }
        }
    }

    /**
     * Starts observing the full liked-songs list, which is only needed once the user
     * actually opens it.
     *
     * Guarded because the Songs filter calls this every time it is selected, and each call
     * used to launch another collector on a flow that never completes — so switching tabs
     * repeatedly piled up duplicate collectors for the lifetime of the screen.
     */
    fun loadLikedSongs() {
        if (likedSongsJob?.isActive == true) return
        likedSongsJob = viewModelScope.launch {
            libraryRepository.getCachedPlaylistSongsFlow("LM").collect { songs ->
                _uiState.update { it.copy(likedSongs = songs) }
            }
        }
    }


    private fun schedulePeriodicSync() {
        if (!sessionManager.isLoggedIn()) return
        
        val syncRequest = androidx.work.PeriodicWorkRequestBuilder<com.suvojeet.suvmusic.data.worker.LikedSongsSyncWorker>(
            15, java.util.concurrent.TimeUnit.MINUTES // Minimum interval
        )
            .setConstraints(
                androidx.work.Constraints.Builder()
                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                .build()
            )
            .build()

        workManager.enqueueUniquePeriodicWork(
            "LikedSongsPeriodicSync",
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            syncRequest
        )
    }

    private fun observeImportService() {
        viewModelScope.launch {
            PlaylistImportService.importState.collect { status ->
                val newState = when (status.state) {
                    ImportStatus.State.IDLE -> ImportState.Idle
                    ImportStatus.State.PREPARING -> ImportState.Loading
                    ImportStatus.State.PROCESSING -> ImportState.Processing(
                        currentSong = status.currentSong,
                        currentArtist = status.currentArtist,
                        thumbnail = status.thumbnail,
                        currentIndex = status.progress,
                        totalSongs = status.total,
                        successCount = status.successCount,
                        status = "Importing..."
                    )
                    ImportStatus.State.COMPLETED -> {
                        refresh()
                        ImportState.Success(
                            successCount = status.successCount, 
                            totalCount = status.total,
                            failedSongs = status.failedSongs
                        )
                    }
                    ImportStatus.State.ERROR -> ImportState.Error(status.error ?: "Unknown Error")
                    ImportStatus.State.CANCELLED -> ImportState.Error("Import Cancelled")
                }
                _uiState.update { it.copy(importState = newState) }
            }
        }
    }
    
    private fun observeDownloads() {
        viewModelScope.launch {
            downloadRepository.downloadedSongs.collect { songs ->
                _uiState.update { it.copy(downloadedSongs = songs) }
            }
        }
    }

    fun loadData(forceRefresh: Boolean = false, preloadedLikedSongs: List<Song>? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                loadLocalData()

                // Liked songs arrive through observeLikedSongs' flow, so there is nothing
                // to fetch for them here.

                // Device-side count needs no network; start it now instead of after the
                // remote fetch, which left the Cached tile on "0 songs" for a while.
                val cachedCountJob = launch { val _ = runCatching { loadCachedSongCount() } }

                if (sessionManager.isLoggedIn()) {
                    // Show the cached playlists first so the grid isn't empty while the
                    // network catches up.
                    val cachedPlaylists = sessionManager.getCachedLibraryPlaylistsSync()
                    if (cachedPlaylists.isNotEmpty()) {
                        setRemotePlaylists(cachedPlaylists)
                    }

                    fetchRemoteLibrary()
                }

                cachedCountJob.join()

                if (forceRefresh && sessionManager.isLoggedIn()) {
                    syncLikedSongs()
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message) }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    /**
     * Fetches the remote library sections concurrently, each isolated from the others.
     *
     * These used to run in sequence under a single try/catch, so one failing call (a
     * flaky artists fetch, say) skipped everything after it and blanked the rest of the
     * library. Now a section that fails simply keeps whatever it was already showing.
     */
    private suspend fun fetchRemoteLibrary() = kotlinx.coroutines.coroutineScope {
        launch { val _ = runCatching { youTubeRepository.repairUnknownPlaylistNames() } }
        val playlists = async { runCatching { youTubeRepository.getUserPlaylists(autoSave = false) }.getOrNull() }
        val artists = async { runCatching { youTubeRepository.getLibraryArtists() }.getOrNull() }
        val albums = async { runCatching { youTubeRepository.getLibraryAlbums() }.getOrNull() }
        val top50 = async { runCatching { youTubeRepository.getPlaylist("RTM", autoSave = false).songs.size }.getOrNull() }

        playlists.await()?.takeIf { it.isNotEmpty() }?.let { fresh -> setRemotePlaylists(fresh) }
        artists.await()?.takeIf { it.isNotEmpty() }?.let { fresh ->
            _uiState.update { it.copy(libraryArtists = fresh) }
        }
        albums.await()?.takeIf { it.isNotEmpty() }?.let { fresh ->
            _uiState.update { it.copy(libraryAlbums = fresh) }
        }
        top50.await()?.let { count ->
            _uiState.update { it.copy(top50SongCount = count) }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, error = null) }
            try {
                if (!youTubeRepository.isOnline()) {
                    _uiState.update { it.copy(error = "You're offline — showing saved library") }
                    return@launch
                }

                if (sessionManager.isLoggedIn()) {
                    syncLikedSongs() // Enqueues background work; doesn't block the refresh
                    fetchRemoteLibrary()
                }
                loadLocalData()
                loadCachedSongCount()
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Refresh failed: ${e.message}") }
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    /**
     * Albums the user saved with the heart button live in the Room library table and are
     * not part of the YouTube library fetch, so without this they were written and never
     * read back — the Albums tab simply never showed them.
     */
    private fun observeSavedAlbums() {
        viewModelScope.launch {
            libraryRepository.getSavedAlbums().collect { items ->
                val albums = items.map { item ->
                    Album(
                        id = item.id,
                        title = item.title,
                        artist = item.subtitle,
                        thumbnailUrl = item.thumbnailUrl
                    )
                }
                _uiState.update { it.copy(savedAlbums = albums) }
            }
        }
    }

    private fun observeLibraryPlaylists() {
        viewModelScope.launch {
            libraryRepository.getSavedPlaylists().collect { displayItems ->
                _uiState.update { state ->
                    // Combined list is always remote playlists + saved/local playlists from
                    // the DB, so a deletion in either place shows up straight away.
                    val combined = (state.remotePlaylists + displayItems).distinctBy { it.id }
                    rawPlaylists = combined
                    state.copy(
                        playlists = presentPlaylists(combined, state.sortOption, state.librarySearchQuery),
                        userPlaylists = displayItems
                    )
                }
            }
        }
    }

    /**
     * Publishes a new set of remote playlists and re-derives the visible list from it.
     *
     * Writing `remotePlaylists` alone wasn't enough: the visible list is only recomputed
     * when the saved-playlists flow emits, so freshly fetched YouTube playlists stayed
     * invisible until something happened to the local database.
     */
    private fun setRemotePlaylists(remote: List<PlaylistDisplayItem>) {
        _uiState.update { state ->
            val combined = (remote + state.userPlaylists).distinctBy { it.id }
            rawPlaylists = combined
            state.copy(
                remotePlaylists = remote,
                playlists = presentPlaylists(combined, state.sortOption, state.librarySearchQuery)
            )
        }
    }

    private fun observeSyncedPlaylists() {
        viewModelScope.launch {
            sessionManager.youtubeSyncExcludedPlaylistsFlow.collect { excluded ->
                excludedPlaylists = excluded
                _uiState.update { state ->
                    state.copy(playlists = presentPlaylists(rawPlaylists, state.sortOption, state.librarySearchQuery))
                }
            }
        }
    }


    private fun presentPlaylists(
        list: List<PlaylistDisplayItem>,
        sort: LibrarySortOption,
        query: String
    ): List<PlaylistDisplayItem> {
        val q = query.trim().lowercase()
        val synced = com.suvojeet.suvmusic.data.YouTubeSyncSelection.visible(list, excludedPlaylists)
        val filtered = if (q.isEmpty()) synced else synced.filter {
            it.name.lowercase().contains(q) || it.uploaderName.lowercase().contains(q)
        }
        return when (sort) {
            LibrarySortOption.NAME -> filtered.sortedBy { it.name.lowercase() }
            LibrarySortOption.DATE_ADDED -> filtered
        }
    }

    fun setLibrarySearchQuery(query: String) {
        _uiState.update {
            it.copy(
                librarySearchQuery = query,
                playlists = presentPlaylists(rawPlaylists, it.sortOption, query)
            )
        }
    }
    
    fun createPlaylist(title: String, description: String, isPrivate: Boolean, syncWithYt: Boolean, onComplete: () -> Unit) {
        viewModelScope.launch {
            try {
                val title = title.trim().replace(Regex("\\s+"), " ")
                if (title.isEmpty()) return@launch
                if (syncWithYt && sessionManager.canPushToYouTube()) {
                    val privacyStatus = if (isPrivate) "PRIVATE" else "PUBLIC"
                    val playlistId = youTubeRepository.createPlaylist(title, description.trim(), privacyStatus)
                    if (playlistId != null) {
                        // YouTube takes a while to list a new playlist; the library row
                        // makes it show up straight away.
                        libraryRepository.savePlaylist(
                            com.suvojeet.suvmusic.core.model.Playlist(
                                id = playlistId, title = title, author = "You",
                                thumbnailUrl = null, songs = emptyList()
                            )
                        )
                        refresh()
                    } else {
                        _uiState.update { it.copy(error = sessionManager.youTubeWriteError("Couldn't create the playlist on YouTube Music")) }
                    }
                } else {
                    // Create Local Playlist
                    val id = "local_" + java.util.UUID.randomUUID().toString()
                    val playlist = com.suvojeet.suvmusic.core.model.Playlist(
                        id = id, 
                        title = title, 
                        author = "You", 
                        thumbnailUrl = null, 
                        songs = emptyList()
                    )
                    libraryRepository.savePlaylist(playlist)
                    // Refresh local lists
                    refresh()
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Failed to create playlist: ${e.message}") }
            } finally {
                onComplete()
            }
        }
    }


    fun importPlaylist(url: String) {
        val context = appContext
        val intent = Intent(context, PlaylistImportService::class.java).apply {
            action = PlaylistImportService.ACTION_START
            putExtra(PlaylistImportService.EXTRA_URL, url)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun importM3U(uri: Uri) {
        val context = appContext
        val intent = Intent(context, PlaylistImportService::class.java).apply {
            action = PlaylistImportService.ACTION_START
            putExtra(PlaylistImportService.EXTRA_M3U_URI, uri)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun importCSV(uri: Uri) {
        val context = appContext
        val intent = Intent(context, PlaylistImportService::class.java).apply {
            action = PlaylistImportService.ACTION_START
            putExtra(PlaylistImportService.EXTRA_CSV_URI, uri)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun importSUV(uri: Uri) {
        val context = appContext
        val intent = Intent(context, PlaylistImportService::class.java).apply {
            action = PlaylistImportService.ACTION_START
            putExtra(PlaylistImportService.EXTRA_SUV_URI, uri)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun cancelImport() {
        val context = appContext
        val intent = Intent(context, PlaylistImportService::class.java).apply {
            action = PlaylistImportService.ACTION_CANCEL
        }
        context.startService(intent)
    }

    fun exportPlaylistToM3U(context: Context, playlistItem: com.suvojeet.suvmusic.core.model.PlaylistDisplayItem) {
        viewModelScope.launch {
            try {
                val fullPlaylist = youTubeRepository.getPlaylist(playlistItem.id)
                PlaylistExportHelper.exportPlaylistToM3U(context, fullPlaylist)
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Failed to export: ${e.message}") }
            }
        }
    }

    fun exportPlaylistToSUV(context: Context, playlistItem: com.suvojeet.suvmusic.core.model.PlaylistDisplayItem) {
        viewModelScope.launch {
            try {
                val fullPlaylist = youTubeRepository.getPlaylist(playlistItem.id)
                PlaylistExportHelper.exportPlaylistToSUV(context, fullPlaylist)
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Failed to export: ${e.message}") }
            }
        }
    }

    fun resetImportState() {
        cancelImport()
        _uiState.update { it.copy(importState = ImportState.Idle) }
    }

    fun downloadPlaylist(playlistItem: PlaylistDisplayItem) {
        viewModelScope.launch {
            try {
                val fullPlaylist = youTubeRepository.getPlaylist(playlistItem.id)
                downloadRepository.downloadPlaylist(fullPlaylist)
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Failed to download playlist: ${e.message}") }
            }
        }
    }

    /**
     * Local playlists are deleted from the database. A YouTube playlist the user owns is
     * deleted on YouTube Music (and its cached copy); one that was only saved to the
     * library is just removed from it. Judging by "has a library row" sent every opened
     * YouTube playlist down the local path, so deletes never reached YouTube.
     */
    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            try {
                if (playlistId.startsWith("local_")) {
                    libraryRepository.removePlaylist(playlistId)
                    refresh()
                    return@launch
                }

                val owned = sessionManager.isLoggedIn() &&
                    runCatching { youTubeRepository.getUserEditablePlaylists() }.getOrDefault(emptyList())
                        .any { it.id.removePrefix("VL") == playlistId.removePrefix("VL") }
                if (!owned) {
                    libraryRepository.removePlaylist(playlistId)
                    if (sessionManager.canPushToYouTube()) {
                        launch { val _ = runCatching { youTubeRepository.ratePlaylist(playlistId, "INDIFFERENT") } }
                    }
                    refresh()
                    return@launch
                }

                if (youTubeRepository.deletePlaylist(playlistId)) {
                    libraryRepository.removePlaylist(playlistId)
                    refresh()
                } else {
                    val message = sessionManager.youTubeWriteError("Failed to delete from YouTube Music")
                    _uiState.update { it.copy(error = message) }
                }
            } catch (e: Exception) {
                 _uiState.update { it.copy(error = "Failed to delete: ${e.message}") }
            }
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        val name = newName.trim().replace(Regex("\\s+"), " ")
        if (name.isBlank()) return
        viewModelScope.launch {
            try {
                val isLocal = playlistId.startsWith("local_")
                val success = if (isLocal) {
                    libraryRepository.updatePlaylistName(playlistId, name)
                    true
                } else {
                    youTubeRepository.renamePlaylist(playlistId, name).also { renamed ->
                        // Keep the cached row in step so the old name doesn't flash back.
                        if (renamed && libraryRepository.getPlaylistById(playlistId) != null) {
                            libraryRepository.updatePlaylistName(playlistId, name)
                        }
                    }
                }

                if (success) {
                    refresh()
                } else {
                    val message = sessionManager.youTubeWriteError("Failed to rename playlist")
                    _uiState.update { it.copy(error = message) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Failed to rename: ${e.message}") }
            }
        }
    }

    fun shufflePlay(playlistId: String) {
        viewModelScope.launch {
            try {
                // Prioritize local playlist data
                val localSongs = libraryRepository.getCachedPlaylistSongs(playlistId)
                val playlist = if (localSongs.isNotEmpty()) {
                    val item = libraryRepository.getPlaylistById(playlistId)
                    com.suvojeet.suvmusic.core.model.Playlist(
                        id = playlistId,
                        title = item?.title ?: "Playlist",
                        author = item?.subtitle ?: "You",
                        thumbnailUrl = item?.thumbnailUrl,
                        songs = localSongs
                    )
                } else {
                    youTubeRepository.getPlaylist(playlistId)
                }

                if (playlist.songs.isNotEmpty()) {
                    val shuffled = playlist.songs.shuffled()
                    musicPlayer.playSong(shuffled.first(), shuffled, 0, true)
                }
            } catch (e: Exception) { }
        }
    }

    /**
     * Loads a library playlist's songs (local cache first, then YouTube) and hands them
     * to [onReady] to seed its radio, together with the playlist id for YouTube's own
     * playlist station.
     */
    fun loadPlaylistForRadio(playlistId: String, onReady: (List<Song>, String?) -> Unit) {
        viewModelScope.launch {
            val songs = try {
                libraryRepository.getCachedPlaylistSongs(playlistId)
                    .ifEmpty { youTubeRepository.getPlaylist(playlistId).songs }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            if (songs.isEmpty()) {
                com.suvojeet.suvmusic.util.SnackbarUtil.showMessage("Couldn't load this playlist to start its radio")
            } else {
                onReady(songs, playlistId)
            }
        }
    }

    fun playNext(playlistId: String) {
         viewModelScope.launch {
            try {
                val localSongs = libraryRepository.getCachedPlaylistSongs(playlistId)
                val songs = if (localSongs.isNotEmpty()) localSongs else youTubeRepository.getPlaylist(playlistId).songs
                musicPlayer.playNext(songs)
            } catch (e: Exception) { }
        }
    }

    fun addToQueue(playlistId: String) {
         viewModelScope.launch {
            try {
                val localSongs = libraryRepository.getCachedPlaylistSongs(playlistId)
                val songs = if (localSongs.isNotEmpty()) localSongs else youTubeRepository.getPlaylist(playlistId).songs
                musicPlayer.addToQueue(songs)
            } catch (e: Exception) { }
        }
    }

    fun syncLikedSongs() {
        if (!sessionManager.isLoggedIn()) return
        
        _uiState.update { it.copy(isSyncingLikedSongs = true) }
        
        val syncRequest = androidx.work.OneTimeWorkRequestBuilder<com.suvojeet.suvmusic.data.worker.LikedSongsSyncWorker>()
            .setExpedited(androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        workManager.enqueueUniqueWork(
            "LikedSongsValidSync",
            androidx.work.ExistingWorkPolicy.REPLACE,
            syncRequest
        )
        
        // We can listen to the work status if needed, but for now we just rely on Flow updates
        // To update the spinner, we could observe the WorkInfo, but for simplicity
        // in this step, let's just reset the spinner after a delay or separate observer.
        // Actually, let's keep it simple: UI already observes Flow. 
        // We'll set isSyncing to false after a short delay since the real work is background.
        // Or better, observe the work status.
        viewModelScope.launch {
            workManager.getWorkInfoByIdFlow(syncRequest.id).collect { workInfo ->
                if (workInfo != null && workInfo.state.isFinished) {
                     _uiState.update { it.copy(isSyncingLikedSongs = false) }
                }
            }
        }
    }

    fun setViewMode(mode: LibraryViewMode) {
        viewModelScope.launch {
            sessionManager.setLibraryViewMode(mode.name)
            _uiState.update { it.copy(viewMode = mode) }
        }
    }

    fun setSortOption(option: LibrarySortOption) {
        _uiState.update {
            it.copy(
                sortOption = option,
                playlists = presentPlaylists(rawPlaylists, option, it.librarySearchQuery)
            )
        }
    }

    fun setFilter(filter: LibraryFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
        if (filter == LibraryFilter.SONGS) {
            loadLikedSongs()
        }
    }

    private suspend fun loadCachedSongCount() {
        val count = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val allKeys = cache.keys
            val allHistory = listeningHistoryDao.getAllHistory()
            val historyIds = allHistory.map { it.songId }.toSet()
            
            val cachedIds = mutableSetOf<String>()
            
            for (key in allKeys) {
                val songId = key.removePrefix("audio_").removePrefix("video_").substringBefore("_")
                if (historyIds.contains(songId)) {
                    cachedIds.add(songId)
                }
            }
            
            // Also include downloaded songs
            val downloadedIds = downloadRepository.downloadedSongs.value.map { it.id }
            cachedIds.addAll(downloadedIds)
            
            cachedIds.size
        }
        _uiState.update { it.copy(cachedSongCount = count) }
    }
}