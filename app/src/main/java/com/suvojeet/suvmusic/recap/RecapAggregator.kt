package com.suvojeet.suvmusic.recap

import java.util.Calendar
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class RecapPlay(
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val thumbnailUrl: String?,
    val playedAt: Long,
    val listenedMs: Long,
    val skipped: Boolean,
    val source: String
)

class RecapHistoryRow(
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val thumbnailUrl: String?,
    val playCount: Int,
    val totalDurationMs: Long,
    val firstPlayed: Long,
    val lastPlayed: Long,
    val skipCount: Int,
    val isLiked: Boolean,
    val source: String,
    val localUri: String?
)

class RecapInputs(
    val year: Int,
    /** Window to summarise; defaults to the calendar [year]. */
    val start: Long = RecapSchedule.yearStart(year),
    val end: Long = RecapSchedule.yearEnd(year),
    /** Play events whose timestamps fall inside [year]. */
    val plays: List<RecapPlay>,
    /** Earliest play event ever recorded; earlier listening only exists as lifetime totals. */
    val firstEventTime: Long?,
    val history: List<RecapHistoryRow>,
    /** Listening milliseconds keyed by yyyyMMdd. */
    val msByDay: Map<Int, Long>,
    val lifetimeMsByHour: List<Long>,
    val playlistsAdded: Int,
    val genreNames: List<String>,
    val genreVector: (songId: String, title: String, artist: String) -> FloatArray
)

/**
 * Builds a [RecapReport] from every local signal SuvMusic keeps.
 *
 * Play events give exact per-year counts. For the part of the year before events were
 * recorded, lifetime totals in listening history are pro-rated by how much of each song's
 * first-to-last-played span falls inside the year, and the larger of the two counts wins.
 */
