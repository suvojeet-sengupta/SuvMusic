/*
 * Schema detection and the per-app readers are ported from Metrolist's ForeignLibraryImport.kt
 * (MetrolistGroup/Metrolist, GPL-3.0). SuvMusic is GPL-3.0 as well.
 */
package com.suvojeet.suvmusic.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.suvojeet.suvmusic.core.data.local.dao.ListeningHistoryDao
import com.suvojeet.suvmusic.core.data.local.dao.PlayEventDao
import com.suvojeet.suvmusic.core.data.local.entity.ListeningHistory
import com.suvojeet.suvmusic.core.data.local.entity.PlayEvent
import com.suvojeet.suvmusic.core.domain.repository.LibraryRepository
import com.suvojeet.suvmusic.core.model.Playlist
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

enum class ForeignApp(val label: String) {
    INNERTUNE("InnerTune"),
    VIMUSIC("ViMusic / RiMusic"),
    KREATE("Kreate"),
    SIMPMUSIC("your old music app")
}

data class ForeignImportSummary(
    val app: ForeignApp,
    val playlists: Int,
    val likes: Int,
    val plays: Int
) {
    val message: String
        get() = buildList {
            if (playlists > 0) add("$playlists ${if (playlists == 1) "playlist" else "playlists"}")
            if (likes > 0) add("$likes liked ${if (likes == 1) "song" else "songs"}")
            if (plays > 0) add("$plays plays")
        }.let { parts ->
            if (parts.isEmpty()) "Nothing new to import from ${app.label}"
            else "Imported ${parts.joinToString(", ")} from ${app.label}"
        }
}

class UnsupportedBackupException : IllegalArgumentException(
    "This file isn't a backup SuvMusic can read. Pick a backup file exported from your old music app."
)

