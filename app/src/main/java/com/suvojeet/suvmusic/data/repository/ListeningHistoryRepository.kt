package com.suvojeet.suvmusic.data.repository

import com.suvojeet.suvmusic.core.data.local.dao.ListeningHistoryDao
import com.suvojeet.suvmusic.core.data.local.dao.ArtistStats
import com.suvojeet.suvmusic.core.data.local.dao.PlayEventDao
import com.suvojeet.suvmusic.core.data.local.entity.PlayEvent
import com.suvojeet.suvmusic.core.data.local.entity.ListeningHistory
import com.suvojeet.suvmusic.core.model.Song
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for managing listening history and generating recommendations.
 */
@Singleton
class ListeningHistoryRepository @Inject constructor(
    private val listeningHistoryDao: ListeningHistoryDao,
    private val playEventDao: PlayEventDao,
    val sessionManager: com.suvojeet.suvmusic.data.SessionManager
) {
    
    /**
     * Record a song play event.
     * Updates play count, total duration, and last played timestamp.
     */
    suspend fun recordPlay(
        song: Song,
        durationListenedMs: Long,
        wasSkipped: Boolean = false
    ) {
        if (sessionManager.isIncognitoModeEnabled()) return

        val existing = listeningHistoryDao.getHistoryForSong(song.id)
        
        val updated = if (existing != null) {
            // Update existing record
            val newPlayCount = existing.playCount + 1
            val newTotalDuration = existing.totalDurationMs + durationListenedMs
            val newSkipCount = if (wasSkipped) existing.skipCount + 1 else existing.skipCount
            
            // Calculate completion rate (how much of the song was listened to)
            val completionPercentage = if (song.duration > 0) {
                (durationListenedMs.toFloat() / song.duration.toFloat()) * 100f
            } else 0f
            
            // Update average completion rate
            val newCompletionRate = (existing.completionRate * existing.playCount + completionPercentage) / newPlayCount
            
            existing.copy(
                playCount = newPlayCount,
                totalDurationMs = newTotalDuration,
                lastPlayed = System.currentTimeMillis(),
                skipCount = newSkipCount,
                completionRate = newCompletionRate,
                songTitle = song.title, // Update in case metadata changed
                artist = song.artist,
                thumbnailUrl = song.thumbnailUrl,
                album = song.album,
                duration = song.duration,
                localUri = song.localUri,
                releaseDate = song.releaseDate
            )
        } else {
            // Create new record
            val completionPercentage = if (song.duration > 0) {
                (durationListenedMs.toFloat() / song.duration.toFloat()) * 100f
            } else 0f
            
            ListeningHistory(
                songId = song.id,
                songTitle = song.title,
                artist = song.artist,
                thumbnailUrl = song.thumbnailUrl,
                playCount = 1,
                totalDurationMs = durationListenedMs,
                lastPlayed = System.currentTimeMillis(),
                firstPlayed = System.currentTimeMillis(),
                skipCount = if (wasSkipped) 1 else 0,
                completionRate = completionPercentage,
                isLiked = false,
                artistId = song.artistId,
                source = when (song.source) {
                    com.suvojeet.suvmusic.core.model.SongSource.YOUTUBE -> "YOUTUBE"
                    com.suvojeet.suvmusic.core.model.SongSource.YOUTUBE_MUSIC -> "YOUTUBE"
                    com.suvojeet.suvmusic.core.model.SongSource.REMOTE -> "REMOTE"
                    com.suvojeet.suvmusic.core.model.SongSource.LOCAL -> "LOCAL"
                    com.suvojeet.suvmusic.core.model.SongSource.DOWNLOADED -> "DOWNLOADED"
                },
                album = song.album,
                duration = song.duration,
                localUri = song.localUri,
                releaseDate = song.releaseDate
            )
        }
        
        listeningHistoryDao.upsert(updated)
        playEventDao.insert(
            PlayEvent(
                songId = song.id,
                songTitle = song.title,
                artist = song.artist,
                album = song.album,
                thumbnailUrl = song.thumbnailUrl,
                source = updated.source,
                playedAt = System.currentTimeMillis(),
                listenedMs = durationListenedMs,
                skipped = wasSkipped
            )
        )
        sessionManager.recordListeningActivity(System.currentTimeMillis(), durationListenedMs)
    }
    
    /**
     * Imports plays that happened outside the app (YouTube Music history) at the times
     * given. Songs already in local history are left alone — the app reports its own plays
     * to YouTube, so they'd otherwise come back as duplicates — and nothing is counted
     * towards listening stats/streaks, which only reflect listening in this app.
     *
     * @return how many songs were added.
     */
    suspend fun importExternalPlays(plays: List<Pair<Song, Long>>): Int {
        if (sessionManager.isIncognitoModeEnabled()) return 0
        var imported = 0
        for ((song, playedAt) in plays) {
            if (listeningHistoryDao.getHistoryForSong(song.id) != null) continue
            val source = when (song.source) {
                com.suvojeet.suvmusic.core.model.SongSource.YOUTUBE,
                com.suvojeet.suvmusic.core.model.SongSource.YOUTUBE_MUSIC -> "YOUTUBE"
                com.suvojeet.suvmusic.core.model.SongSource.REMOTE -> "REMOTE"
                com.suvojeet.suvmusic.core.model.SongSource.LOCAL -> "LOCAL"
                com.suvojeet.suvmusic.core.model.SongSource.DOWNLOADED -> "DOWNLOADED"
            }
            listeningHistoryDao.upsert(
                ListeningHistory(
                    songId = song.id,
                    songTitle = song.title,
                    artist = song.artist,
                    thumbnailUrl = song.thumbnailUrl,
                    playCount = 1,
                    totalDurationMs = song.duration,
                    lastPlayed = playedAt,
                    firstPlayed = playedAt,
                    skipCount = 0,
                    completionRate = if (song.duration > 0) 100f else 0f,
                    isLiked = false,
                    artistId = song.artistId,
                    source = source,
                    album = song.album,
                    duration = song.duration,
                    localUri = song.localUri,
                    releaseDate = song.releaseDate
                )
            )
            playEventDao.insert(
                PlayEvent(
                    songId = song.id,
                    songTitle = song.title,
                    artist = song.artist,
                    album = song.album,
                    thumbnailUrl = song.thumbnailUrl,
                    source = source,
                    playedAt = playedAt,
                    listenedMs = song.duration,
                    skipped = false
                )
            )
            imported++
        }
        return imported
    }

    /**
     * Mark a song as liked. No-op if the song has no history entry yet —
     * use [markSongAsLiked] when the caller wants the like to be persisted
     * for songs that haven't been played (e.g. liking from the queue/search).
     */
    suspend fun markAsLiked(songId: String, isLiked: Boolean) {
        val existing = listeningHistoryDao.getHistoryForSong(songId)
        existing?.let {
            listeningHistoryDao.upsert(it.copy(isLiked = isLiked))
        }
    }

    /**
     * Mark a song as liked, creating a zero-play history row if one
     * doesn't yet exist. This is the path used for the local-only like
     * flow (user not signed in to YT Music), where the like must persist
     * even before the song has been played.
     */
    suspend fun markSongAsLiked(song: Song, isLiked: Boolean) {
        val existing = listeningHistoryDao.getHistoryForSong(song.id)
        val row = existing?.copy(isLiked = isLiked) ?: ListeningHistory(
            songId = song.id,
            songTitle = song.title,
            artist = song.artist,
            thumbnailUrl = song.thumbnailUrl,
            playCount = 0,
            totalDurationMs = 0L,
            lastPlayed = 0L,
            firstPlayed = System.currentTimeMillis(),
            skipCount = 0,
            completionRate = 0f,
            isLiked = isLiked,
            artistId = song.artistId,
            source = when (song.source) {
                com.suvojeet.suvmusic.core.model.SongSource.YOUTUBE -> "YOUTUBE"
                com.suvojeet.suvmusic.core.model.SongSource.YOUTUBE_MUSIC -> "YOUTUBE"
                com.suvojeet.suvmusic.core.model.SongSource.REMOTE -> "REMOTE"
                com.suvojeet.suvmusic.core.model.SongSource.LOCAL -> "LOCAL"
                com.suvojeet.suvmusic.core.model.SongSource.DOWNLOADED -> "DOWNLOADED"
            },
            album = song.album,
            duration = song.duration,
            localUri = song.localUri,
            releaseDate = song.releaseDate
        )
        listeningHistoryDao.upsert(row)
    }

    /** Returns the local liked state for [songId] (false if no history row exists). */
    suspend fun isSongLiked(songId: String): Boolean {
        return listeningHistoryDao.getHistoryForSong(songId)?.isLiked == true
    }
    
    /**
     * Get top played songs.
     */
    fun getTopSongs(limit: Int = 50): Flow<List<ListeningHistory>> {
        return listeningHistoryDao.getTopSongs(limit)
    }
    
    /**
     * Get recently played songs.
     */
    fun getRecentlyPlayed(limit: Int = 20): Flow<List<ListeningHistory>> {
        return listeningHistoryDao.getRecentlyPlayed(limit)
    }
    
    /**
     * Get history for the last N days.
     */
    fun getHistoryForTimePeriod(days: Int): Flow<List<ListeningHistory>> {
        val timestamp = System.currentTimeMillis() - (days * 24 * 60 * 60 * 1000L)
        return listeningHistoryDao.getHistoryAfter(timestamp)
    }
    
    /**
     * Get songs trending in the last N days.
     */
    fun getRecentTrendingSongs(daysAgo: Int = 7): Flow<List<ListeningHistory>> {
        val timestamp = System.currentTimeMillis() - (daysAgo * 24 * 60 * 60 * 1000L)
        return listeningHistoryDao.getRecentTopSongs(timestamp)
    }
    
    /**
     * Get top artists.
     */
    suspend fun getTopArtists(limit: Int = 10): List<ArtistStats> {
        return listeningHistoryDao.getTopArtists(limit)
    }
    
    /**
     * Get listening statistics.
     */
    suspend fun getListeningStats(): ListeningStats {
        val totalSongs = listeningHistoryDao.getTotalSongsCount()
        val totalTimeMs = listeningHistoryDao.getTotalListeningTime() ?: 0L
        return ListeningStats(
            totalSongsPlayed = totalSongs,
            totalListeningTimeMs = totalTimeMs,
            totalPlays = listeningHistoryDao.getTotalPlayCount() ?: 0
        )
    }
    
    fun observePlayEventsSince(since: Long): Flow<List<PlayEvent>> = playEventDao.observeSince(since)

    fun observeFirstPlayEventTime(): Flow<Long?> = playEventDao.observeFirstEventTime()

    /**
     * Songs played most this week, then this month, topped up from listening history for
     * the time before per-play logging. Songs skipped more often than finished are left out.
     */
    suspend fun replayMix(limit: Int = 50): List<Song> {
        val now = System.currentTimeMillis()
        val day = 24L * 60 * 60 * 1000
        val history = listeningHistoryDao.getAllHistory().associateBy { it.songId }
        val out = LinkedHashMap<String, Song>()

        fun skippedTooOften(id: String): Boolean {
            val row = history[id] ?: return false
            return row.playCount >= 4 && row.skipCount * 2 > row.playCount
        }

        listOf(7L, 30L).forEach { days ->
            playEventDao.topSongsSince(now - days * day, limit).forEach { pc ->
                if (out.size < limit && pc.songId !in out && !skippedTooOften(pc.songId)) {
                    val row = history[pc.songId]
                    out[pc.songId] = Song(
                        id = pc.songId,
                        title = pc.songTitle,
                        artist = pc.artist,
                        album = pc.album.ifBlank { row?.album.orEmpty() },
                        duration = row?.duration ?: 0L,
                        thumbnailUrl = pc.thumbnailUrl ?: row?.thumbnailUrl,
                        source = sourceOf(pc.source),
                        localUri = row?.localUri,
                        artistId = row?.artistId
                    )
                }
            }
        }

        if (out.size < limit) {
            history.values
                .filter { it.playCount > 1 && it.lastPlayed >= now - 30 * day && it.songId !in out && !skippedTooOften(it.songId) }
                .sortedByDescending { it.playCount }
                .take(limit - out.size)
                .forEach { row ->
                    out[row.songId] = Song(
                        id = row.songId,
                        title = row.songTitle,
                        artist = row.artist,
                        album = row.album,
                        duration = row.duration,
                        thumbnailUrl = row.thumbnailUrl,
                        source = sourceOf(row.source),
                        localUri = row.localUri,
                        artistId = row.artistId
                    )
                }
        }
        return out.values.toList()
    }

    /** Songs liked on this device, most recently played first. */
    suspend fun getLocallyLikedSongs(): List<Song> =
        listeningHistoryDao.getAllHistory()
            .filter { it.isLiked }
            .sortedByDescending { it.lastPlayed }
            .map { row ->
                Song(
                    id = row.songId,
                    title = row.songTitle,
                    artist = row.artist,
                    album = row.album,
                    duration = row.duration,
                    thumbnailUrl = row.thumbnailUrl,
                    source = sourceOf(row.source),
                    localUri = row.localUri,
                    artistId = row.artistId
                )
            }

    private fun sourceOf(name: String): com.suvojeet.suvmusic.core.model.SongSource =
        runCatching { com.suvojeet.suvmusic.core.model.SongSource.valueOf(name) }
            .getOrDefault(com.suvojeet.suvmusic.core.model.SongSource.YOUTUBE)

    suspend fun removeFromHistory(songIds: List<String>) {
        if (songIds.isEmpty()) return
        playEventDao.deleteForSongs(songIds)
        listeningHistoryDao.hideFromHistory(songIds)
    }

    /**
     * Get the first ever track played.
     */
    suspend fun getListeningActivityLog(): com.suvojeet.suvmusic.data.ListeningActivityLog =
        sessionManager.getListeningActivityLog()

    suspend fun getFirstEverTrack(): ListeningHistory? {
        return listeningHistoryDao.getFirstEverTrack()
    }

    /**
     * Clear all listening history.
     */
    suspend fun clearHistory() {
        listeningHistoryDao.clearAll()
        playEventDao.clearAll()
        sessionManager.clearListeningActivityLog()
    }
    
    /**
     * Clean up old entries (older than 90 days).
     */
    suspend fun cleanupOldEntries(daysToKeep: Int = 90) {
        val timestamp = System.currentTimeMillis() - (daysToKeep * 24 * 60 * 60 * 1000L)
        listeningHistoryDao.deleteOldEntries(timestamp)
    }
}

/**
 * Listening statistics data class.
 */
data class ListeningStats(
    val totalSongsPlayed: Int,
    val totalListeningTimeMs: Long,
    val totalPlays: Int = 0
)