object RecapAggregator {

    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun build(input: RecapInputs, now: Long = System.currentTimeMillis()): RecapReport {
        val year = input.year
        val start = input.start
        val end = input.end
        val hasGap = min(input.firstEventTime ?: end, end) > start

        val yearPlays = input.plays.filter { it.playedAt in start until end }.sortedBy { it.playedAt }
        val accs = LinkedHashMap<String, SongAcc>()

        for (p in yearPlays) {
            val a = accs.getOrPut(p.songId) { SongAcc(p.songId) }
            a.fill(p.title, p.artist, p.album, p.thumbnailUrl)
            a.source = p.source
            a.eventPlays++
            a.eventMs += p.listenedMs
            if (p.skipped) a.eventSkips++
        }

        var usedEstimate = false
        var likedSongs = 0
        for (h in input.history) {
            val fraction = yearFraction(h.firstPlayed, h.lastPlayed, start, end)
            if (h.isLiked && (fraction > 0.0 || h.firstPlayed in start until end)) likedSongs++
            if (h.playCount <= 0) continue
            if (fraction <= 0.0) {
                accs[h.songId]?.let { it.fill(h.title, h.artist, h.album, h.thumbnailUrl); it.fillHistory(h) }
                continue
            }
            val a = accs.getOrPut(h.songId) { SongAcc(h.songId) }
            a.fill(h.title, h.artist, h.album, h.thumbnailUrl)
            a.fillHistory(h)
            if (hasGap) {
                a.estPlays = max(1, (h.playCount * fraction).roundToInt())
                a.estMs = (h.totalDurationMs * fraction).toLong()
                a.estSkips = (h.skipCount * fraction).roundToInt()
                if (a.estPlays > a.eventPlays) usedEstimate = true
            }
        }

        val songs = mergeDuplicates(accs.values.filter { it.plays > 0 && it.title.isNotBlank() })
        val totalPlays = songs.sumOf { it.plays }
        if (totalPlays == 0) return RecapReport.empty(year)

        val idToSong = HashMap<String, MergedSong>()
        songs.forEach { s -> s.ids.forEach { idToSong[it] = s } }

        val sortedSongs = songs.sortedWith(compareByDescending<MergedSong> { it.plays }.thenByDescending { it.ms })

        // Artists
        val artistFirstHeard = HashMap<String, Long>()
        input.history.filter { it.playCount > 0 && it.firstPlayed > 0 }.forEach { h ->
            val key = primaryArtist(h.artist).lowercase()
            artistFirstHeard[key] = min(artistFirstHeard[key] ?: Long.MAX_VALUE, h.firstPlayed)
        }
        val artistGroups = sortedSongs
            .filter { it.artist.isNotBlank() && !it.artist.equals("Unknown Artist", ignoreCase = true) }
            .groupBy { primaryArtist(it.artist).lowercase() }
        val artists = artistGroups.map { (_, list) ->
            val top = list.maxBy { it.plays }
            RecapArtist(
                name = list.groupingBy { primaryArtist(it.artist) }.eachCount().maxBy { it.value }.key,
                plays = list.sumOf { it.plays },
                minutes = list.sumOf { it.ms } / 60_000L,
                imageUrl = list.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                topSongTitle = top.title
            )
        }.sortedByDescending { it.plays }
        val newArtists = artistGroups.keys.count { key -> (artistFirstHeard[key] ?: start) >= start }

        // Discovery
        val newSongs = songs.count { (it.firstPlayed ?: start) >= start }
        val discoveryShare = newSongs.toFloat() / songs.size
        // When SuvMusic itself was first used this year, every song looks "new":
        // that says nothing about the listener, so the discovery story is left out.
        val historyStart = input.history.mapNotNull { h -> h.firstPlayed.takeIf { it > 0 } }.minOrNull()
        val discoveryMeaningful = historyStart != null && historyStart < start

        // Days and months
        val perDay = HashMap<Int, Long>()
        val firstDayKey = dayKey(max(start, 0L))
        val lastDayKey = dayKey(end - 1)
        input.msByDay.forEach { (key, ms) -> if (key in firstDayKey..lastDayKey && ms > 0) perDay[key] = ms }
        val eventDays = HashMap<Int, Long>()
        yearPlays.forEach { p -> eventDays[dayKey(p.playedAt)] = (eventDays[dayKey(p.playedAt)] ?: 0L) + p.listenedMs }
        eventDays.forEach { (key, ms) -> perDay[key] = max(perDay[key] ?: 0L, ms) }

        val activityStart = listOfNotNull(
            yearPlays.firstOrNull()?.playedAt,
            songs.mapNotNull { it.firstPlayed }.minOrNull()?.let { max(it, start) }
        ).minOrNull() ?: start
        val coverageStart = perDay.keys.minOrNull()?.let { dayKeyToMillis(it) }
        val dayDataComplete = coverageStart != null && coverageStart <= activityStart + 7 * DAY_MS

        val daysListened: Int?
        val longestStreak: Int?
        val biggestDay: RecapDay?
        val monthly: List<Long>?
        if (dayDataComplete) {
            daysListened = perDay.size
            longestStreak = longestStreak(perDay.keys)
            biggestDay = perDay.maxByOrNull { it.value }?.let { (key, ms) ->
                RecapDay(month = (key / 100) % 100 - 1, day = key % 100, minutes = ms / 60_000L)
            }
            val months = LongArray(12)
            perDay.forEach { (key, ms) -> months[((key / 100) % 100 - 1).coerceIn(0, 11)] += ms }
            monthly = months.map { it / 60_000L }
        } else {
            daysListened = null
            longestStreak = null
            biggestDay = null
            monthly = null
        }

        val songMs = songs.sumOf { it.ms }
        val totalMinutes = max(songMs, if (dayDataComplete) perDay.values.sum() else 0L) / 60_000L

        // Time of day
        val hours = DoubleArray(24)
        if (yearPlays.size >= 30) {
            yearPlays.forEach { p -> hours[hourOf(p.playedAt)] += max(p.listenedMs, 1L).toDouble() }
        } else {
            input.lifetimeMsByHour.forEachIndexed { h, ms -> if (h < 24) hours[h] += ms.toDouble() }
        }
        val hourSum = hours.sum()
        val hourlyShare = hours.map { if (hourSum > 0) (it / hourSum).toFloat() else 0f }
        val peakHour = if (hourSum > 0) hours.indices.maxBy { hours[it] } else null

        // Genres
        val tally = DoubleArray(input.genreNames.size)
        songs.forEach { s ->
            val v = input.genreVector(s.ids.first(), s.title, s.artist)
            for (k in v.indices) if (k < tally.size) tally[k] += v[k].toDouble() * s.plays
        }
        val tallySum = tally.sum()
        val topGenres = if (tallySum <= 0.0) emptyList() else tally.indices
            .filter { tally[it] > 0 }
            .sortedByDescending { tally[it] }
            .take(3)
            .map { RecapGenre(input.genreNames[it], (tally[it] / tallySum).toFloat()) }
            .filter { it.share >= 0.02f }

        // Album
        val topAlbum = songs
            .filter { it.album.isNotBlank() && !it.album.equals(it.title, ignoreCase = true) }
            .groupBy { "${it.album.trim().lowercase()}|${primaryArtist(it.artist).lowercase()}" }
            .filter { (_, list) -> list.size >= 2 }
            .map { (_, list) ->
                RecapAlbum(
                    title = list.first().album.trim(),
                    artist = primaryArtist(list.first().artist),
                    plays = list.sumOf { it.plays },
                    thumbnailUrl = list.maxBy { it.plays }.thumbnailUrl
                )
            }
            .filter { it.plays >= 3 }
            .maxByOrNull { it.plays }

        val topSongs = sortedSongs.take(10).map { it.toRecap() }

        val firstSong: RecapSong?
        val firstIsDiscovery: Boolean
        if (!hasGap && yearPlays.isNotEmpty()) {
            firstSong = idToSong[yearPlays.first().songId]?.toRecap()
            firstIsDiscovery = false
        } else {
            firstSong = songs.filter { (it.firstPlayed ?: 0L) >= start }.minByOrNull { it.firstPlayed!! }?.toRecap()
            firstIsDiscovery = true
        }

        val oldFavourite = sortedSongs
            .filter { (it.firstPlayed ?: start) < start && it.plays >= 3 }
            .firstOrNull { it.ids.first() != topSongs.firstOrNull()?.id }
            ?.toRecap()

        val topIds = topSongs.take(5).map { it.id }.toSet()
        val mostSkipped = songs
            .filter { it.skips >= 3 && it.ids.first() !in topIds && it.skips * 2 >= it.plays }
            .maxByOrNull { it.skips }
            ?.toRecap()

        val topArtistShare = artists.firstOrNull()?.let { it.plays.toFloat() / totalPlays } ?: 0f
        val uniqueSongs = songs.size

        val personality = when {
            artists.isNotEmpty() && topArtistShare >= 0.25f -> RecapPersonality.DEVOTEE
            discoveryMeaningful && uniqueSongs >= 30 && discoveryShare >= 0.6f -> RecapPersonality.EXPLORER
            totalPlays.toFloat() / uniqueSongs >= 5f -> RecapPersonality.REPLAYER
            peakHour != null && (peakHour >= 22 || peakHour <= 3) -> RecapPersonality.NIGHT_OWL
            peakHour != null && peakHour in 5..8 -> RecapPersonality.EARLY_RISER
            topGenres.size >= 3 && topGenres[0].share < 0.3f -> RecapPersonality.GENRE_HOPPER
            else -> RecapPersonality.CURATOR
        }

        return RecapReport(
            year = year,
            generatedAt = now,
            totalMinutes = totalMinutes,
            totalPlays = totalPlays,
            uniqueSongs = uniqueSongs,
            uniqueArtists = artists.size,
            daysListened = daysListened,
            longestStreak = longestStreak,
            biggestDay = biggestDay,
            monthlyMinutes = monthly,
            peakHour = peakHour,
            hourlyShare = hourlyShare,
            topSongs = topSongs,
            topArtists = artists.take(5),
            topAlbum = topAlbum,
            topGenres = topGenres,
            newSongs = if (discoveryMeaningful) newSongs else 0,
            newArtists = if (discoveryMeaningful) newArtists else 0,
            discoveryShare = discoveryShare,
            firstSong = firstSong,
            firstSongIsDiscovery = firstIsDiscovery,
            oldFavourite = oldFavourite,
            mostSkipped = mostSkipped,
            likedSongs = likedSongs,
            playlistsAdded = input.playlistsAdded,
            topArtistShare = topArtistShare,
            personality = personality,
            isEstimated = usedEstimate,
            skipRate = songs.sumOf { it.skips }.toFloat() / totalPlays
        )
    }