/** Reads another music app's backup (a SQLite file or a zip holding one) into SuvMusic. */
@Singleton
class ForeignBackupImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val listeningHistoryDao: ListeningHistoryDao,
    private val playEventDao: PlayEventDao
) {

    suspend fun import(uri: Uri): Result<ForeignImportSummary> = withContext(Dispatchers.IO) {
        val staging = File(context.cacheDir, "foreign_import").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val candidates = context.contentResolver.openInputStream(uri)?.use { stage(it, staging) }
                ?: return@withContext Result.failure(IllegalStateException("Couldn't open the file"))
            val library = candidates.firstNotNullOfOrNull { file ->
                runCatching {
                    SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                        db.readForeignLibrary()
                    }
                }.getOrNull()
            } ?: return@withContext Result.failure(UnsupportedBackupException())
            Result.success(save(library))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            staging.deleteRecursively()
        }
    }

    /** Copies the input out as SQLite files: the file itself, or every SQLite file inside a zip. */
    private fun stage(input: InputStream, dir: File): List<File> {
        val raw = File(dir, "input")
        raw.outputStream().use { input.copyTo(it) }
        if (raw.isSqlite()) return listOf(raw)

        val out = ArrayList<File>()
        val _ = runCatching {
            ZipInputStream(raw.inputStream().buffered()).use { zip ->
                var entries = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++entries > MAX_ZIP_ENTRIES) break
                    if (entry.isDirectory) continue
                    val target = File(dir, "candidate_${out.size}.db")
                    target.outputStream().use { zip.copyTo(it) }
                    if (target.isSqlite()) out += target else target.delete()
                }
            }
        }
        raw.delete()
        return out
    }

    private fun File.isSqlite(): Boolean = runCatching {
        inputStream().use { stream ->
            val header = ByteArray(SQLITE_HEADER.size)
            stream.read(header) == header.size && header.contentEquals(SQLITE_HEADER)
        }
    }.getOrDefault(false)

    private suspend fun save(library: ForeignLibrary): ForeignImportSummary {
        val known = library.songs.filter { !it.isLocal && YOUTUBE_ID.matches(it.id) }.associateBy { it.id }
        val existingTitles = libraryRepository.getSavedPlaylists().first().map { it.name.trim().lowercase() }.toMutableSet()
        var playlistCount = 0

        fun songsFor(ids: List<String>) = ids.mapNotNull { known[it]?.toSong() }.distinctBy { it.id }

        suspend fun savePlaylist(title: String, songs: List<Song>): Boolean {
            if (songs.isEmpty() || title.isBlank() || title.trim().lowercase() in existingTitles) return false
            val id = "local_" + UUID.randomUUID().toString()
            libraryRepository.savePlaylist(Playlist(id, title.trim(), "You", songs.first().thumbnailUrl, emptyList()))
            libraryRepository.savePlaylistSongs(id, songs)
            existingTitles += title.trim().lowercase()
            return true
        }

        library.playlists.forEach { p -> if (savePlaylist(p.name, songsFor(p.songIds))) playlistCount++ }

        val liked = known.values.filter { it.liked }.sortedByDescending { it.likedAt ?: 0L }
        val likedPlaylistTitle = "Imported liked songs"
        if (savePlaylist(likedPlaylistTitle, liked.map { it.toSong() })) playlistCount++

        val existingKeys = playEventDao.allPlayKeys().toHashSet()
        val newPlays = library.plays.filter { play ->
            play.playedAt > 0 && play.songId in known && existingKeys.add("${play.songId}:${play.playedAt}")
        }
        newPlays.chunked(500).forEach { chunk ->
            playEventDao.insertAll(chunk.map { play ->
                val song = known.getValue(play.songId)
                PlayEvent(
                    songId = song.id,
                    songTitle = song.title,
                    artist = song.artistLine,
                    album = song.albumName.orEmpty(),
                    thumbnailUrl = song.thumbnailUrl,
                    source = SongSource.YOUTUBE.name,
                    playedAt = play.playedAt,
                    listenedMs = play.playTimeMs.coerceAtLeast(0L)
                )
            })
        }

        val playsBySong = newPlays.groupBy { it.songId }
        val touched = (playsBySong.keys + liked.map { it.id }).toSet()
        val existing = listeningHistoryDao.getAllHistory().associateBy { it.songId }
        val rows = touched.mapNotNull { id ->
            val song = known[id] ?: return@mapNotNull null
            val plays = playsBySong[id].orEmpty()
            val first = plays.minOfOrNull { it.playedAt }
            val last = plays.maxOfOrNull { it.playedAt }
            val row = existing[id]
            if (row != null) {
                row.copy(
                    playCount = row.playCount + plays.size,
                    totalDurationMs = row.totalDurationMs + plays.sumOf { it.playTimeMs.coerceAtLeast(0L) },
                    firstPlayed = listOfNotNull(row.firstPlayed.takeIf { it > 0 }, first).minOrNull() ?: row.firstPlayed,
                    lastPlayed = maxOf(row.lastPlayed, last ?: 0L),
                    isLiked = row.isLiked || song.liked
                )
            } else {
                ListeningHistory(
                    songId = id,
                    songTitle = song.title,
                    artist = song.artistLine,
                    thumbnailUrl = song.thumbnailUrl,
                    album = song.albumName.orEmpty(),
                    duration = (song.durationSeconds ?: 0) * 1000L,
                    playCount = plays.size,
                    totalDurationMs = plays.sumOf { it.playTimeMs.coerceAtLeast(0L) },
                    lastPlayed = last ?: 0L,
                    firstPlayed = first ?: (song.likedAt ?: System.currentTimeMillis()),
                    isLiked = song.liked,
                    artistId = song.artists.firstOrNull()?.id
                )
            }
        }
        rows.chunked(500).forEach { listeningHistoryDao.upsertAll(it) }

        return ForeignImportSummary(library.app, playlistCount, liked.size, newPlays.size)
    }

    private fun ForeignSong.toSong() = Song(
        id = id,
        title = title,
        artist = artistLine,
        album = albumName.orEmpty(),
        duration = (durationSeconds ?: 0) * 1000L,
        thumbnailUrl = thumbnailUrl,
        source = SongSource.YOUTUBE,
        artistId = artists.firstOrNull()?.id
    )

    private companion object {
        val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        val YOUTUBE_ID = Regex("^[A-Za-z0-9_-]{11}$")
        const val MAX_ZIP_ENTRIES = 4096
    }
}

// region Readers

internal class ForeignArtist(val id: String?, val name: String)

