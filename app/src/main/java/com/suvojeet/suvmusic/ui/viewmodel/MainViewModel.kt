package com.suvojeet.suvmusic.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvojeet.suvmusic.data.SessionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

import com.suvojeet.suvmusic.lastfm.LastFmRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn

sealed class MainEvent {
    data class PlayFromDeepLink(val videoId: String) : MainEvent()
    /** An HQ (JioSaavn) song from a share link, already resolved. */
    data class PlaySong(val song: com.suvojeet.suvmusic.core.model.Song) : MainEvent()
    data class PlayFromLocalUri(val uri: Uri) : MainEvent()
    data class ShowToast(val message: String) : MainEvent()
    data class NavigateToAlbum(val browseId: String) : MainEvent()
    data class NavigateToPlaylist(val playlistId: String) : MainEvent()
    data class NavigateToArtist(val channelId: String) : MainEvent()
    data class NavigateToSearch(val query: String) : MainEvent()
    data object NavigateToRecap : MainEvent()
}

data class MainUiState(
    val currentVersion: String = "",
    val isInPictureInPictureMode: Boolean = false,
    val isReady: Boolean = false
)

class MainViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    private val lastFmRepository: LastFmRepository,
    private val remoteAudioRepository: com.suvojeet.suvmusic.data.repository.RemoteAudioRepository,
    private val playerCache: () -> androidx.media3.datasource.cache.Cache,
    networkMonitor: com.suvojeet.suvmusic.util.NetworkMonitor,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    /** Live connectivity for the app shell's offline banner. */
    val isOnline: StateFlow<Boolean> = networkMonitor.isConnected
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _events = MutableSharedFlow<MainEvent>()
    val events: SharedFlow<MainEvent> = _events.asSharedFlow()

    init {
        // App is now "ready" to remove splash screen (basic setup complete)
        viewModelScope.launch {
            // Auto-clear cache if needed
            checkAndClearCache()
            _uiState.update { it.copy(isReady = true) }
        }
    }

    private fun checkAndClearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val intervalDays = sessionManager.getPlayerCacheAutoClearInterval()
            if (intervalDays > 0) {
                val lastCleared = sessionManager.getLastCacheClearedTimestamp()
                val intervalMillis = intervalDays * 24 * 60 * 60 * 1000L
                if (System.currentTimeMillis() - lastCleared > intervalMillis) {
                    try {
                        val cache = playerCache()
                        cache.keys.forEach { key ->
                            cache.removeResource(key)
                        }
                        sessionManager.updateLastCacheClearedTimestamp()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    fun handleDeepLink(uri: Uri?) {
        if (uri == null) return
        
        viewModelScope.launch {
            when {
                uri.scheme == "suvmusic" && uri.host == "lastfm-auth" -> {
                    val token = uri.getQueryParameter("token")
                    // CSRF guard: refuse tokens that arrive without a recent
                    // in-app auth handshake. Blocks malicious apps / phishing
                    // pages that fire suvmusic://lastfm-auth?token=... to sign
                    // the victim into an attacker-controlled Last.fm account.
                    if (token == null) {
                        _events.emit(MainEvent.ShowToast("Invalid Last.fm callback"))
                    } else if (!sessionManager.isLastFmAuthPending()) {
                        _events.emit(MainEvent.ShowToast("Ignored unsolicited Last.fm login"))
                    } else {
                        sessionManager.clearLastFmAuthPending()
                        lastFmRepository.fetchSession(token)
                            .onSuccess { auth ->
                                sessionManager.setLastFmSession(auth.session.key, auth.session.name)
                                _events.emit(MainEvent.ShowToast("Connected to Last.fm as ${auth.session.name}"))
                            }.onFailure {
                                _events.emit(MainEvent.ShowToast("Failed to connect to Last.fm"))
                            }
                    }
                }
                uri.scheme == "suvmusic" -> {
                    when (val target = com.suvojeet.suvmusic.deeplink.DeepLinkHandler.parse(uri)) {
                        is com.suvojeet.suvmusic.deeplink.DeepLinkTarget.Song ->
                            _events.emit(MainEvent.PlayFromDeepLink(target.id))
                        is com.suvojeet.suvmusic.deeplink.DeepLinkTarget.Album ->
                            _events.emit(MainEvent.NavigateToAlbum(target.id))
                        is com.suvojeet.suvmusic.deeplink.DeepLinkTarget.Playlist ->
                            _events.emit(MainEvent.NavigateToPlaylist(target.id))
                        is com.suvojeet.suvmusic.deeplink.DeepLinkTarget.Artist ->
                            _events.emit(MainEvent.NavigateToArtist(target.id))
                        is com.suvojeet.suvmusic.deeplink.DeepLinkTarget.Search ->
                            _events.emit(MainEvent.NavigateToSearch(target.query))
                        com.suvojeet.suvmusic.deeplink.DeepLinkTarget.Recap ->
                            _events.emit(MainEvent.NavigateToRecap)
                        null -> Unit // unknown suvmusic:// URI — ignore
                    }
                }
                isJioSaavnLink(uri) -> {
                    val shared = remoteAudioRepository.resolveSharedLink(uri.toString())
                    when (shared) {
                        is com.suvojeet.suvmusic.data.repository.RemoteAudioRepository.SharedLink.SongLink ->
                            _events.emit(MainEvent.PlaySong(shared.song))
                        is com.suvojeet.suvmusic.data.repository.RemoteAudioRepository.SharedLink.AlbumLink ->
                            _events.emit(MainEvent.NavigateToAlbum(shared.albumId))
                        is com.suvojeet.suvmusic.data.repository.RemoteAudioRepository.SharedLink.PlaylistLink ->
                            _events.emit(MainEvent.NavigateToPlaylist(shared.playlistId))
                        is com.suvojeet.suvmusic.data.repository.RemoteAudioRepository.SharedLink.ArtistLink ->
                            _events.emit(MainEvent.NavigateToArtist(shared.artistId))
                        null -> _events.emit(MainEvent.ShowToast("Couldn't open this JioSaavn link"))
                    }
                }
                // Handle YouTube links
                isYouTubeLink(uri) -> {
                    val videoId = extractVideoId(uri)
                    if (videoId != null) {
                        _events.emit(MainEvent.PlayFromDeepLink(videoId))
                    }
                }
            }
        }
    }

    fun handleAudioIntent(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            _events.emit(MainEvent.PlayFromLocalUri(uri))
        }
    }

    private fun isJioSaavnLink(uri: Uri): Boolean =
        uri.scheme == "https" && (uri.host == "www.jiosaavn.com" || uri.host == "jiosaavn.com")

    private fun isYouTubeLink(uri: Uri): Boolean {
        val host = uri.host ?: return false
        return host.contains("youtube.com") || host.contains("youtu.be") || host.contains("music.youtube.com")
    }

    private fun extractVideoId(uri: Uri): String? {
        return try {
            val url = uri.toString()
            when {
                url.contains("youtu.be/") -> {
                    url.substringAfter("youtu.be/").substringBefore("?").substringBefore("&")
                }
                url.contains("/shorts/") -> {
                    url.substringAfter("/shorts/").substringBefore("?").substringBefore("&")
                }
                url.contains("v=") -> {
                    uri.getQueryParameter("v")
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    fun setPictureInPictureMode(inPip: Boolean) {
        _uiState.update { it.copy(isInPictureInPictureMode = inPip) }
    }
}
