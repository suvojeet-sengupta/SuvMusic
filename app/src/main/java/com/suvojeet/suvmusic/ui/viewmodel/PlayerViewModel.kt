package com.suvojeet.suvmusic.ui.viewmodel

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.core.model.DownloadState
import com.suvojeet.suvmusic.core.model.OutputDevice
import com.suvojeet.suvmusic.core.model.PlayerState
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.core.model.fromLocal
import com.suvojeet.suvmusic.core.model.ArtistCreditInfo
import com.suvojeet.suvmusic.core.model.VideoQuality
import com.suvojeet.suvmusic.data.repository.DownloadRepository
import com.suvojeet.suvmusic.data.repository.RemoteAudioRepository
import com.suvojeet.suvmusic.core.domain.repository.LibraryRepository
import com.suvojeet.suvmusic.data.repository.ListeningHistoryRepository
import com.suvojeet.suvmusic.data.repository.LyricsRepository
import com.suvojeet.suvmusic.data.repository.SponsorBlockRepository
import com.suvojeet.suvmusic.data.repository.SponsorSegment
import com.suvojeet.suvmusic.data.repository.YouTubeRepository
import com.suvojeet.suvmusic.player.MusicPlayer
import com.suvojeet.suvmusic.player.SleepTimerManager
import com.suvojeet.suvmusic.player.SleepTimerOption
import com.suvojeet.suvmusic.providers.lyrics.Lyrics
import com.suvojeet.suvmusic.providers.lyrics.LyricsProviderType
import com.suvojeet.suvmusic.recommendation.RecommendationEngine
import com.suvojeet.suvmusic.recommendation.QueueMix
import com.suvojeet.suvmusic.recommendation.SmartQueueManager
import com.suvojeet.suvmusic.util.SnackbarUtil
import com.suvojeet.suvmusic.service.DownloadService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import javax.inject.Inject

import com.suvojeet.suvmusic.discord.DiscordManager

private const val LIKED_PLAYLIST_ID = "LM"

