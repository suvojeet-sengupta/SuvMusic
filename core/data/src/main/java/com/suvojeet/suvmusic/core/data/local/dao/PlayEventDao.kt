package com.suvojeet.suvmusic.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.suvojeet.suvmusic.core.data.local.entity.PlayEvent

@Dao
interface PlayEventDao {

    @Insert
    suspend fun insert(event: PlayEvent)

    @Query("SELECT * FROM play_events WHERE playedAt >= :startMs AND playedAt < :endMs ORDER BY playedAt ASC")
    suspend fun getEventsBetween(startMs: Long, endMs: Long): List<PlayEvent>

    @Query("SELECT MIN(playedAt) FROM play_events")
    suspend fun getFirstEventTime(): Long?

    @Query("SELECT COUNT(*) FROM play_events WHERE playedAt >= :startMs AND playedAt < :endMs")
    suspend fun countBetween(startMs: Long, endMs: Long): Int

    @Query("DELETE FROM play_events")
    suspend fun clearAll()
}