    /** Share of a song's first-to-last-played span that falls inside [start, end). */
    internal fun yearFraction(firstPlayed: Long, lastPlayed: Long, start: Long, end: Long): Double {
        if (lastPlayed < start || firstPlayed >= end || lastPlayed <= 0L) return 0.0
        val span = lastPlayed - firstPlayed
        if (span <= 0L) return 1.0
        val overlap = min(lastPlayed, end) - max(firstPlayed, start)
        val ratio = overlap.toDouble() / span
        return if (lastPlayed < end) ratio.coerceIn(1e-9, 1.0) else ratio.coerceIn(0.0, 1.0)
    }

    internal fun longestStreak(dayKeys: Collection<Int>): Int {
        val days = dayKeys.map { dayKeyToMillis(it) / DAY_MS }.distinct().sorted()
        var best = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (d in days) {
            run = if (d == prev + 1) run + 1 else 1
            best = max(best, run)
            prev = d
        }
        return best
    }

    private fun dayKey(ms: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    /** Noon of the day, so a DST shift never moves it across midnight. */
    private fun dayKeyToMillis(key: Int): Long = Calendar.getInstance().apply {
        clear()
        set(key / 10000, (key / 100) % 100 - 1, key % 100, 12, 0, 0)
    }.timeInMillis

    private fun hourOf(ms: Long): Int =
        Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.HOUR_OF_DAY)