class PlayerViewModel @Inject constructor(
    private val musicPlayer: MusicPlayer,
    private val downloadRepository: DownloadRepository,
    private val youTubeRepository: YouTubeRepository,
    private val remoteAudioRepository: RemoteAudioRepository,
    private val libraryRepository: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val sleepTimerManager: SleepTimerManager,
    private val sessionManager: SessionManager,
    private val recommendationEngine: RecommendationEngine,
    private val smartQueueManager: SmartQueueManager,
    private val sponsorBlockRepository: SponsorBlockRepository,
    private val listeningHistoryRepository: ListeningHistoryRepository,
    private val discordManager: DiscordManager,
    private val audioARManager: com.suvojeet.suvmusic.player.AudioARManager,
    private val spatialAudioProcessor: com.suvojeet.suvmusic.player.SpatialAudioProcessor,
    val aiEqualizerService: com.suvojeet.suvmusic.ai.AIEqualizerService,
    val listenTogetherManager: com.suvojeet.suvmusic.shareplay.ListenTogetherManager,
    @param:ApplicationContext private val context: Context
) : ViewModel() {
    
    val playerState: StateFlow<PlayerState> = musicPlayer.playerState

    // AI EQ Status for Player UI
    val isAIAutoModeEnabled = aiEqualizerService.isAutoModeEnabled
    val aiAutoStatus = aiEqualizerService.autoStatus
    val lastAIResult = aiEqualizerService.lastResult
    
    // Listen Together Syncing Status
    val listenTogetherBufferingUsers = listenTogetherManager.bufferingUsers
    
    // Stable player state that ignores frequent progress updates for UI optimization.
    // Optimization: Use a custom comparator to avoid emissions when only progress/buffer changes.
    val playbackInfo = musicPlayer.playerState.distinctUntilChanged { old, new ->
        old.currentSong?.id == new.currentSong?.id &&
        old.isPlaying == new.isPlaying &&
        old.shuffleEnabled == new.shuffleEnabled &&
        old.repeatMode == new.repeatMode &&
        old.isLoading == new.isLoading &&
        old.error == new.error &&
        old.videoQuality == new.videoQuality &&
        old.isVideoMode == new.isVideoMode &&
        old.playbackSpeed == new.playbackSpeed &&
        old.pitch == new.pitch &&
        old.activeAudioSource == new.activeAudioSource &&
        old.isSwitchingSource == new.isSwitchingSource
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = musicPlayer.playerState.value
    )
    
    private val _lyricsState = MutableStateFlow<Lyrics?>(null)
    val lyricsState: StateFlow<Lyrics?> = _lyricsState.asStateFlow()
    /** Lyrics as fetched, before the optional romanized line is added. */
    private var rawLyrics: Lyrics? = null
    private var romanizeLyrics = false
    
    private val _isFetchingLyrics = MutableStateFlow(false)
    val isFetchingLyrics: StateFlow<Boolean> = _isFetchingLyrics.asStateFlow()
    
    private val _pendingIntent = MutableStateFlow<PendingIntent?>(null)
    val pendingIntent = _pendingIntent.asStateFlow()

    fun consumePendingIntent() {
        _pendingIntent.value = null
    }
    
    // Lyrics Provider Selection
    private val _selectedLyricsProvider = MutableStateFlow(LyricsProviderType.AUTO)
    val selectedLyricsProvider: StateFlow<LyricsProviderType> = _selectedLyricsProvider.asStateFlow()

    // Remembers the user's MANUAL lyrics-provider choice per song id, so returning to a
    // song re-applies the source they picked instead of snapping back to AUTO every time.
    // Session-scoped + bounded (LRU, 100). AUTO means "no override" and isn't stored.
    private val lyricsProviderBySong =
        java.util.Collections.synchronizedMap(
            object : LinkedHashMap<String, LyricsProviderType>(16, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LyricsProviderType>): Boolean = size > 100
            }
        )

    private val _artistCredits = MutableStateFlow<List<ArtistCreditInfo>>(emptyList())
    val artistCredits: StateFlow<List<ArtistCreditInfo>> = _artistCredits.asStateFlow()

    private val _showMultipleArtistsDialog = MutableStateFlow(false)
    val showMultipleArtistsDialog: StateFlow<Boolean> = _showMultipleArtistsDialog.asStateFlow()

    // Dynamic Lyrics Providers State
    private val _enabledLyricsProviders = MutableStateFlow<Map<LyricsProviderType, Boolean>>(
        mapOf(
            LyricsProviderType.AUTO to true,
            LyricsProviderType.BETTER_LYRICS to true,
            LyricsProviderType.SIMP_MUSIC to true,
            LyricsProviderType.LRCLIB to true,
            LyricsProviderType.REMOTE to true,
            LyricsProviderType.YOUTUBE to true,
            LyricsProviderType.LOCAL to true
        )
    )
    val enabledLyricsProviders: StateFlow<Map<LyricsProviderType, Boolean>> = _enabledLyricsProviders.asStateFlow()

    private val _relatedSongsState = MutableStateFlow<List<Song>>(emptyList())
    val relatedSongsState: StateFlow<List<Song>> = _relatedSongsState.asStateFlow()

    private val _isFetchingRelated = MutableStateFlow(false)
    val isFetchingRelated: StateFlow<Boolean> = _isFetchingRelated.asStateFlow()

    private val _selectedRelatedIndices = MutableStateFlow<Set<Int>>(emptySet())
    val selectedRelatedIndices: StateFlow<Set<Int>> = _selectedRelatedIndices.asStateFlow()

    // UI Style Settings (Exposed as StateFlow to prevent flicker in PlayerScreen)
    val artworkShape: StateFlow<String> = sessionManager.artworkShapeFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = "ROUNDED_SQUARE"
        )
    
    val artworkSize: StateFlow<String> = sessionManager.artworkSizeFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = com.suvojeet.suvmusic.core.model.ArtworkSize.FULL.name
        )
    
    val seekbarStyle: StateFlow<String> = sessionManager.seekbarStyleFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = "M3E_WAVY"
        )

    val sponsorSegments: StateFlow<List<SponsorSegment>> = sponsorBlockRepository.currentSegments

    // Current song's download progress (0f..1f) — null when the current song is not downloading.
    val currentDownloadProgress: StateFlow<Float?> = combine(
        musicPlayer.playerState.map { it.currentSong?.id }.distinctUntilChanged(),
        downloadRepository.downloadProgress
    ) { id, progressMap -> id?.let { progressMap[it] } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    fun isLoggedIn(): Boolean = sessionManager.isLoggedIn()
    
    // Sleep Timer
    val sleepTimerOption: StateFlow<SleepTimerOption> = sleepTimerManager.currentOption
    val sleepTimerRemainingMs: StateFlow<Long?> = sleepTimerManager.remainingTimeMs
    
    fun setSleepTimer(option: SleepTimerOption, customMinutes: Int? = null) {
        sleepTimerManager.startTimer(option, customMinutes)
    }
    
    // Radio Mode State
    private val _isRadioMode = MutableStateFlow(false)
    val isRadioMode: StateFlow<Boolean> = _isRadioMode.asStateFlow()
    
    private val _queueMix = MutableStateFlow(QueueMix.ALL)
    val queueMix: StateFlow<QueueMix> = _queueMix.asStateFlow()

    private val _loadingQueueMix = MutableStateFlow<QueueMix?>(null)
    val loadingQueueMix: StateFlow<QueueMix?> = _loadingQueueMix.asStateFlow()

    private var queueMixJob: kotlinx.coroutines.Job? = null
    private var untunedUpcoming: List<Song>? = null

    private val _isLoadingMoreSongs = MutableStateFlow(false)
    val isLoadingMoreSongs: StateFlow<Boolean> = _isLoadingMoreSongs.asStateFlow()
    
    // MiniPlayer Visibility State
    private val _isMiniPlayerDismissed = MutableStateFlow(false)
    val isMiniPlayerDismissed: StateFlow<Boolean> = _isMiniPlayerDismissed.asStateFlow()

    // Mode Switching State (Audio <-> Video)
    private val _isSwitchingMode = MutableStateFlow(false)
    val isSwitchingMode: StateFlow<Boolean> = _isSwitchingMode.asStateFlow()

    // Fullscreen State (Video)
    private val _isFullScreen = MutableStateFlow(false)
    val isFullScreen: StateFlow<Boolean> = _isFullScreen.asStateFlow()
    
    // Player Sheet Expansion State
    private val _isPlayerExpanded = MutableStateFlow(false)
    val isPlayerExpanded: StateFlow<Boolean> = _isPlayerExpanded.asStateFlow()
    
    // Queue Selection State
    private val _selectedQueueIndices = MutableStateFlow<Set<Int>>(emptySet())
    val selectedQueueIndices: StateFlow<Set<Int>> = _selectedQueueIndices.asStateFlow()

    // Derived Queue Sections
    /** Songs from index 0 to currentIndex - 1 — already played */
    val historySongs: StateFlow<List<Song>> = playerState.map { state ->
        if (state.currentIndex <= 0) emptyList()
        else state.queue.subList(0, state.currentIndex.coerceAtMost(state.queue.size))
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Songs after currentIndex — the actual upcoming / "up next" songs */
    val upNextSongs: StateFlow<List<Song>> = playerState.map { state ->
        if (state.currentIndex < 0 || state.currentIndex >= state.queue.size - 1) emptyList()
        else state.queue.subList(state.currentIndex + 1, state.queue.size)
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var radioBaseSongId: String? = null

    // The in-flight "Start radio" fetch, and a counter bumped whenever the queue is taken
    // over (new radio, new playSong, clear/stop) so stale radio or autoplay results are
    // dropped instead of landing in the wrong queue.
    private var radioJob: Job? = null
    private var radioSessionId = 0

    private fun cancelPendingRadio() {
        radioSessionId++
        radioJob?.cancel()
        radioJob = null
        _isLoadingMoreSongs.value = false
    }

    // History Sync State
    private var lastSyncedVideoId: String? = null
    private var currentSongPlayTime: Long = 0
    private var isHistorySyncEnabled = false
    private val HISTORY_SYNC_THRESHOLD_MS = 30000L // 30 seconds

    // Automix master switch — gates automatic queue extension when autoplay/radio is active.
    @Volatile private var automixEnabled: Boolean = true

    init {
        backfillLocalLikes()
        observeCurrentSong()
        observeDownloads()
        observeDownloadStateConsistency()
        observeQueuePositionForAutoplay()
        observeLyricsProviderSettings()

        viewModelScope.launch {
            sessionManager.automixEnabledFlow.collect { automixEnabled = it }
        }
        
        viewModelScope.launch {
            sessionManager.lyricsRomanizeFlow.collect { enabled ->
                romanizeLyrics = enabled
                val raw = rawLyrics
                if (raw != null && _lyricsState.value != null) _lyricsState.value = presentLyrics(raw)
            }
        }

        // Observe history sync setting
        viewModelScope.launch {
            sessionManager.youtubeHistorySyncEnabledFlow.collect { enabled ->
                isHistorySyncEnabled = enabled
            }
        }

        // Ticker loop for tracking playback time
        viewModelScope.launch {
            while (isActive) {
                delay(1000)
                if (playerState.value.isPlaying) {
                    currentSongPlayTime += 1000
                    checkAndSyncHistory()
                }
            }
        }

        // Initialize Discord Manager with saved settings
        viewModelScope.launch {
            val token = sessionManager.getDiscordToken()
            val enabled = sessionManager.isDiscordRpcEnabled()
            val useDetails = sessionManager.isDiscordUseDetailsEnabled()
            discordManager.initialize(token, enabled, useDetails)
            
            // Listen for setting changes
            launch {
                sessionManager.discordRpcEnabledFlow.collect { newEnabled ->
                    val currToken = sessionManager.getDiscordToken()
                    val currUseDetails = sessionManager.isDiscordUseDetailsEnabled()
                    discordManager.updateSettings(currToken, newEnabled, currUseDetails)
                    updateDiscordPresence()
                }
            }
            launch {
                sessionManager.discordTokenFlow.collect { newToken ->
                    val currEnabled = sessionManager.isDiscordRpcEnabled()
                    val currUseDetails = sessionManager.isDiscordUseDetailsEnabled()
                    discordManager.updateSettings(newToken, currEnabled, currUseDetails)
                    updateDiscordPresence()
                }
            }
            launch {
                sessionManager.discordUseDetailsFlow.collect { newUseDetails ->
                    val currToken = sessionManager.getDiscordToken()
                    val currEnabled = sessionManager.isDiscordRpcEnabled()
                    discordManager.updateSettings(currToken, currEnabled, newUseDetails)
                    updateDiscordPresence()
                }
            }
        }
    }
    
    private fun observeDownloadStateConsistency() {
        viewModelScope.launch {
            // Monitor for when download state is reset to NOT_DOWNLOADED (e.g. by player transition)
            // but the song is actually downloaded.
            playerState.map { it.currentSong to it.downloadState }
                .distinctUntilChanged()
                .collect { (song, downloadState) ->
                    if (song != null && downloadState == DownloadState.NOT_DOWNLOADED) {
                        checkDownloadStatus(song)
                    }
                }
        }
    }
    
    private fun observeLyricsProviderSettings() {
        viewModelScope.launch {
            combine(
                sessionManager.enableBetterLyricsFlow,
                sessionManager.enableSimpMusicFlow,
                sessionManager.developerModeFlow,
                com.suvojeet.suvmusic.data.repository.remote.RemoteAudioApiStatus.isPrimaryApiWorking
            ) { betterLyricsEnabled, simpMusicEnabled, devMode, primaryWorking ->
                mapOf(
                    LyricsProviderType.AUTO to true, // Always enabled
                    LyricsProviderType.BETTER_LYRICS to betterLyricsEnabled,
                    LyricsProviderType.SIMP_MUSIC to simpMusicEnabled,
                    LyricsProviderType.LRCLIB to true,
                    LyricsProviderType.REMOTE to (devMode || primaryWorking),
                    LyricsProviderType.YOUTUBE to true,
                    LyricsProviderType.LOCAL to true
                )
            }.collect { newMap ->
                val previousMap = _enabledLyricsProviders.value
                _enabledLyricsProviders.value = newMap
                
                // If currently selected provider was disabled, switch to AUTO
                val currentSelection = _selectedLyricsProvider.value
                if (currentSelection != LyricsProviderType.AUTO && newMap[currentSelection] == false) {
                    Log.d("PlayerViewModel", "Current provider $currentSelection disabled, switching to AUTO")
                    switchLyricsProvider(LyricsProviderType.AUTO)
                } else {
                    // Even under AUTO, the lyrics currently on screen may have come from
                    // a provider the user just disabled. Re-fetch so disabled-source
                    // lyrics don't linger until the next song.
                    val shownProvider = _lyricsState.value?.provider
                    val currentSong = playerState.value.currentSong
                    if (shownProvider != null && newMap[shownProvider] == false && currentSong != null) {
                        fetchLyrics(currentSong.id, currentSelection)
                    }
                }
            }
        }
    }
    
    private fun observeCurrentSong() {
        viewModelScope.launch {
            playerState.map { it.currentSong }
                .distinctUntilChanged()
                .collectLatest { song ->
                    if (song != null) {
                        _isMiniPlayerDismissed.value = false // Show mini player when a new song starts
                        checkLikeStatus(song)
                        checkDownloadStatus(song)
                        
                        // Notify recommendation engine of song change for adaptive recommendations
                        recommendationEngine.onSongPlayed(song)
                        
                        // Reset sync state on every distinct song start. This flow only
                        // emits when currentSong actually changes (distinctUntilChanged),
                        // so each emission is a genuine new listen session — including
                        // replaying a song we just synced (A→B→A). The old guard kept
                        // lastSyncedVideoId set when returning to a recently-synced song,
                        // which silently dropped that replay's listen.
                        currentSongPlayTime = 0
                        lastSyncedVideoId = null

                        // Re-apply the provider the user previously picked for THIS song
                        // (default AUTO / Best Match). This makes manual source switching
                        // sticky per song instead of snapping back to AUTO every change.
                        val rememberedProvider = lyricsProviderBySong[song.id] ?: LyricsProviderType.AUTO
                        _selectedLyricsProvider.value = rememberedProvider

                        // Clear old data synchronously to prevent stale display
                        _lyricsState.value = null
                        _relatedSongsState.value = emptyList()

                        fetchLyrics(song.id, rememberedProvider)
                        fetchRelatedSongs(song.id)
                        fetchArtistCredits(
                            song.artist,
                            song.source,
                            known = song.remoteAudioMetadata?.artists.orEmpty(),
                            songId = song.id
                        )
                        
                        updateDiscordPresence()
                    } else {
                        _lyricsState.value = null
                        _relatedSongsState.value = emptyList()
                        updateDiscordPresence()
                    }
                }
        }

        // Observe play/pause state for Discord
        viewModelScope.launch {
            playerState.map { it.isPlaying }
                .distinctUntilChanged()
                .collect { isPlaying ->
                    updateDiscordPresence()
                }
        }
    }
    
    private fun fetchRelatedSongs(videoId: String) {
        viewModelScope.launch {
            _isFetchingRelated.value = true
            try {
                val songs = if (playerState.value.currentSong?.source == SongSource.REMOTE) {
                    remoteAudioRepository.getRelatedSongs(videoId)
                } else {
                    youTubeRepository.getRelatedSongs(videoId)
                }
                _relatedSongsState.value = songs
            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Error fetching related songs", e)
            } finally {
                _isFetchingRelated.value = false
            }
        }
    }
    
    private fun updateDiscordPresence() {
        val song = playerState.value.currentSong
        val isPlaying = playerState.value.isPlaying
        val position = playerState.value.currentPosition
        
        if (song != null) {
            discordManager.updatePresence(
                title = song.title,
                artist = song.artist,
                imageUrl = song.thumbnailUrl ?: "",
                isPlaying = isPlaying,
                duration = song.duration * 1000, 
                currentPosition = position
            )
        }
    }

    
    private fun observeDownloads() {
        // Single combined observer instead of two separate collectors that
        // raced each other. The old setup had `downloadedSongs.collect` and
        // `downloadingIds.collect` both calling `checkDownloadStatus`,
        // which read the same two flows back. Depending on which collector
        // fired first when a download finished, the UI could read a stale
        // "still in downloadingIds" snapshot and stick at DOWNLOADING until
        // the second collector fired. `combine` here gives us a single
        // atomic snapshot every time *any* of the three flows changes, so
        // the player icon flips to the right state in one shot.
        viewModelScope.launch {
            combine(
                playerState.map { it.currentSong?.id }.distinctUntilChanged(),
                downloadRepository.downloadedSongs,
                downloadRepository.downloadingIds,
                downloadRepository.downloadFailures,
            ) { currentSongId, downloaded, downloading, failures ->
                when {
                    currentSongId == null -> DownloadState.NOT_DOWNLOADED
                    downloaded.any { it.id == currentSongId } -> DownloadState.DOWNLOADED
                    downloading.contains(currentSongId) -> DownloadState.DOWNLOADING
                    // A failed download used to fall back to NOT_DOWNLOADED, so the
                    // button silently reset and the only trace was a notification.
                    failures.containsKey(currentSongId) -> DownloadState.FAILED
                    else -> DownloadState.NOT_DOWNLOADED
                }
            }
                .distinctUntilChanged()
                .collect { musicPlayer.updateDownloadState(it) }
        }

        // Tell the user the moment a download fails, with a one-tap retry, rather
        // than leaving the news in the notification shade.
        viewModelScope.launch {
            downloadRepository.downloadFailures
                .map { it.keys }
                .distinctUntilChanged()
                .collect { failedIds ->
                    val song = playerState.value.currentSong ?: return@collect
                    if (song.id !in failedIds) return@collect
                    val reason = downloadRepository.failureReason(song.id) ?: "Download failed"
                    com.suvojeet.suvmusic.util.SnackbarUtil.showMessageWithAction(
                        message = "$reason — ${song.title}",
                        actionText = "Retry",
                        action = { retryDownload(song) }
                    )
                }
        }
    }

    private fun retryDownload(song: Song) {
        downloadRepository.clearFailure(song.id)
        musicPlayer.updateDownloadState(DownloadState.DOWNLOADING)
        DownloadService.startDownload(context, song)
    }
    
    private var likeCheckJob: Job? = null
    private fun checkLikeStatus(song: Song) {
        // Cancel any in-flight check for a previous song so a slow repository read
        // can't land after the user moved on (or tapped like) and revert the button.
        likeCheckJob?.cancel()
        likeCheckJob = viewModelScope.launch {
            val isLiked = if (sessionManager.isLoggedIn()) {
                // Signed-in: source of truth is the user's YT Music "Liked Music" playlist
                val likedSongs = youTubeRepository.getLikedMusic()
                likedSongs.any { it.id == song.id }
            } else {
                // Signed-out: local-only like state from listening history
                listeningHistoryRepository.isSongLiked(song.id)
            }
            // Only apply if this is still the current song — guards against a stale
            // result overwriting state after a transition.
            if (musicPlayer.playerState.value.currentSong?.id == song.id) {
                musicPlayer.updateLikeStatus(isLiked)
            }
        }
    }
    
    private fun checkDownloadStatus(song: Song) {
        if (downloadRepository.isDownloading(song.id)) {
            musicPlayer.updateDownloadState(DownloadState.DOWNLOADING)
        } else if (downloadRepository.isDownloaded(song.id)) {
            musicPlayer.updateDownloadState(DownloadState.DOWNLOADED)
        } else {
            musicPlayer.updateDownloadState(DownloadState.NOT_DOWNLOADED)
        }
    }
    
    fun playSong(song: Song, queue: List<Song> = listOf(song), startIndex: Int = 0) {
        resetQueueMix()
        cancelPendingRadio()
        // Reset radio base so Autoplay adapts to this new song
        radioBaseSongId = null
        _isRadioMode.value = false
        musicPlayer.updateRadioMode(false)
        smartQueueManager.reset()

        // Notify recommendation engine of the new song context
        recommendationEngine.onSongPlayed(song)

        musicPlayer.playSong(song, queue, startIndex)

        // When a single song is played standalone (i.e. NOT started from an album,
        // playlist or other multi-song list), auto-generate a continuation queue of
        // related songs — mirroring YT Music's "tap a song → endless radio" behaviour.
        // Album/playlist plays pass their own multi-song queue, so we skip those.
        // Respects the Automix master switch.
        if (automixEnabled && queue.size <= 1) {
            autoGenerateQueueFor(song)
        }
    }

    /**
     * Build and append a related-songs queue for a standalone single-song play so the
     * user always has an auto-generated "up next" list. Runs in the background and only
     * applies its result if the user is still on the same seed song and hasn't queued a
     * longer list in the meantime.
     */
    private fun autoGenerateQueueFor(seed: Song) {
        val session = radioSessionId
        viewModelScope.launch {
            try {
                val relatedSongs = smartQueueManager.buildRadioQueue(seedSong = seed)
                val state = playerState.value
                if (session == radioSessionId &&
                    relatedSongs.isNotEmpty() &&
                    state.currentSong?.id == seed.id &&
                    state.queue.size <= 1
                ) {
                    musicPlayer.replaceQueue(listOf(seed) + relatedSongs)
                    radioBaseSongId = smartQueueManager.lastSeedId ?: seed.id
                }
            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Error auto-generating queue", e)
            }
        }
    }
    
    fun playNext(song: Song) {
        playNext(listOf(song))
    }

    fun playNext(songs: List<Song>) {
        // In a Listen Together room the shared queue takes the songs (Jam-style):
        // guests send/suggest them to the room; the host also broadcasts them.
        if (listenTogetherManager.addSongsToRoomQueue(songs, insertNext = true)) return
        musicPlayer.playNext(songs)
    }

    fun addToQueue(song: Song) {
        addToQueue(listOf(song))
    }

    fun addToQueue(songs: List<Song>) {
        if (listenTogetherManager.addSongsToRoomQueue(songs)) return
        musicPlayer.addToQueue(songs)
    }
    
    fun play() {
        musicPlayer.play()
    }
    
    fun pause() {
        musicPlayer.pause()
    }
    
    fun togglePlayPause() {
        musicPlayer.togglePlayPause()
    }

    fun stop() {
        musicPlayer.stop()
        _isMiniPlayerDismissed.value = false // Reset for next time
    }

    fun dismissMiniPlayer() {
        _isMiniPlayerDismissed.value = true
    }

    fun showMiniPlayer() {
        _isMiniPlayerDismissed.value = false
    }
    
    fun seekTo(position: Long) {
        musicPlayer.seekTo(position)
    }
    
    fun seekToNext() {
        // Notify recommendation engine of skip (current song was skipped)
        playerState.value.currentSong?.let { recommendationEngine.onSongSkipped(it) }
        musicPlayer.seekToNext()
    }
    
    fun seekToPrevious() {
        musicPlayer.seekToPrevious()
    }

    fun swipeToNext() {
        playerState.value.currentSong?.let { recommendationEngine.onSongSkipped(it) }
        musicPlayer.skipSmoothly(forward = true)
    }

    fun swipeToPrevious() {
        musicPlayer.skipSmoothly(forward = false)
    }
    
    fun toggleShuffle() {
        musicPlayer.toggleShuffle()
    }
    
    fun toggleRepeat() {
        musicPlayer.toggleRepeat()
    }
    
    fun toggleAutoplay() {
        val enable = !playerState.value.isAutoplayEnabled
        // Autoplay only extends the queue while "Keep Playing" is on; switching autoplay
        // on with it off used to do nothing at all.
        if (enable && !automixEnabled) {
            automixEnabled = true
            viewModelScope.launch { sessionManager.setAutomix(true) }
        }
        // The queue-position observer sees the flag change and refills if we're near the end.
        musicPlayer.setAutoplayEnabled(enable)
    }

    /**
     * Start a personalized radio session. If a song is currently playing, it's used
     * as the seed. Otherwise, the RecommendationEngine picks a seed from the user's
     * top-played / liked songs, giving a fully personalized "Your Radio" experience.
     */
    fun startPersonalizedRadio() {
        viewModelScope.launch {
            try {
                val currentSong = playerState.value.currentSong
                val recommendations = recommendationEngine.getPersonalizedRecommendations(10)
                
                // Pick a seed that's NOT the current song to ensure variety
                val seed = recommendations.firstOrNull { it.id != currentSong?.id } 
                    ?: recommendations.firstOrNull()
                if (seed == null) {
                    SnackbarUtil.showMessage("Play a few songs first to get a personalized radio")
                    return@launch
                }

                // The other picks steer the station instead of being queued verbatim.
                launchRadio(
                    seed = seed,
                    initialQueue = null,
                    extraSeeds = recommendations.filter { it.id != seed.id }.shuffled().take(2)
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Failed to start personalized radio", e)
                SnackbarUtil.showError("Couldn't start radio. Check your connection.")
            }
        }
    }

    /** Retunes the songs after the current one; [QueueMix.ALL] restores the original queue. */
    fun selectQueueMix(mix: QueueMix) {
        queueMixJob?.cancel()
        _loadingQueueMix.value = null
        if (mix == _queueMix.value) return
        if (listenTogetherManager.isInRoom && !listenTogetherManager.isHost) {
            SnackbarUtil.showMessage("Only the host can change the queue")
            return
        }
        if (mix == QueueMix.ALL) {
            untunedUpcoming?.let { upcoming ->
                val state = playerState.value
                val playedIds = state.queue.take(state.currentIndex.coerceAtLeast(0)).mapTo(HashSet()) { it.id }
                setUpcoming(upcoming.filter { it.id !in playedIds })
            }
            untunedUpcoming = null
            _queueMix.value = QueueMix.ALL
            return
        }
        val seed = playerState.value.currentSong ?: return
        _loadingQueueMix.value = mix
        queueMixJob = viewModelScope.launch {
            try {
                val state = playerState.value
                val history = state.queue.take(state.currentIndex.coerceAtLeast(0))
                val songs = recommendationEngine.getQueueMix(seed, mix, history.mapTo(HashSet()) { it.id } + seed.id)
                if (songs.isEmpty()) {
                    SnackbarUtil.showMessage("No ${mix.label} songs found for this track")
                } else {
                    if (untunedUpcoming == null) {
                        val latest = playerState.value
                        untunedUpcoming = latest.queue.drop(latest.currentIndex.coerceAtLeast(0) + 1)
                    }
                    setUpcoming(songs)
                    _queueMix.value = mix
                }
                _loadingQueueMix.value = null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Error tuning queue", e)
                SnackbarUtil.showError("Couldn't load ${mix.label} songs")
                _loadingQueueMix.value = null
            }
        }
    }

    private fun setUpcoming(upcoming: List<Song>) {
        val state = playerState.value
        val current = state.currentSong ?: return
        val history = state.queue.take(state.currentIndex.coerceAtLeast(0)).filter { it.id != current.id }
        musicPlayer.replaceQueue(history + current + upcoming.filter { it.id != current.id })
    }

    private fun resetQueueMix() {
        queueMixJob?.cancel()
        _loadingQueueMix.value = null
        _queueMix.value = QueueMix.ALL
        untunedUpcoming = null
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        musicPlayer.moveInQueue(fromIndex, toIndex)
    }

    fun removeQueueItems(indices: List<Int>) {
        musicPlayer.removeFromQueue(indices)
        clearQueueSelection()
    }

    fun toggleQueueSelection(index: Int) {
        val current = _selectedQueueIndices.value
        _selectedQueueIndices.value = if (current.contains(index)) {
            current - index
        } else {
            current + index
        }
    }

    fun selectAllQueueItems() {
        val queueSize = playerState.value.queue.size
        val allIndices = (0 until queueSize).toSet()
        _selectedQueueIndices.value = if (_selectedQueueIndices.value == allIndices) {
            emptySet()
        } else {
            allIndices
        }
    }

    fun clearQueueSelection() {
        _selectedQueueIndices.value = emptySet()
    }

    fun clearQueue() {
        // Clearing the queue also ends the current radio session. Autoplay may
        // repopulate it afterward; with autoplay disabled the current song stays
        // alone and no radio recommendations are added.
        resetQueueMix()
        cancelPendingRadio()
        _isRadioMode.value = false
        radioBaseSongId = null
        musicPlayer.updateRadioMode(false)
        musicPlayer.clearQueue()
        clearQueueSelection()
    }

    fun saveQueueAsPlaylist(title: String, description: String, isPrivate: Boolean, syncWithYt: Boolean = true, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                val songs = playerState.value.queue
                if (songs.isEmpty()) {
                    onComplete(false)
                    return@launch
                }

                if (syncWithYt && sessionManager.canPushToYouTube()) {
                    val privacyStatus = if (isPrivate) "PRIVATE" else "PUBLIC"
                    val playlistId = youTubeRepository.createPlaylist(title, description, privacyStatus)
                    
                    if (playlistId != null) {
                        val videoIds = songs.map { it.id }
                        val success = youTubeRepository.addSongsToPlaylist(playlistId, videoIds)
                        onComplete(success)
                    } else {
                        onComplete(false)
                    }
                } else {
                    // Create Local Playlist from Queue
                    val id = "local_q_" + java.util.UUID.randomUUID().toString()
                    val playlist = com.suvojeet.suvmusic.core.model.Playlist(
                        id = id,
                        title = title,
                        author = "You",
                        thumbnailUrl = songs.firstOrNull()?.thumbnailUrl,
                        songs = songs
                    )
                    libraryRepository.savePlaylist(playlist)
                    onComplete(true)
                }
            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Error saving queue as playlist", e)
                onComplete(false)
            }
        }
    }
    
    fun toggleVideoMode() {
        if (_isSwitchingMode.value || playerState.value.currentSong == null) return
        _isSwitchingMode.value = true
        musicPlayer.toggleVideoMode()
        viewModelScope.launch {
            // Wait for the resolver/player replacement rather than hiding the loading
            // state after a fixed delay. This prevents rapid taps from cancelling a
            // still-running switch and avoids exposing stale audio/video controls.
            withTimeoutOrNull(15_000L) {
                playerState.first { !it.isLoading }
            }
            _isSwitchingMode.value = false
        }
    }

    /** Flip just the current song between YouTube and HQ Audio. */
    fun switchAudioSource() {
        musicPlayer.switchAudioSourceForCurrentSong()
    }

    fun setVideoQuality(quality: VideoQuality) {
        musicPlayer.setVideoQuality(quality)
    }

    /**
     * Download the given song as a video (.mp4) at the specified max resolution.
     * Called from [FullScreenVideoPlayer] when the user taps the download button.
     */
    fun isVideoDownloaded(songId: String): Boolean = downloadRepository.isVideoDownloaded(songId)

    suspend fun downloadCurrentVideo(song: Song, maxResolution: Int = 720): Boolean {
        return downloadRepository.downloadVideo(song, maxResolution)
    }

    fun toggleFullScreen() {
        _isFullScreen.value = !_isFullScreen.value
    }
    
    fun setFullScreen(isFullScreen: Boolean) {
        _isFullScreen.value = isFullScreen
    }
    
    fun expandPlayer() {
        _isPlayerExpanded.value = true
        _isMiniPlayerDismissed.value = false
    }
    
    fun collapsePlayer() {
        _isPlayerExpanded.value = false
    }

    fun dismissVideoError() {
        musicPlayer.dismissVideoError()
    }

    fun switchOutputDevice(device: OutputDevice) {
        musicPlayer.switchOutputDevice(device)
    }
    
    fun refreshDevices() {
        musicPlayer.refreshDevices()
    }
    
    fun setPlaybackParameters(speed: Float, pitch: Float) {
        musicPlayer.setPlaybackParameters(speed, pitch)
    }
    
    fun getPlayer() = musicPlayer.getPlayer()
    
    /**
     * Start a YouTube Music style radio from [song]: the seed plays right away and the
     * queue fills from the song's YouTube radio (HQ / device songs are matched to their
     * YouTube track first), falling back to our own recommendations. The radio then keeps
     * extending through [loadMoreAutoplaySongs].
     *
     * @param song The seed song for the radio.
     * @param initialQueue Optional songs to play the seed within (kept, radio follows them).
     */
    fun startRadio(song: Song, initialQueue: List<Song>? = null) {
        launchRadio(seed = song, initialQueue = initialQueue)
    }

    /**
     * Playlist / album / artist radio: a station seeded from the whole collection rather
     * than a plain shuffle of it. [playlistOrStationId] is the YouTube playlist id or a
     * ready-made station (artist radio) when known; it is mapped to YouTube's own station
     * by [SmartQueueManager.stationIdFor].
     */
    fun startCollectionRadio(songs: List<Song>, playlistOrStationId: String? = null) {
        val candidates = songs.filter { !it.isMembersOnly }.distinctBy { it.id }
        if (candidates.isEmpty()) {
            SnackbarUtil.showMessage("Nothing here to start a radio from")
            return
        }
        // Lean towards the top of the list (most popular / most recently added) for the seed.
        val seed = candidates.take(10).random()
        launchRadio(
            seed = seed,
            initialQueue = null,
            extraSeeds = candidates.filter { it.id != seed.id }.shuffled().take(2),
            stationPlaylistId = SmartQueueManager.stationIdFor(playlistOrStationId)
        )
    }

    private fun launchRadio(
        seed: Song,
        initialQueue: List<Song>?,
        extraSeeds: List<Song> = emptyList(),
        stationPlaylistId: String? = null
    ) {
        resetQueueMix()
        cancelPendingRadio()
        val session = radioSessionId

        _isRadioMode.value = true
        musicPlayer.updateRadioMode(true)
        radioBaseSongId = seed.id
        recommendationEngine.onSongPlayed(seed)
        // Mark the radio as loading before playback starts so the near-end autoplay
        // observer doesn't fire a second, competing fetch for the one-song queue.
        _isLoadingMoreSongs.value = true

        val state = playerState.value
        val isCurrentSong = state.currentSong?.id == seed.id && state.currentIndex >= 0
        val given = initialQueue?.filter { it.id.isNotBlank() }?.distinctBy { it.id }.orEmpty()
        val startQueue = when {
            given.isEmpty() -> listOf(seed)
            given.any { it.id == seed.id } -> given
            else -> listOf(seed) + given
        }

        // If the seed is already playing, don't restart it: keep the current Media3 item
        // and position, and only swap what comes after it once the radio is ready. The
        // user's queue is never cleared before the new radio has songs.
        if (!isCurrentSong) {
            musicPlayer.playSong(seed, startQueue, startQueue.indexOfFirst { it.id == seed.id }.coerceAtLeast(0))
        }
        val keptSongs = if (isCurrentSong) state.queue.take(state.currentIndex + 1) else startQueue

        radioJob = viewModelScope.launch {
            try {
                val result = smartQueueManager.startRadio(
                    seed = seed,
                    alreadyQueued = keptSongs,
                    extraSeeds = extraSeeds,
                    stationPlaylistId = stationPlaylistId
                )
                if (session != radioSessionId || !_isRadioMode.value) return@launch

                if (result.songs.isEmpty()) {
                    SnackbarUtil.showMessage(
                        if (result.networkError) "Couldn't start radio. Check your connection."
                        else "Couldn't find more songs for this radio"
                    )
                    return@launch
                }

                if (isCurrentSong && playerState.value.currentSong?.id == seed.id) {
                    setUpcoming(result.songs)
                } else {
                    if (!isCurrentSong) awaitPlayerOn(startQueue)
                    if (session != radioSessionId || !_isRadioMode.value) return@launch
                    musicPlayer.addToQueue(result.songs)
                }
                radioBaseSongId = smartQueueManager.lastSeedId ?: seed.id
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Error starting radio", e)
                if (session == radioSessionId) {
                    SnackbarUtil.showError("Couldn't start radio. Check your connection.")
                }
            } finally {
                if (session == radioSessionId) {
                    _isLoadingMoreSongs.value = false
                    radioJob = null
                }
            }
        }
    }

    /**
     * [MusicPlayer.playSong] builds the Media3 timeline asynchronously. Appending radio
     * songs before that lands would add them to the old timeline (then wiped), leaving
     * the queue UI and the player out of sync — so wait until the player is on the new
     * queue. Gives up after a while (e.g. the seed failed and playback moved on).
     */
    private suspend fun awaitPlayerOn(queue: List<Song>) {
        val ids = queue.mapTo(HashSet()) { it.id }
        withTimeoutOrNull(20_000L) {
            while (true) {
                val player = musicPlayer.getPlayer()
                if (player != null &&
                    player.currentMediaItem?.mediaId?.let { it in ids } == true &&
                    player.mediaItemCount == queue.size
                ) break
                delay(150)
            }
        }
    }
    
    /**
     * Observe queue position and automatically load more songs when autoplay is enabled
     * and the user is approaching the end of the queue.
     */
    private fun observeQueuePositionForAutoplay() {
        viewModelScope.launch {
            combine(
                playerState.map { Triple(it.currentIndex, it.queue.size, it.isAutoplayEnabled) }.distinctUntilChanged(),
                _isRadioMode
            ) { triple, radioMode ->
                val (currentIndex, queueSize, isAutoplayEnabled) = triple
                Pair(triple, radioMode)
            }.collect { (triple, radioMode) ->
                val (currentIndex, queueSize, isAutoplayEnabled) = triple
                // When autoplay is enabled OR radio mode is on, and we're within 3 songs of the end, load more.
                // Automix master switch must also be on — disabling it stops the queue from auto-extending.
                if (automixEnabled && (isAutoplayEnabled || radioMode) && queueSize > 0 && currentIndex >= queueSize - 3) {
                    loadMoreAutoplaySongs()
                }
            }
        }
    }
    
    /**
     * Load more songs for autoplay/radio queue.
     * Uses SmartQueueManager for intelligent, personalized song selection linked to YT Music.
     */
    fun loadMoreAutoplaySongs() {
        val state = playerState.value
        val isAutoplayEnabled = state.isAutoplayEnabled
        val radioMode = _isRadioMode.value
        
        // Allow loading if radio mode OR autoplay is enabled — but only when the Automix
        // master switch is on. Disabling Automix halts all automatic queue extension.
        if (!automixEnabled) return
        if (!radioMode && !isAutoplayEnabled) return
        if (_isLoadingMoreSongs.value) return // Prevent duplicate loads
        
        val currentSong = state.currentSong ?: return
        val session = radioSessionId
        
        _isLoadingMoreSongs.value = true
        viewModelScope.launch {
            try {
                val mix = _queueMix.value
                val mixSongs = if (mix == QueueMix.ALL) {
                    emptyList()
                } else {
                    recommendationEngine.getQueueMix(currentSong, mix, state.queue.mapTo(HashSet()) { it.id })
                }
                val newSongs = mixSongs.ifEmpty {
                    smartQueueManager.ensureQueueHealth(
                        currentSong = currentSong,
                        currentIndex = state.currentIndex,
                        queue = state.queue,
                        isRadioMode = radioMode,
                        isAutoplayEnabled = isAutoplayEnabled
                    )
                }
                
                if (session != radioSessionId) {
                    // The queue was replaced while we were fetching — these belong to the old one.
                } else if (newSongs.isNotEmpty()) {
                    musicPlayer.addToQueue(newSongs)
                    radioBaseSongId = smartQueueManager.lastSeedId ?: currentSong.id
                } else {
                    Log.w("PlayerViewModel", "SmartQueueManager could not find more songs")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Error loading more autoplay songs", e)
            } finally {
                if (session == radioSessionId) _isLoadingMoreSongs.value = false
            }
        }
    }
    
    /**
     * Load more songs for endless radio queue.
     * Called automatically when near end of queue (infinite scroll).
     */
    /**
     * Stop radio mode and clear the endless queue behavior.
     */
    fun stopRadio() {
        cancelPendingRadio()
        _isRadioMode.value = false
        musicPlayer.updateRadioMode(false)
        radioBaseSongId = null
        smartQueueManager.reset()
    }
    
    /**
     * Play a song from a deep link (YouTube/YouTube Music URL).
     * Fetches song details from YouTube and starts playback.
     */
    fun playFromDeepLink(videoId: String) {
        viewModelScope.launch {
            try {
                // Fetch song details from YouTube
                val song = youTubeRepository.getSongDetails(videoId)
                if (song != null) {
                    playSong(song)
                }
            } catch (e: Exception) {
                // Handle error - could show a toast or error state
                e.printStackTrace()
            }
        }
    }

    private fun checkAndSyncHistory() {
        if (!isHistorySyncEnabled) return
        val currentSong = playerState.value.currentSong ?: return
        
        // Only sync YouTube songs
        if (currentSong.source != SongSource.YOUTUBE) return
        
        // Avoid duplicate syncs for the same session of the same song
        if (lastSyncedVideoId == currentSong.id) return
        
        // Sync if played enough
        if (currentSongPlayTime >= HISTORY_SYNC_THRESHOLD_MS) {
            lastSyncedVideoId = currentSong.id
            val playedSeconds = (currentSongPlayTime / 1000).toInt()
            viewModelScope.launch {
                Log.d("PlayerViewModel", "Triggering history sync for ${currentSong.title} (${playedSeconds}s played)")
                youTubeRepository.markAsWatched(currentSong.id, playedSeconds)
            }
        }
    }
    
    /**
     * Play an audio file from a local URI (opened from external file manager).
     * Extracts metadata using MediaMetadataRetriever and creates a local Song.
     */
    fun playFromLocalUri(context: Context, uri: android.net.Uri) {
        viewModelScope.launch {
            try {
                // Take persistent permission if it's a content URI
                if (uri.scheme == "content") {
                    try {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (e: SecurityException) {
                        // Permission might not be grantable, continue anyway
                        Log.w("PlayerViewModel", "Could not take persistent permission: ${e.message}")
                    }
                }
                
                // Extract metadata from the audio file
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    
                    val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?: getFileNameFromUri(context, uri)
                        ?: "Unknown Title"
                    
                    val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                        ?: "Unknown Artist"
                    
                    val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                        ?: ""
                    
                    val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    val duration = durationStr?.toLongOrNull() ?: 0L
                    
                    // Try to get album art
                    val embeddedArt = retriever.embeddedPicture
                    val albumArtUri: android.net.Uri? = if (embeddedArt != null) {
                        // Create a temporary file for album art or use a content URI approach
                        // For simplicity, we'll use the audio URI itself as a reference
                        null // Album art will be extracted by Coil if needed
                    } else {
                        null
                    }
                    
                    // Create a unique ID from the URI
                    val songId = uri.toString().hashCode().toLong()
                    
                    val song = Song.fromLocal(
                        id = songId,
                        title = title,
                        artist = artist,
                        album = album,
                        duration = duration,
                        albumArtUri = albumArtUri,
                        contentUri = uri
                    )
                    
                    // Play the song
                    playSong(song)
                    
                } finally {
                    retriever.release()
                }
                
            } catch (e: Exception) {
                Log.e("PlayerViewModel", "Error playing local file", e)
                e.printStackTrace()
            }
        }
    }
    
    fun calibrateAudioAr() {
        audioARManager.calibrate()
    }

    /**
     * Extract filename from a content URI.
     */
    private fun getFileNameFromUri(context: Context, uri: android.net.Uri): String? {
        var fileName: String? = null
        
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val displayNameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (displayNameIndex != -1) {
                        fileName = cursor.getString(displayNameIndex)
                    }
                }
            }
        }
        
        if (fileName == null) {
            fileName = uri.lastPathSegment
        }
        
        // Remove file extension
        return fileName?.substringBeforeLast(".")
    }
    
    fun downloadCurrentSong() {
        val song = playerState.value.currentSong ?: return

        // Every branch answers the tap. These used to return silently, so tapping a
        // song that was already saved (or already running) looked like a dead button.
        if (downloadRepository.isDownloaded(song.id)) {
            com.suvojeet.suvmusic.util.SnackbarUtil.showMessage("Already downloaded")
            return
        }
        if (downloadRepository.isDownloading(song.id)) {
            com.suvojeet.suvmusic.util.SnackbarUtil.showMessage("Already downloading “${song.title}”")
            return
        }

        downloadRepository.clearFailure(song.id)
        musicPlayer.updateDownloadState(DownloadState.DOWNLOADING)
        com.suvojeet.suvmusic.util.SnackbarUtil.showMessage("Downloading “${song.title}”")

        // Start foreground service for background download with notification
        DownloadService.startDownload(context, song)
    }

    fun deleteDownload(songId: String) {
        viewModelScope.launch {
            try {
                downloadRepository.deleteDownload(songId)
                // Update state immediately if it's current song
                val currentSong = playerState.value.currentSong
                if (currentSong != null && currentSong.id == songId) {
                    musicPlayer.updateDownloadState(DownloadState.NOT_DOWNLOADED)
                }
            } catch (e: com.suvojeet.suvmusic.util.FileOperationException.FilePermissionException) {
                _pendingIntent.value = e.pendingIntent
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    /**
     * Download current song with progressive playback.
     * Starts playing after first ~30 seconds download, continues downloading in background.
     * Use this for "Download & Play" feature.
     */
    fun downloadAndPlayCurrentSong() {
        val song = playerState.value.currentSong ?: return
        if (downloadRepository.isDownloading(song.id)) return
        
        // If already downloaded, just play from local
        if (downloadRepository.isDownloaded(song.id)) {
            // Already playing or can seek to start
            return
        }
        
        musicPlayer.updateDownloadState(DownloadState.DOWNLOADING)
        viewModelScope.launch {
            val success = downloadRepository.downloadSongProgressive(song) { tempUri ->
                // First chunk ready - start playing from temp file
                // The song is already playing (streaming), we just continue
                // The file will be saved when download completes
            }
            
            if (success) {
                musicPlayer.updateDownloadState(DownloadState.DOWNLOADED)
            } else {
                musicPlayer.updateDownloadState(DownloadState.FAILED)
            }
        }
    }
    
    /**
     * Download and immediately start playing a song (not current).
     * Perfect for clicking download on a song and having it play while downloading.
     */
    fun downloadAndPlay(song: Song) {
        if (downloadRepository.isDownloading(song.id)) return
        
        // If already downloaded, play from local
        if (downloadRepository.isDownloaded(song.id)) {
            val downloadedSong = downloadRepository.downloadedSongs.value.find { it.id == song.id }
            if (downloadedSong != null) {
                playSong(downloadedSong)
            }
            return
        }
        
        viewModelScope.launch {
            downloadRepository.downloadSongProgressive(song) { tempUri ->
                // First chunk ready - start playback from temp file
                val tempSong = song.copy(
                    source = SongSource.DOWNLOADED,
                    localUri = tempUri.toString()
                )
                playSong(tempSong)
            }
        }
    }    

    
    private suspend fun presentLyrics(lyrics: Lyrics): Lyrics =
        if (romanizeLyrics) withContext(Dispatchers.Default) { com.suvojeet.suvmusic.util.LyricsUtils.romanize(lyrics) } else lyrics

    private fun fetchLyrics(videoId: String, provider: LyricsProviderType = LyricsProviderType.AUTO) {
        viewModelScope.launch {
            _isFetchingLyrics.value = true
            _lyricsState.value = null
            
            val currentSong = playerState.value.currentSong
            if (currentSong != null && currentSong.id == videoId) {
                try {
                    val lyrics = lyricsRepository.getLyrics(currentSong, provider)
                    // Check if song is still the same after fetch
                    if (playerState.value.currentSong?.id == videoId) {
                        rawLyrics = lyrics
                        _lyricsState.value = lyrics?.let { presentLyrics(it) }
                    }
                } catch (e: Exception) {
                    Log.e("PlayerViewModel", "Error fetching lyrics", e)
                }
            }
            
            _isFetchingLyrics.value = false
        }
    }
    
    fun switchLyricsProvider(provider: LyricsProviderType) {
        _selectedLyricsProvider.value = provider
        val song = playerState.value.currentSong ?: return
        // Remember the manual choice per song. AUTO clears any override so the song
        // goes back to Best Match next time.
        if (provider == LyricsProviderType.AUTO) lyricsProviderBySong.remove(song.id)
        else lyricsProviderBySong[song.id] = provider
        fetchLyrics(song.id, provider)
    }

    fun importLyrics(content: String) {
        val song = playerState.value.currentSong ?: return
        viewModelScope.launch {
            lyricsRepository.saveLocalLyrics(song, content)
            // Reload lyrics with LOCAL provider
            switchLyricsProvider(LyricsProviderType.LOCAL)
        }
    }
    
    fun likeCurrentSong() {
        val song = playerState.value.currentSong ?: return
        likeSong(song)
    }

    fun likeSong(song: Song) {
        val isCurrent = song.id == playerState.value.currentSong?.id
        // We don't track like state for non-current queue items, so for those we
        // resolve current state lazily inside the coroutine from the local source.
        val knownCurrentLikeState = if (isCurrent) playerState.value.isLiked else null

        viewModelScope.launch {
            val isSignedIn = sessionManager.isLoggedIn()
            val currentLikeState = knownCurrentLikeState
                ?: listeningHistoryRepository.isSongLiked(song.id)
            val newLikeState = !currentLikeState
            val rating = if (newLikeState) "LIKE" else "INDIFFERENT"

            // Signed-in: round-trip via YT Music so the user's account stays in sync.
            // Signed-out: skip the API entirely and treat the local store as the
            // source of truth — the like still toggles and persists locally.
            val syncedToYtMusic = if (isSignedIn) {
                youTubeRepository.rateSong(song.id, rating)
            } else {
                false
            }

            if (isSignedIn && !syncedToYtMusic) {
                // YT Music rejected the change (network drop, cookie expired, …).
                // Don't lie to the user by flipping the local UI — bail out.
                return@launch
            }

            if (isCurrent) {
                musicPlayer.updateLikeStatus(newLikeState)
            }

            recommendationEngine.onSongLikeChanged(song, newLikeState)
            // Use the song-aware variant so songs that haven't been played yet
            // (queue / search results) still get a persistent like row.
            listeningHistoryRepository.markSongAsLiked(song, newLikeState)
            updateLikedPlaylist(song, newLikeState, isSignedIn)
        }
    }

    /**
     * Keeps the Liked songs playlist in step with the heart. Signed out, it is the only
     * copy of the user's likes, so every change lands there directly, newest first.
     * Signed in, a like is only added once the playlist has been synced from YouTube;
     * an empty cache is filled by a sync instead, so it never shows just the one song.
     */
    private suspend fun updateLikedPlaylist(song: Song, liked: Boolean, isSignedIn: Boolean) {
        withContext(Dispatchers.IO) {
            runCatching {
                if (!liked) {
                    libraryRepository.removeSongFromPlaylist(LIKED_PLAYLIST_ID, song.id)
                    return@runCatching
                }
                val cached = libraryRepository.getCachedPlaylistSongs(LIKED_PLAYLIST_ID)
                when {
                    cached.any { it.id == song.id } -> Unit
                    isSignedIn && cached.isEmpty() -> {
                        if (youTubeRepository.isOnline()) youTubeRepository.getLikedMusic(fetchAll = false)
                    }
                    else -> libraryRepository.replacePlaylistSongs(LIKED_PLAYLIST_ID, listOf(song) + cached)
                }
            }.onFailure { android.util.Log.w("PlayerViewModel", "Liked playlist update failed", it) }
        }
    }

    /** Brings likes made while signed out, before the playlist existed, into Liked songs once. */
    private fun backfillLocalLikes() {
        viewModelScope.launch(Dispatchers.IO) {
            if (sessionManager.isLoggedIn()) return@launch
            val _ = runCatching {
                val cached = libraryRepository.getCachedPlaylistSongs(LIKED_PLAYLIST_ID)
                val cachedIds = cached.mapTo(HashSet()) { it.id }
                val missing = listeningHistoryRepository.getLocallyLikedSongs().filter { it.id !in cachedIds }
                if (missing.isNotEmpty()) {
                    libraryRepository.replacePlaylistSongs(LIKED_PLAYLIST_ID, cached + missing)
                }
            }
        }
    }

    fun isDownloaded(songId: String): Boolean {
        return downloadRepository.isDownloaded(songId)
    }

    fun dislikeCurrentSong() {
        val song = playerState.value.currentSong ?: return
        val currentDislikeState = playerState.value.isDisliked
        
        // Optimistic update
        musicPlayer.updateDislikeStatus(!currentDislikeState)
        
        // Notify recommendation engine — disliked songs are excluded from future recommendations
        recommendationEngine.onSongDisliked(song, !currentDislikeState)
        
        viewModelScope.launch {
            val rating = if (!currentDislikeState) "DISLIKE" else "INDIFFERENT"
            val success = youTubeRepository.rateSong(song.id, rating)
            if (!success) {
                // Revert on failure
                musicPlayer.updateDislikeStatus(currentDislikeState)
                recommendationEngine.onSongDisliked(song, currentDislikeState)
            } else if (!currentDislikeState) {
                // On successful dislike: auto-skip to next (like YT Music behavior)
                // This gives instant feedback that the dislike was registered
                val isRadio = _isRadioMode.value
                val isAutoplay = playerState.value.isAutoplayEnabled
                if (isRadio || isAutoplay) {
                    musicPlayer.seekToNext()
                }
            }
        }
    }
    
    /**
     * Restore last playback state if available.
     */
    suspend fun restoreLastPlayback() {
        // Skip restore if MusicPlayer already has a song loaded
        // (prevents interrupting active playback when activity is recreated)
        if (musicPlayer.playerState.value.currentSong != null) return

        val lastState = sessionManager.getLastPlaybackState() ?: return
        
        try {
            val (queue, index) = withContext(Dispatchers.Default) {
                val jsonArray = JSONArray(lastState.queueJson)
                val queueList = mutableListOf<Song>()
                
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    queueList.add(
                        Song(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            artist = obj.getString("artist"),
                            album = obj.optString("album", ""),
                            thumbnailUrl = if (obj.isNull("thumbnailUrl")) null else obj.optString("thumbnailUrl", null as String?),
                            duration = obj.getLong("duration"),
                            source = try { 
                                SongSource.valueOf(obj.getString("source")) 
                            } catch (e: Exception) { 
                                SongSource.YOUTUBE 
                            }
                        )
                    )
                }
                Pair(queueList, lastState.index)
            }
            
            if (queue.isNotEmpty() && index in queue.indices) {
                val song = queue[index]
                // Load song without auto-playing (user can resume manually)
                musicPlayer.playSong(song, queue, index, autoPlay = false)
                
                // Seek to saved position after a delay (allow media to load)
                delay(1000)
                musicPlayer.seekTo(lastState.position)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    fun updateDominantColor(color: Int) {
        musicPlayer.updateDominantColor(color)
    }
    
    fun setEqEnabled(enabled: Boolean) {
        // Immediate audio update
        spatialAudioProcessor.setEqEnabled(enabled)
        viewModelScope.launch {
            sessionManager.setEqEnabled(enabled)
        }
    }
    
    private var eqBandsUpdateJob: kotlinx.coroutines.Job? = null
    fun setEqBandGain(bandIndex: Int, gainDb: Float) {
        // Immediate audio update
        spatialAudioProcessor.setEqBand(bandIndex, gainDb)
        
        // Debounced persistence
        eqBandsUpdateJob?.cancel()
        eqBandsUpdateJob = viewModelScope.launch {
            kotlinx.coroutines.delay(500)
            sessionManager.setEqBand(bandIndex, gainDb)
        }
    }

    fun setEqBands(bands: FloatArray) {
        // Immediate audio update
        bands.forEachIndexed { index, gain ->
            spatialAudioProcessor.setEqBand(index, gain)
        }
        
        // Debounced persistence
        eqBandsUpdateJob?.cancel()
        eqBandsUpdateJob = viewModelScope.launch {
            kotlinx.coroutines.delay(500)
            sessionManager.setEqBands(bands)
        }
    }

    fun resetEqBands() {
        // Immediate audio update
        spatialAudioProcessor.resetEqBands()
        spatialAudioProcessor.setEqPreamp(0f)
        spatialAudioProcessor.setBassBoost(0f)
        spatialAudioProcessor.setVirtualizer(0f)
        
        viewModelScope.launch {
            sessionManager.resetEqBands()
            sessionManager.setEqPreamp(0f)
            sessionManager.setBassBoost(0f)
            sessionManager.setVirtualizer(0f)
        }
    }

    private var eqPreampUpdateJob: kotlinx.coroutines.Job? = null
    fun setEqPreamp(gainDb: Float) {
        // Immediate audio update
        spatialAudioProcessor.setEqPreamp(gainDb)
        
        // Debounced persistence
        eqPreampUpdateJob?.cancel()
        eqPreampUpdateJob = viewModelScope.launch {
            kotlinx.coroutines.delay(500)
            sessionManager.setEqPreamp(gainDb)
        }
    }

    private var bassBoostUpdateJob: kotlinx.coroutines.Job? = null
    fun setBassBoost(strength: Float) {
        // Immediate audio update
        spatialAudioProcessor.setBassBoost(strength)
        
        // Debounced persistence
        bassBoostUpdateJob?.cancel()
        bassBoostUpdateJob = viewModelScope.launch {
            kotlinx.coroutines.delay(500)
            sessionManager.setBassBoost(strength)
        }
    }

    private var virtualizerUpdateJob: kotlinx.coroutines.Job? = null
    fun setVirtualizer(strength: Float) {
        // Immediate audio update
        spatialAudioProcessor.setVirtualizer(strength)
        
        // Debounced persistence
        virtualizerUpdateJob?.cancel()
        virtualizerUpdateJob = viewModelScope.launch {
            kotlinx.coroutines.delay(500)
            sessionManager.setVirtualizer(strength)
        }
    }

    fun getEqEnabled(): Flow<Boolean> = sessionManager.eqEnabledFlow
    fun getEqBands(): Flow<FloatArray> = sessionManager.eqBandsFlow
    fun getEqPreamp(): Flow<Float> = sessionManager.eqPreampFlow
    fun getBassBoost(): Flow<Float> = sessionManager.bassBoostFlow
    fun getVirtualizer(): Flow<Float> = sessionManager.virtualizerFlow

    override fun onCleared() {
        super.onCleared()
        // Don't release player here - it's shared
    }

    private fun fetchArtistCredits(
        artistString: String,
        source: com.suvojeet.suvmusic.core.model.SongSource = com.suvojeet.suvmusic.core.model.SongSource.YOUTUBE,
        known: List<ArtistCreditInfo> = emptyList(),
        songId: String? = null
    ) {
        // HQ songs already carry their artists with real ids and photos; a name search
        // would only guess (and the HQ artist search returns blank names).
        // Cast ("Starring") is credited too, but isn't who the song is by.
        fun usable(list: List<ArtistCreditInfo>) = list.filter {
            it.name.isNotBlank() && !it.artistId.isNullOrBlank() &&
                !it.role.startsWith("Starring", ignoreCase = true)
        }.distinctBy { it.artistId }
        val credited = usable(known)
        if (credited.isNotEmpty()) {
            _artistCredits.value = credited
            return
        }
        viewModelScope.launch {
            // An HQ song restored from history has no metadata: its details (usually
            // cached) still carry the real credits.
            if (source == com.suvojeet.suvmusic.core.model.SongSource.REMOTE && songId != null) {
                val fromDetails = runCatching {
                    usable(remoteAudioRepository.getSongDetails(songId)?.remoteAudioMetadata?.artists.orEmpty())
                }.getOrDefault(emptyList())
                if (fromDetails.isNotEmpty()) {
                    _artistCredits.value = fromDetails
                    return@launch
                }
            }
            val artistNames = parseArtistNames(artistString)
            
            // Show placeholders immediately
            _artistCredits.value = artistNames.map { name ->
                ArtistCreditInfo(
                    name = name,
                    role = "Vocals",
                    thumbnailUrl = null,
                    artistId = null
                )
            }
            
            // Fetch thumbnails and better IDs
            val updatedCredits = artistNames.map { name ->
                try {
                    val searchResults = if (source == com.suvojeet.suvmusic.core.model.SongSource.REMOTE) {
                        remoteAudioRepository.searchArtists(name)
                    } else {
                        youTubeRepository.searchArtists(name)
                    }
                    
                    // Prioritize Official channels (those with subscriber text or specific ID format)
                    // and sort by subscribers if possible (though searchResults is usually already ranked by relevance)
                    val matchingArtist = searchResults.find { 
                        (it.name.equals(name, ignoreCase = true)) && (it.subscribers != null)
                    } ?: searchResults.firstOrNull {
                        it.name.isNotBlank() && (
                            it.name.contains(name, ignoreCase = true) ||
                                name.contains(it.name, ignoreCase = true)
                            )
                    } ?: searchResults.firstOrNull()
                    
                    ArtistCreditInfo(
                        name = name,
                        role = "Vocals",
                        thumbnailUrl = matchingArtist?.thumbnailUrl,
                        artistId = matchingArtist?.id
                    )
                } catch (e: Exception) {
                    ArtistCreditInfo(
                        name = name,
                        role = "Vocals",
                        thumbnailUrl = null,
                        artistId = null
                    )
                }
            }
            _artistCredits.value = updatedCredits
        }
    }

    private fun parseArtistNames(artistString: String): List<String> {
        if (artistString.isBlank()) return emptyList()
        val separatorRegex = Regex("[,&]|\\\\b(feat\\\\.?|ft\\\\.?|with|x)\\\\b", RegexOption.IGNORE_CASE)
        return artistString.split(separatorRegex)
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }

    fun toggleMultipleArtistsDialog(show: Boolean) {
        _showMultipleArtistsDialog.value = show
    }

    fun toggleRelatedSelection(index: Int) {
        val current = _selectedRelatedIndices.value.toMutableSet()
        if (current.contains(index)) {
            current.remove(index)
        } else {
            current.add(index)
        }
        _selectedRelatedIndices.value = current
    }

    fun selectAllRelated() {
        val allIndices = _relatedSongsState.value.indices.toSet()
        _selectedRelatedIndices.value = if (_selectedRelatedIndices.value == allIndices) {
            emptySet()
        } else {
            allIndices
        }
    }

    fun clearRelatedSelection() {
        _selectedRelatedIndices.value = emptySet()
    }
}