internal class ForeignSong(
    val id: String,
    val title: String,
    val artists: List<ForeignArtist>,
    val albumName: String?,
    val durationSeconds: Int?,
    val thumbnailUrl: String?,
    val liked: Boolean,
    val likedAt: Long?,
    val isLocal: Boolean
) {
    val artistLine: String get() = artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" }
}

internal class ForeignPlaylist(val name: String, val songIds: List<String>)

internal class ForeignPlay(val songId: String, val playedAt: Long, val playTimeMs: Long)

internal class ForeignLibrary(
    val app: ForeignApp,
    val songs: List<ForeignSong>,
    val playlists: List<ForeignPlaylist>,
    val plays: List<ForeignPlay>
)

private class Row(private val cursor: Cursor, private val columns: Map<String, Int>) {
    private fun index(column: String) = columns[column.lowercase()]?.takeUnless(cursor::isNull)
    fun text(column: String): String? = index(column)?.let(cursor::getString)
    fun long(column: String): Long? = index(column)?.let(cursor::getLong)
}

private fun <T> SQLiteDatabase.rows(sql: String, map: (Row) -> T): List<T> =
    rawQuery(sql, null).use { cursor ->
        val columns = cursor.columnNames.withIndex().associate { (i, name) -> name.lowercase() to i }
        val row = Row(cursor, columns)
        buildList { while (cursor.moveToNext()) add(map(row)) }
    }

private fun SQLiteDatabase.tableColumns(): Map<String, Set<String>> {
    val names = rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'") { it.text("name").orEmpty() }
    return names.associate { name ->
        name.lowercase() to rows("PRAGMA table_info(\"${name.replace("\"", "\"\"")}\")") { it.text("name").orEmpty().lowercase() }.toSet()
    }
}

private fun SQLiteDatabase.detect(tables: Map<String, Set<String>>): ForeignApp? {
    fun has(table: String, vararg columns: String) =
        tables[table.lowercase()]?.containsAll(columns.map(String::lowercase)) == true
    return when {
        has("song", "id", "title", "liked") && has("playlist", "id", "name") &&
            has("playlist_song_map", "playlistId", "songId", "position") -> ForeignApp.INNERTUNE
        has("song", "id", "title", "likedAt", "totalPlayTimeMs") && has("playlist", "id", "name") &&
            has("songplaylistmap", "songId", "playlistId", "position") -> ForeignApp.VIMUSIC
        has("songs", "id", "title", "liked_at", "total_playtime") && has("playlists", "id", "name") &&
            has("song_playlist_map", "song_id", "playlist_id", "position") -> ForeignApp.KREATE
        has("song", "videoId", "title", "liked") && has("local_playlist", "id", "title") &&
            has("pair_song_local_playlist", "playlistId", "songId", "position") -> ForeignApp.SIMPMUSIC
        else -> null
    }
}

internal fun SQLiteDatabase.readForeignLibrary(): ForeignLibrary {
    val tables = tableColumns()
    return when (detect(tables) ?: throw UnsupportedBackupException()) {
        ForeignApp.INNERTUNE -> readInnerTune(tables)
        ForeignApp.VIMUSIC -> readViMusic(ViMusicNames.VIMUSIC, tables)
        ForeignApp.KREATE -> readViMusic(ViMusicNames.KREATE, tables)
        ForeignApp.SIMPMUSIC -> readSimpMusic(tables)
    }
}

