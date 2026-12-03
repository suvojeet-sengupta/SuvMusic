package com.suvojeet.suvmusic.ui.screens.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvojeet.suvmusic.core.data.local.entity.ListeningHistory
import com.suvojeet.suvmusic.core.data.local.entity.PlayEvent
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.data.repository.ListeningHistoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** One song in a history group; [plays] counts every play of it inside that group. */
data class HistoryEntry(
    val song: Song,
    val lastPlayedAt: Long,
    val plays: Int
)

data class HistoryGroup(
    val label: String,
    val entries: List<HistoryEntry>
)

class RecentsViewModel(
    private val repository: ListeningHistoryRepository,
    private val downloadRepository: com.suvojeet.suvmusic.data.repository.DownloadRepository,
    private val musicPlayer: com.suvojeet.suvmusic.player.MusicPlayer
) : ViewModel() {

    val incognitoModeEnabled: StateFlow<Boolean> = repository.sessionManager.incognitoModeEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _selectedSongs = MutableStateFlow<Set<String>>(emptySet())
    val selectedSongs = _selectedSongs.asStateFlow()

    private val since = System.currentTimeMillis() - HISTORY_DAYS * DAY_MS

    /** Every play from the last [HISTORY_DAYS] days, newest first, grouped like YouTube Music. */
    val history: StateFlow<List<HistoryGroup>?> = combine(
        repository.observePlayEventsSince(since),
        repository.getHistoryForTimePeriod(HISTORY_DAYS),
        repository.observeFirstPlayEventTime()
    ) { events, rows, firstEvent -> buildGroups(events, rows, firstEvent) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun toggleSelection(songId: String) {
        _selectedSongs.update { current ->
            if (current.contains(songId)) current - songId else current + songId
        }
    }

    fun clearSelection() {
        _selectedSongs.value = emptySet()
    }

    fun setIncognitoMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.sessionManager.setIncognitoModeEnabled(enabled)
        }
    }

    fun downloadSong(song: Song) {
        viewModelScope.launch {
            downloadRepository.downloadSong(song)
        }
    }

    fun playNext(song: Song) {
        musicPlayer.playNext(listOf(song))
    }

    fun addToQueue(song: Song) {
        musicPlayer.addToQueue(listOf(song))
    }

    fun removeFromHistory(songIds: Collection<String>) {
        val ids = songIds.toList()
        clearSelection()
        viewModelScope.launch { repository.removeFromHistory(ids) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    private fun buildGroups(
        events: List<PlayEvent>,
        rows: List<ListeningHistory>,
        firstEvent: Long?
    ): List<HistoryGroup> {
        val rowById = rows.associateBy { it.songId }
        val plays = ArrayList<Pair<Song, Long>>(events.size + rows.size)
        events.forEach { e -> plays += songFor(e, rowById[e.songId]) to e.playedAt }
        // Songs last played before per-play tracking began only exist as one history row.
        val cutoff = firstEvent ?: Long.MAX_VALUE
        rows.filter { it.lastPlayed in since until cutoff && it.playCount > 0 }
            .forEach { plays += it.toSong() to it.lastPlayed }
        plays.sortByDescending { it.second }

        val now = Calendar.getInstance()
        val groups = LinkedHashMap<String, LinkedHashMap<String, HistoryEntry>>()
        for ((song, at) in plays) {
            val label = groupLabel(at, now)
            val bucket = groups.getOrPut(label) { LinkedHashMap() }
            val existing = bucket[song.id]
            bucket[song.id] = existing?.copy(plays = existing.plays + 1) ?: HistoryEntry(song, at, 1)
        }
        return groups.map { (label, bucket) -> HistoryGroup(label, bucket.values.toList()) }
    }

    private fun groupLabel(at: Long, now: Calendar): String {
        val played = Calendar.getInstance().apply { timeInMillis = at }
        val daysAgo = daysBetween(played, now)
        return when {
            daysAgo <= 0 -> "Today"
            daysAgo == 1 -> "Yesterday"
            daysAgo < 7 -> "This week"
            daysAgo < 14 -> "Last week"
            played.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                played.get(Calendar.MONTH) == now.get(Calendar.MONTH) -> "Earlier this month"
            played.get(Calendar.YEAR) == now.get(Calendar.YEAR) ->
                SimpleDateFormat("MMMM", Locale.getDefault()).format(Date(at))
            else -> SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(at))
        }
    }

    private fun daysBetween(from: Calendar, to: Calendar): Int {
        fun noon(c: Calendar) = (c.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return Math.round((noon(to) - noon(from)).toDouble() / DAY_MS).toInt()
    }

    private fun songFor(event: PlayEvent, row: ListeningHistory?): Song = Song(
        id = event.songId,
        title = event.songTitle,
        artist = event.artist,
        album = event.album.ifBlank { row?.album.orEmpty() },
        duration = row?.duration ?: 0L,
        thumbnailUrl = event.thumbnailUrl ?: row?.thumbnailUrl,
        source = sourceOf(event.source),
        localUri = row?.localUri,
        artistId = row?.artistId
    )

    private fun ListeningHistory.toSong(): Song = Song(
        id = songId,
        title = songTitle,
        artist = artist,
        album = album,
        duration = duration,
        thumbnailUrl = thumbnailUrl,
        source = sourceOf(source),
        localUri = localUri,
        artistId = artistId
    )

    private fun sourceOf(name: String): SongSource =
        runCatching { SongSource.valueOf(name) }.getOrDefault(SongSource.YOUTUBE)

    private companion object {
        const val HISTORY_DAYS = 90
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
