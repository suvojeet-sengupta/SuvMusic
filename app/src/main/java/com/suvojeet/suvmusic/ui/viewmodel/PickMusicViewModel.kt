package com.suvojeet.suvmusic.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvojeet.suvmusic.core.domain.repository.LibraryRepository
import com.suvojeet.suvmusic.core.model.Artist
import com.suvojeet.suvmusic.core.model.Playlist
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.data.repository.ListeningHistoryRepository
import com.suvojeet.suvmusic.data.repository.YouTubeRepository
import com.suvojeet.suvmusic.recommendation.QueueMixPolicy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the artist grid's current contents came from; drives the section label. */
enum class ArtistSource { LIBRARY, HISTORY, POPULAR, SEARCH }

data class ArtistListState(
    val artists: List<Artist> = emptyList(),
    val source: ArtistSource = ArtistSource.POPULAR,
    val isLoading: Boolean = true,
    /** True when the list could not be loaded at all (offline / request failed). */
    val isError: Boolean = false
)

class PickMusicViewModel @Inject constructor(
    private val repository: YouTubeRepository,
    private val libraryRepository: LibraryRepository,
    private val sessionManager: SessionManager,
    private val listeningHistoryRepository: ListeningHistoryRepository
) : ViewModel() {

    private val _artistList = MutableStateFlow(ArtistListState())
    val artistList: StateFlow<ArtistListState> = _artistList.asStateFlow()

    private val _selectedArtists = MutableStateFlow<List<Artist>>(emptyList())
    val selectedArtists: StateFlow<List<Artist>> = _selectedArtists.asStateFlow()

    private val _uiState = MutableStateFlow<PickMusicUiState>(PickMusicUiState.Selection)
    val uiState: StateFlow<PickMusicUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val isLoggedIn: Boolean get() = repository.isLoggedIn()

    /** Suggestions are cached so clearing the search box doesn't refetch them. */
    private var suggestions: ArtistListState? = null
    private var listJob: Job? = null
    private var createJob: Job? = null

    init {
        loadSuggestions()
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        val trimmed = query.trim()
        listJob?.cancel()
        if (trimmed.length < 2) {
            // Empty or a single character: show suggestions rather than stale results.
            val cached = suggestions
            if (cached != null) _artistList.value = cached else loadSuggestions()
            return
        }
        _artistList.update { it.copy(isLoading = true, isError = false) }
        listJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val results = safeCall { repository.searchArtists(trimmed) }
            _artistList.value = ArtistListState(
                artists = results.orEmpty().cleaned(),
                source = ArtistSource.SEARCH,
                isLoading = false,
                isError = results == null || (results.isEmpty() && !repository.isOnline())
            )
        }
    }

    fun retryList() {
        val query = _searchQuery.value
        if (query.trim().length >= 2) onSearchQueryChanged(query) else loadSuggestions()
    }

    private fun loadSuggestions() {
        listJob?.cancel()
        _artistList.value = ArtistListState(isLoading = true)
        listJob = viewModelScope.launch {
            val state = fetchSuggestions()
            if (!state.isError && state.artists.isNotEmpty()) suggestions = state
            _artistList.value = state
        }
    }

    /**
     * Library artists when signed in; otherwise artists from local listening history,
     * topped up with popular artists so a fresh install still has something to pick.
     */
    private suspend fun fetchSuggestions(): ArtistListState {
        val library = safeCall { repository.getLibraryArtists() }.orEmpty().cleaned()
        if (library.size >= MIN_SUGGESTIONS) {
            return ArtistListState(library, ArtistSource.LIBRARY, isLoading = false)
        }

        val fromHistory = safeCall { artistsFromHistory() }.orEmpty()
        val popular = if (library.size + fromHistory.size < MIN_SUGGESTIONS) {
            safeCall { repository.searchArtists("Top artists") }.orEmpty()
        } else {
            emptyList()
        }

        val combined = (library + fromHistory + popular).cleaned()
        val source = when {
            library.isNotEmpty() -> ArtistSource.LIBRARY
            fromHistory.isNotEmpty() -> ArtistSource.HISTORY
            else -> ArtistSource.POPULAR
        }
        return ArtistListState(
            artists = combined,
            source = source,
            isLoading = false,
            isError = combined.isEmpty()
        )
    }

    /** Resolves the most-played artist names from history to real artist entries. */
    private suspend fun artistsFromHistory(): List<Artist> = coroutineScope {
        val names = listeningHistoryRepository.getTopArtists(HISTORY_ARTIST_LIMIT * 2)
            .map { QueueMixPolicy.primaryArtist(it.artist) }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(HISTORY_ARTIST_LIMIT)
        names.map { name ->
            async {
                safeCall { repository.searchArtists(name) }
                    ?.firstOrNull { it.name.equals(name, ignoreCase = true) }
            }
        }.awaitAll().filterNotNull()
    }

    fun toggleSelection(artist: Artist) {
        _selectedArtists.update { current ->
            when {
                current.any { it.id == artist.id } -> current.filterNot { it.id == artist.id }
                current.size >= MAX_ARTISTS -> current
                else -> current + artist
            }
        }
    }

    fun clearSelection() {
        _selectedArtists.value = emptyList()
    }

    fun createMix() {
        // Guards against double taps: one build at a time, and only from the picker or error screen.
        if (createJob?.isActive == true) return
        val state = _uiState.value
        if (state !is PickMusicUiState.Selection && state !is PickMusicUiState.Error) return
        val artists = _selectedArtists.value
        if (artists.isEmpty()) return

        _uiState.value = PickMusicUiState.Loading(artistCount = artists.size)
        createJob = viewModelScope.launch {
            val songs = buildMix(artists)
            if (songs.isEmpty()) {
                _uiState.value = PickMusicUiState.Error(
                    if (repository.isOnline()) "Couldn't find songs for these artists. Try picking different ones."
                    else "You're offline. Connect to the internet and try again."
                )
                return@launch
            }

            val name = "Mix of " + artists.take(3).joinToString { it.name } +
                if (artists.size > 3) " and more" else ""
            val description = "Made in SuvMusic on " +
                SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date())
            val saved = savePlaylist(name, description, songs)

            _uiState.value = PickMusicUiState.Success(
                songs = songs,
                playlistId = saved?.first,
                playlistName = name,
                thumbnailUrl = songs.firstOrNull()?.thumbnailUrl,
                savedToYouTube = saved?.second == true
            )
        }
    }

    fun cancelCreate() {
        createJob?.cancel()
        createJob = null
        _uiState.value = PickMusicUiState.Selection
    }

    fun resetState() {
        if (createJob?.isActive == true) return
        _uiState.value = PickMusicUiState.Selection
    }

    /**
     * Fetches each artist's songs in parallel, then interleaves them so the queue
     * alternates between artists instead of playing one artist's block after another.
     */
    private suspend fun buildMix(artists: List<Artist>): List<Song> = coroutineScope {
        val perArtist = (TARGET_MIX_SIZE / artists.size).coerceIn(MIN_PER_ARTIST, MAX_PER_ARTIST)
        val perArtistSongs: List<List<Song>> = artists.map { artist ->
            async {
                val songs = safeCall { repository.getArtistTopSongs(artist.name, artist.id) }.orEmpty()
                    .ifEmpty {
                        safeCall { repository.search("${artist.name} songs", YouTubeRepository.FILTER_SONGS) }.orEmpty()
                    }
                songs
                    .filter { it.id.isNotBlank() && !it.isMembersOnly }
                    // Official tracks before music videos, so de-duplication keeps the audio version.
                    .sortedBy { it.isVideo }
                    .distinctBy { it.id }
                    .distinctBy { dedupeKey(it) }
                    .take(perArtist * 2)
                    .shuffled()
                    .take(perArtist)
            }
        }.awaitAll()

        val seenIds = HashSet<String>()
        val seenKeys = HashSet<String>()
        val mix = ArrayList<Song>()
        val maxLen = perArtistSongs.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in perArtistSongs.shuffled()) {
                val song = list.getOrNull(i) ?: continue
                // Collaborations show up under several artists; keep only the first copy.
                if (song.id !in seenIds && dedupeKey(song) !in seenKeys) {
                    seenIds.add(song.id)
                    seenKeys.add(dedupeKey(song))
                    mix.add(song)
                }
            }
        }
        mix
    }

    /**
     * Saves to YouTube Music when signed in and syncing is allowed, otherwise (or if that
     * fails) as a local playlist. Returns the playlist id and whether it is on YouTube.
     */
    private suspend fun savePlaylist(name: String, description: String, songs: List<Song>): Pair<String, Boolean>? {
        val thumbnail = songs.firstOrNull()?.thumbnailUrl
        val canSync = safeCall { sessionManager.canPushToYouTube() } == true
        if (canSync) {
            val remoteId = safeCall { repository.createPlaylist(name, description, "PRIVATE") }
            if (remoteId != null) {
                safeCall { repository.addSongsToPlaylist(remoteId, songs.map { it.id }) }
                // Local copy so the playlist opens with its songs straight away.
                safeCall {
                    libraryRepository.savePlaylist(
                        Playlist(
                            id = remoteId,
                            title = name,
                            author = "You",
                            thumbnailUrl = thumbnail,
                            songs = songs,
                            description = description
                        )
                    )
                }
                return remoteId to true
            }
        }
        val localId = "local_" + UUID.randomUUID().toString()
        val savedLocally = safeCall {
            libraryRepository.savePlaylist(
                Playlist(
                    id = localId,
                    title = name,
                    author = "You",
                    thumbnailUrl = thumbnail,
                    songs = songs,
                    description = description
                )
            )
            true
        } == true
        return if (savedLocally) localId to false else null
    }

    private fun dedupeKey(song: Song): String =
        song.title.lowercase().substringBefore(" (").substringBefore(" [").trim() + "|" +
            QueueMixPolicy.primaryArtist(song.artist).lowercase()

    private fun List<Artist>.cleaned(): List<Artist> =
        filter { it.id.isNotBlank() && it.name.isNotBlank() }.distinctBy { it.id }

    private suspend fun <T> safeCall(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }

    companion object {
        const val MAX_ARTISTS = 10
        private const val SEARCH_DEBOUNCE_MS = 350L
        private const val MIN_SUGGESTIONS = 12
        private const val HISTORY_ARTIST_LIMIT = 9
        private const val TARGET_MIX_SIZE = 100
        private const val MIN_PER_ARTIST = 10
        private const val MAX_PER_ARTIST = 40
    }
}

sealed class PickMusicUiState {
    data object Selection : PickMusicUiState()
    data class Loading(val artistCount: Int) : PickMusicUiState()
    data class Error(val message: String) : PickMusicUiState()
    data class Success(
        val songs: List<Song>,
        /** Null only if the playlist could not be saved at all; the mix is still playable. */
        val playlistId: String?,
        val playlistName: String,
        val thumbnailUrl: String? = null,
        val savedToYouTube: Boolean = false
    ) : PickMusicUiState()
}
