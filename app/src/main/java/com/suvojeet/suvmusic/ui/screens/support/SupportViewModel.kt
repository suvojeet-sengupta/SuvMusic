package com.suvojeet.suvmusic.ui.screens.support

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.data.repository.ListeningHistoryRepository
import com.suvojeet.suvmusic.player.MusicPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SupportStats(
    val songs: Int = 0,
    val hours: Long = 0,
    val topArtist: String? = null
)

class SupportViewModel(
    musicPlayer: MusicPlayer,
    private val listeningHistoryRepository: ListeningHistoryRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    val currentSong: StateFlow<Song?> = musicPlayer.playerState
        .map { it.currentSong }
        .distinctUntilChanged { a, b -> a?.id == b?.id }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), musicPlayer.playerState.value.currentSong)

    val playingFlow: Flow<Boolean> = musicPlayer.playerState
        .map { it.isPlaying }
        .distinctUntilChanged()

    val promptEnabled: StateFlow<Boolean> = sessionManager.supportPromptEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val supporterSince: StateFlow<Long?> = sessionManager.supporterSinceFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _stats = MutableStateFlow(SupportStats())
    val stats: StateFlow<SupportStats> = _stats.asStateFlow()

    fun refreshStats() {
        viewModelScope.launch {
            _stats.value = withContext(Dispatchers.IO) {
                runCatching {
                    val s = listeningHistoryRepository.getListeningStats()
                    SupportStats(
                        songs = s.totalSongsPlayed,
                        hours = s.totalListeningTimeMs / 3_600_000L,
                        topArtist = listeningHistoryRepository.getTopArtists(1).firstOrNull()?.artist?.takeIf { it.isNotBlank() }
                    )
                }.getOrDefault(SupportStats())
            }
        }
    }

    suspend fun addPlaytime(stepMs: Long): Boolean = sessionManager.addSupportPlaytime(
        stepMs = stepMs,
        now = System.currentTimeMillis(),
        firstAfterMs = FIRST_PROMPT_AFTER_MS,
        gapMs = PROMPT_GAP_MS,
        gapPlaytimeMs = PROMPT_GAP_PLAYTIME_MS
    )

    fun snooze(days: Int) {
        viewModelScope.launch {
            sessionManager.snoozeSupportPrompt(System.currentTimeMillis() + days * DAY_MS)
        }
    }

    fun markSupporter() {
        viewModelScope.launch { sessionManager.markSupporter(System.currentTimeMillis()) }
    }

    fun setPromptEnabled(enabled: Boolean) {
        viewModelScope.launch { sessionManager.setSupportPromptEnabled(enabled) }
    }

    companion object {
        private const val DAY_MS = 24L * 60 * 60 * 1000
        const val FIRST_PROMPT_AFTER_MS = 5L * 60 * 1000
        const val PROMPT_GAP_MS = 21L * DAY_MS
        const val PROMPT_GAP_PLAYTIME_MS = 60L * 60 * 1000
    }
}