private fun SQLiteDatabase.readInnerTune(tables: Map<String, Set<String>>): ForeignLibrary {
    val artists = mutableMapOf<String, MutableList<ForeignArtist>>()
    if ("song_artist_map" in tables && "artist" in tables) {
        rows(
            "SELECT m.songId AS songId, a.id AS id, a.name AS name FROM song_artist_map m " +
                "JOIN artist a ON a.id = m.artistId ORDER BY m.songId, m.position"
        ) { row ->
            val name = row.text("name") ?: return@rows
            artists.getOrPut(row.text("songId").orEmpty()) { mutableListOf() } += ForeignArtist(row.text("id")?.channelId(), name)
        }
    }
    val songs = rows("SELECT * FROM song") { row ->
        val id = row.text("id") ?: return@rows null
        ForeignSong(
            id = id,
            title = row.text("title").orEmpty(),
            artists = artists[id].orEmpty(),
            albumName = row.text("albumName"),
            durationSeconds = row.long("duration")?.toInt()?.takeIf { it > 0 },
            thumbnailUrl = row.text("thumbnailUrl"),
            liked = row.long("liked") == 1L,
            likedAt = row.long("likedDate"),
            isLocal = row.long("isLocal") == 1L
        )
    }.filterNotNull()
    val members = mutableMapOf<String, MutableList<String>>()
    rows("SELECT playlistId, songId FROM playlist_song_map ORDER BY playlistId, position, id") { row ->
        members.getOrPut(row.text("playlistId").orEmpty()) { mutableListOf() } += row.text("songId").orEmpty()
    }
    val playlists = rows("SELECT * FROM playlist") { row ->
        ForeignPlaylist(row.text("name").orEmpty(), members[row.text("id")].orEmpty())
    }
    val plays = if ("event" in tables) {
        rows("SELECT songId, timestamp, playTime FROM event ORDER BY timestamp, id") { row ->
            ForeignPlay(row.text("songId").orEmpty(), row.long("timestamp") ?: 0, row.long("playTime") ?: 0)
        }
    } else emptyList()
    return ForeignLibrary(ForeignApp.INNERTUNE, songs, playlists, plays)
}

private enum class ViMusicNames(
    val song: String,
    val artistsText: String,
    val duration: String,
    val thumbnail: String,
    val likedAt: String,
    val songArtistMap: String,
    val artist: String,
    val songAlbumMap: String,
    val album: String,
    val playlist: String,
    val songPlaylistMap: String,
    val songId: String,
    val artistId: String,
    val albumId: String,
    val playlistId: String,
    val event: String,
    val eventTimestamp: String,
    val eventPlayTime: String
) {
    VIMUSIC(
        "Song", "artistsText", "durationText", "thumbnailUrl", "likedAt", "SongArtistMap", "Artist",
        "SongAlbumMap", "Album", "Playlist", "SongPlaylistMap", "songId", "artistId", "albumId",
        "playlistId", "Event", "timestamp", "playTime"
    ),
    KREATE(
        "songs", "artists", "duration", "thumbnail_url", "liked_at", "song_artist_map", "artists",
        "song_album_map", "albums", "playlists", "song_playlist_map", "song_id", "artist_id", "album_id",
        "playlist_id", "playback_history", "created_at", "time_spent"
    )
}

private fun SQLiteDatabase.readViMusic(n: ViMusicNames, tables: Map<String, Set<String>>): ForeignLibrary {
    val app = if (n == ViMusicNames.KREATE) ForeignApp.KREATE else ForeignApp.VIMUSIC
    val artists = mutableMapOf<String, MutableList<ForeignArtist>>()
    if (n.songArtistMap.lowercase() in tables && n.artist.lowercase() in tables) {
        rows(
            "SELECT m.${n.songId} AS songId, a.id AS id, a.name AS name FROM ${n.songArtistMap} m " +
                "JOIN ${n.artist} a ON a.id = m.${n.artistId} ORDER BY m.rowid"
        ) { row ->
            val name = row.text("name")?.takeIf(String::isNotBlank) ?: return@rows
            artists.getOrPut(row.text("songId").orEmpty()) { mutableListOf() } += ForeignArtist(row.text("id")?.channelId(), name)
        }
    }
    val albums = mutableMapOf<String, String?>()
    if (n.songAlbumMap.lowercase() in tables && n.album.lowercase() in tables) {
        rows(
            "SELECT m.${n.songId} AS songId, a.title AS title FROM ${n.songAlbumMap} m " +
                "JOIN ${n.album} a ON a.id = m.${n.albumId}"
        ) { row -> albums[row.text("songId").orEmpty()] = row.text("title") }
    }
    val songs = rows("SELECT * FROM ${n.song}") { row ->
        val id = row.text("id") ?: return@rows null
        // RiMusic and Kreate store -1 as a dislike marker; only positive timestamps are likes.
        val likedAt = row.long(n.likedAt)?.takeIf { it > 0 }
        ForeignSong(
            id = id,
            title = row.text("title").orEmpty(),
            artists = artists[id] ?: row.text(n.artistsText)?.takeIf(String::isNotBlank)
                ?.let { listOf(ForeignArtist(null, it)) }.orEmpty(),
            albumName = albums[id],
            durationSeconds = row.text(n.duration)?.let(::parseDurationText),
            thumbnailUrl = row.text(n.thumbnail),
            liked = likedAt != null,
            likedAt = likedAt,
            isLocal = row.long("is_local") == 1L
        )
    }.filterNotNull()
    val members = mutableMapOf<Long, MutableList<String>>()
    rows("SELECT ${n.playlistId} AS playlistId, ${n.songId} AS songId FROM ${n.songPlaylistMap} ORDER BY ${n.playlistId}, position") { row ->
        members.getOrPut(row.long("playlistId") ?: 0) { mutableListOf() } += row.text("songId").orEmpty()
    }
    val playlists = rows("SELECT * FROM ${n.playlist}") { row ->
        ForeignPlaylist(row.text("name").orEmpty(), members[row.long("id")].orEmpty())
    }
    val plays = if (n.event.lowercase() in tables) {
        rows("SELECT ${n.songId} AS songId, ${n.eventTimestamp} AS ts, ${n.eventPlayTime} AS playTime FROM ${n.event} ORDER BY ts, id") {
            ForeignPlay(it.text("songId").orEmpty(), it.long("ts") ?: 0, it.long("playTime") ?: 0)
        }
    } else emptyList()
    return ForeignLibrary(app, songs, playlists, plays)
}

