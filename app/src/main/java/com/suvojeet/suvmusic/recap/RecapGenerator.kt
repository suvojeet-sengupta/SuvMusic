package com.suvojeet.suvmusic.recap

import com.suvojeet.suvmusic.core.data.local.dao.LibraryDao
import com.suvojeet.suvmusic.core.data.local.dao.ListeningHistoryDao
import com.suvojeet.suvmusic.core.data.local.dao.PlayEventDao
import com.suvojeet.suvmusic.core.data.local.dao.SongGenreDao
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.recommendation.GenreTaxonomy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Collects play events, listening history, the day/hour activity log, cached genres and the library into a [RecapReport]. */
@Singleton
class RecapGenerator @Inject constructor(
    private val listeningHistoryDao: ListeningHistoryDao,
    private val playEventDao: PlayEventDao,
    private val songGenreDao: SongGenreDao,
    private val libraryDao: LibraryDao,
    private val sessionManager: SessionManager
) {

    suspend fun generate(year: Int = RecapSchedule.availableYear()): RecapReport =
        generateWindow(year, RecapSchedule.yearStart(year), RecapSchedule.yearEnd(year))

    /** Same aggregation over any [start, end) window, labelled with [year]. */
    suspend fun generateWindow(year: Int, start: Long, end: Long): RecapReport = withContext(Dispatchers.IO) {

        val plays = playEventDao.getEventsBetween(start, end).map {
            RecapPlay(
                songId = it.songId,
                title = it.songTitle,
                artist = it.artist,
                album = it.album,
                thumbnailUrl = it.thumbnailUrl,
                playedAt = it.playedAt,
                listenedMs = it.listenedMs,
                skipped = it.skipped,
                source = it.source
            )
        }
        val history = listeningHistoryDao.getAllHistory().map {
            RecapHistoryRow(
                songId = it.songId,
                title = it.songTitle,
                artist = it.artist,
                album = it.album,
                thumbnailUrl = it.thumbnailUrl,
                playCount = it.playCount,
                totalDurationMs = it.totalDurationMs,
                firstPlayed = it.firstPlayed,
                lastPlayed = it.lastPlayed,
                skipCount = it.skipCount,
                isLiked = it.isLiked,
                source = it.source,
                localUri = it.localUri
            )
        }
        val cachedGenres = songGenreDao.getAllGenres().associate { it.songId to it.toFloatArray() }
        val activity = sessionManager.getListeningActivityLog()
        val playlistsAdded = libraryDao.getAllItemsSync().count { it.type == "PLAYLIST" && it.timestamp in start until end }

        RecapAggregator.build(
            RecapInputs(
                year = year,
                start = start,
                end = end,
                plays = plays,
                firstEventTime = playEventDao.getFirstEventTime(),
                history = history,
                msByDay = activity.msByDay,
                lifetimeMsByHour = activity.msByHour,
                playlistsAdded = playlistsAdded,
                genreNames = GenreTaxonomy.GENRES.toList(),
                genreVector = { songId, title, artist ->
                    cachedGenres[songId]?.takeIf { GenreTaxonomy.isNonZero(it) }
                        ?: GenreTaxonomy.inferGenreVector(title, artist)
                }
            )
        )
    }

    /** Cheap check used before notifying: any listening recorded in [year]. */
    suspend fun hasListening(year: Int): Boolean = withContext(Dispatchers.IO) {
        val start = RecapSchedule.yearStart(year)
        val end = RecapSchedule.yearEnd(year)
        playEventDao.countBetween(start, end) > 0 ||
            listeningHistoryDao.getAllHistory().any { it.playCount > 0 && it.lastPlayed in start until end }
    }
}