    private fun yearOf(ms: Long): Int =
        Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.YEAR)

    private val artistSeparators = Regex("\\s*(,|\\bfeat\\.?|\\bft\\.|\\s•\\s)\\s*", RegexOption.IGNORE_CASE)

    /** YouTube search rows store "Song • Artist • Album"; the leading type word is not an artist. */
    private val typePrefix = Regex("^(song|video|single|ep|album|episode)\\s*•\\s*", RegexOption.IGNORE_CASE)

    internal fun primaryArtist(artist: String): String {
        val clean = artist.trim().replace(typePrefix, "")
        return clean.split(artistSeparators).firstOrNull { it.isNotBlank() }?.trim() ?: clean
    }

    private fun mergeDuplicates(list: List<SongAcc>): List<MergedSong> =
        list.groupBy { "${it.title.trim().lowercase()}|${primaryArtist(it.artist).lowercase()}" }
            .map { (_, dupes) ->
                val best = dupes.maxBy { it.plays }
                MergedSong(
                    ids = listOf(best.id) + dupes.map { it.id }.filter { it != best.id },
                    title = best.title,
                    artist = best.artist,
                    album = dupes.firstOrNull { it.album.isNotBlank() }?.album.orEmpty(),
                    thumbnailUrl = best.thumb?.takeIf { it.isNotBlank() }
                        ?: dupes.firstOrNull { !it.thumb.isNullOrBlank() }?.thumb,
                    plays = dupes.sumOf { it.plays },
                    ms = dupes.sumOf { it.ms },
                    skips = dupes.sumOf { it.skips },
                    firstPlayed = dupes.mapNotNull { it.firstPlayed }.minOrNull(),
                    source = best.source,
                    localUri = best.localUri ?: dupes.firstNotNullOfOrNull { it.localUri }
                )
            }

    private fun MergedSong.toRecap() = RecapSong(
        id = ids.first(),
        title = title,
        artist = artist,
        thumbnailUrl = thumbnailUrl,
        plays = plays,
        minutes = ms / 60_000L,
        skips = skips,
        firstHeardYear = firstPlayed?.takeIf { it > 0 }?.let { yearOf(it) },
        source = source,
        localUri = localUri
    )

    private class SongAcc(val id: String) {
        var title = ""
        var artist = ""
        var album = ""
        var thumb: String? = null
        var eventPlays = 0
        var eventMs = 0L
        var eventSkips = 0
        var estPlays = 0
        var estMs = 0L
        var estSkips = 0
        var firstPlayed: Long? = null
        var source = "YOUTUBE"
        var localUri: String? = null

        val plays get() = max(eventPlays, estPlays)
        val ms get() = max(eventMs, estMs)
        val skips get() = max(eventSkips, estSkips)

        fun fill(title: String, artist: String, album: String, thumb: String?) {
            if (title.isNotBlank()) this.title = title
            if (artist.isNotBlank()) this.artist = artist
            if (album.isNotBlank() && this.album.isBlank()) this.album = album
            if (this.thumb.isNullOrBlank() && !thumb.isNullOrBlank()) this.thumb = thumb
        }

        fun fillHistory(h: RecapHistoryRow) {
            firstPlayed = h.firstPlayed
            source = h.source
            if (!h.localUri.isNullOrBlank()) localUri = h.localUri
        }
    }

    private class MergedSong(
        val ids: List<String>,
        val title: String,
        val artist: String,
        val album: String,
        val thumbnailUrl: String?,
        val plays: Int,
        val ms: Long,
        val skips: Int,
        val firstPlayed: Long?,
        val source: String,
        val localUri: String?
    )
}