private fun SQLiteDatabase.readSimpMusic(tables: Map<String, Set<String>>): ForeignLibrary {
    val songs = rows("SELECT * FROM song") { row ->
        val id = row.text("videoId") ?: return@rows null
        val artistIds = jsonStrings(row.text("artistId"))
        val artistNames = jsonStrings(row.text("artistName"))
        val liked = row.long("liked") == 1L
        ForeignSong(
            id = id,
            title = row.text("title").orEmpty(),
            artists = artistNames.mapIndexedNotNull { index, name ->
                name?.takeIf(String::isNotBlank)?.let { ForeignArtist(artistIds.getOrNull(index)?.channelId(), it) }
            },
            albumName = row.text("albumName"),
            durationSeconds = row.long("durationSeconds")?.toInt()?.takeIf { it > 0 },
            thumbnailUrl = row.text("thumbnails"),
            liked = liked,
            likedAt = row.long("favoriteAt").takeIf { liked },
            isLocal = false
        )
    }.filterNotNull()
    val members = mutableMapOf<Long, MutableList<String>>()
    rows("SELECT playlistId, songId FROM pair_song_local_playlist ORDER BY playlistId, position, id") { row ->
        members.getOrPut(row.long("playlistId") ?: 0) { mutableListOf() } += row.text("songId").orEmpty()
    }
    val localPlaylists = rows("SELECT * FROM local_playlist") { row ->
        ForeignPlaylist(row.text("title").orEmpty(), members[row.long("id")].orEmpty())
    }
    val savedPlaylists = if ("playlist" in tables) {
        rows("SELECT id, title, tracks FROM playlist WHERE liked = 1") { row ->
            ForeignPlaylist(row.text("title").orEmpty(), jsonStrings(row.text("tracks")).filterNotNull())
        }
    } else emptyList()
    val plays = if ("playback_event" in tables) {
        rows("SELECT videoId, timestamp, listenedSecond FROM playback_event ORDER BY timestamp, eventId") { row ->
            ForeignPlay(row.text("videoId").orEmpty(), row.long("timestamp") ?: 0, (row.long("listenedSecond") ?: 0) * 1000)
        }
    } else emptyList()
    return ForeignLibrary(ForeignApp.SIMPMUSIC, songs, localPlaylists + savedPlaylists, plays)
}

internal fun parseDurationText(text: String): Int? {
    val parts = text.trim().split(':')
    if (parts.size !in 1..3) return null
    return parts.fold(0) { total, part -> total * 60 + (part.toIntOrNull()?.takeIf { it >= 0 } ?: return null) }
        .takeIf { it > 0 }
}

private fun String.channelId(): String? = takeIf { it.startsWith("UC") }

private fun jsonStrings(text: String?): List<String?> =
    text?.let {
        runCatching {
            val array = JSONArray(it)
            (0 until array.length()).map { i -> if (array.isNull(i)) null else array.optString(i) }
        }.getOrNull()
    }.orEmpty()

// endregion
