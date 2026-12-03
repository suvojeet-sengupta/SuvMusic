package com.suvojeet.suvmusic.core.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One row per play, so yearly recaps can count plays inside an exact date range. */
@Entity(
    tableName = "play_events",
    indices = [Index("playedAt"), Index("songId")]
)
data class PlayEvent(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val songId: String,
    val songTitle: String,
    val artist: String,
    val album: String = "",
    val thumbnailUrl: String? = null,
    val source: String = "YOUTUBE",
    val playedAt: Long,
    val listenedMs: Long,
    val skipped: Boolean = false
)
