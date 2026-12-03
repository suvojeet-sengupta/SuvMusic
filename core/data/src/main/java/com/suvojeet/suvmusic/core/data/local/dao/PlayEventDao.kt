package com.suvojeet.suvmusic.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.suvojeet.suvmusic.core.data.local.entity.PlayEvent
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayEventDao {

    @Insert
    suspend fun insert(event: PlayEvent)

    @Insert
    suspend fun insertAll(events: List<PlayEvent>)

    /** "songId:playedAt" for every stored play, used to skip duplicates on re-import. */
    @Query("SELECT songId || ':' || playedAt FROM play_events")
    suspend fun allPlayKeys(): List<String>

    @Query("SELECT * FROM play_events WHERE playedAt >= :startMs AND playedAt < :endMs ORDER BY playedAt ASC")
    suspend fun getEventsBetween(startMs: Long, endMs: Long): List<PlayEvent>

    @Query("SELECT MIN(playedAt) FROM play_events")
    suspend fun getFirstEventTime(): Long?

    @Query("SELECT COUNT(*) FROM play_events WHERE playedAt >= :startMs AND playedAt < :endMs")
    suspend fun countBetween(startMs: Long, endMs: Long): Int

    @Query("DELETE FROM play_events")
    suspend fun clearAll()

    @Query("SELECT * FROM play_events WHERE playedAt >= :since ORDER BY playedAt DESC")
    fun observeSince(since: Long): Flow<List<PlayEvent>>

    @Query("SELECT MIN(playedAt) FROM play_events")
    fun observeFirstEventTime(): Flow<Long?>

    @Query("DELETE FROM play_events WHERE songId IN (:songIds)")
    suspend fun deleteForSongs(songIds: List<String>)

    /** Most played songs since [since], ignoring plays that were skipped. */
    @Query(
        """
        SELECT songId, songTitle, artist, album, thumbnailUrl, source,
               COUNT(*) AS plays, MAX(playedAt) AS lastPlayed
        FROM play_events
        WHERE playedAt >= :since AND skipped = 0
        GROUP BY songId
        ORDER BY plays DESC, lastPlayed DESC
        LIMIT :limit
        """
    )
    suspend fun topSongsSince(since: Long, limit: Int): List<PlayCount>
}

data class PlayCount(
    val songId: String,
    val songTitle: String,
    val artist: String,
    val album: String,
    val thumbnailUrl: String?,
    val source: String,
    val plays: Int,
    val lastPlayed: Long
)
