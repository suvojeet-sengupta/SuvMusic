package com.suvojeet.suvmusic.recommendation

import android.util.Log
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.data.repository.YouTubeRepository
import com.suvojeet.suvmusic.player.VideoMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Intelligent queue manager that works with [RecommendationEngine] to ensure
 * the playback queue always has great next songs, tightly coupled with
 * YouTube Music's recommendation signals.
 *
 * Features:
 * - Pre-fetches "up next" songs before the queue runs dry
 * - Uses multi-seed recommendations (current song + recent plays + taste profile)
 * - Deduplicates against the current queue
 * - Avoids frequently skipped songs
 * - Adapts to context (radio mode vs. autoplay vs. manual queue)
 */
@Singleton
class SmartQueueManager @Inject constructor(
    private val recommendationEngine: RecommendationEngine,
    private val youTubeRepository: YouTubeRepository
) {
    companion object {
        private const val TAG = "SmartQueueManager"

        /** Minimum songs to keep ahead in the queue */
        const val MIN_LOOKAHEAD = 15

        /** How many songs to fetch per batch */
        const val BATCH_SIZE = 25

        /** Maximum retries for finding new songs */
        private const val MAX_SEED_RETRIES = 3

        /** Dedup window — last N songs served by this manager in the current session. */
        private const val RECENTLY_SERVED_CAPACITY = 80

        /** Early-warning threshold: refill the queue when this many songs or fewer remain. */
        const val EARLY_WARNING_LOOKAHEAD = 8

        /** Songs to have queued after the seed before a fresh radio starts playing on. */
        private const val RADIO_INITIAL_TARGET = 40

        /** Radio pages fetched up front for a single-seed radio. */
        private const val RADIO_INITIAL_MAX_PAGES = 3

        /** Shorter than this is a teaser/short, longer is a jukebox or full-album upload. */
        private const val MIN_RADIO_DURATION_MS = 60_000L
        private const val MAX_RADIO_DURATION_MS = 20 * 60_000L

        private val YT_ID = Regex("^[A-Za-z0-9_-]{11}$")
        private val BRACKETED = Regex("[(\\[{][^)\\]}]*[)\\]}]")
        private val FEATURING = Regex("\\s(feat\\.?|ft\\.?|featuring)\\s.*$", RegexOption.IGNORE_CASE)
        private val NON_WORD = Regex("[^\\p{L}\\p{M}\\p{N}]")

        /**
         * Song-name part of a title, normalized so the same track under different uploads
         * collapses: "(From \"Movie\")", "[Official Video]", "- Remastered", "| Movie | Cast"
         * and "feat. X" are dropped.
         */
        internal fun titleKey(title: String): String {
            val lower = title.lowercase()
            val core = lower.replace(BRACKETED, " ")
                .split(" | ", " - ", " · ", " – ", " — ", " • ")
                .first()
                .replace(FEATURING, "")
                .replace(NON_WORD, "")
            return core.ifEmpty { lower.replace(NON_WORD, "") }
        }

        /** First credited artist, normalized ("Arijit Singh, Shreya Ghoshal" → "arijitsingh"). */
        internal fun artistKey(artist: String): String =
            artist.lowercase()
                .replace(" - topic", "")
                .split(",", "&", " x ", " and ", " feat", " ft.", " • ", " with ")
                .first()
                .replace(NON_WORD, "")

        internal fun songKey(song: Song): String = "${titleKey(song.title)}|${artistKey(song.artist)}"

        /**
         * YouTube station to use for a playlist / artist radio: radio and mix ids (`RD…`)
         * as they are, a YouTube playlist (`PL…`, `VLPL…`, album `OLAK5uy_…`) as its
         * `RDAMPL…` playlist radio, and null for anything else (local playlists, Liked
         * Music, HQ Audio ids) so the radio is seeded from the songs instead.
         */
        fun stationIdFor(playlistOrStationId: String?): String? {
            val id = playlistOrStationId?.trim()?.removePrefix("VL") ?: return null
            return when {
                id.startsWith("RD") && id.length > 4 -> id
                id.startsWith("PL") || id.startsWith("OLAK5uy_") -> "RDAMPL$id"
                else -> null
            }
        }

        /** True when [song]'s id is a YouTube video id that the `next` endpoint understands. */
        internal fun hasYouTubeId(song: Song): Boolean {
            val ytOrigin = song.originalSource == null ||
                song.originalSource == SongSource.YOUTUBE ||
                song.originalSource == SongSource.YOUTUBE_MUSIC
            return when (song.source) {
                SongSource.YOUTUBE, SongSource.YOUTUBE_MUSIC -> true
                SongSource.DOWNLOADED -> ytOrigin && YT_ID.matches(song.id) && !song.id.all { it.isDigit() }
                else -> false
            }
        }
    }

    /** Outcome of [startRadio]. */
    data class RadioStart(
        /** Songs to queue after the seed, in radio order. */
        val songs: List<Song>,
        /** True when a YouTube request failed and nothing else could fill in. */
        val networkError: Boolean
    )

    // ── Radio session state ──────────────────────────────────────────────────────────
    // Bumped on every new radio / reset so a slow page from an old session can't
    // overwrite the new session's continuation.
    @Volatile private var radioGeneration = 0
    @Volatile private var radioContinuation: String? = null
    @Volatile private var radioVideoId: String? = null
    @Volatile private var radioPlaylistId: String? = null
    @Volatile private var seedTitleKey: String? = null
    /** Normalized title|artist keys already queued this session — catches re-uploads. */
    private val radioKeys: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Last seed used for radio/autoplay fetching */
    @Volatile
    var lastSeedId: String? = null
        private set

    /**
     * Ring buffer of recently-served song IDs (both appended to queue and played-from-queue).
     * Used to prevent the radio/autoplay loop from pushing the same songs back within a session.
     */
    private val recentlyServed = java.util.ArrayDeque<String>(RECENTLY_SERVED_CAPACITY)
    private val recentlyServedLock = Any()

    private fun markServed(ids: Collection<String>) {
        if (ids.isEmpty()) return
        synchronized(recentlyServedLock) {
            for (id in ids) {
                if (recentlyServed.size >= RECENTLY_SERVED_CAPACITY) recentlyServed.pollFirst()
                recentlyServed.addLast(id)
            }
        }
    }

    private fun recentlyServedSnapshot(): Set<String> {
        synchronized(recentlyServedLock) { return recentlyServed.toSet() }
    }

    /**
     * Check if the queue needs more songs and fetch them if so.
     *
     * @param currentSong Currently playing song
     * @param currentIndex Current position in queue
     * @param queue The full current queue
     * @param isRadioMode Whether radio mode is active
     * @param isAutoplayEnabled Whether autoplay is enabled
     * @return List of new songs to append to the queue, or empty if queue is sufficient
     */
    suspend fun ensureQueueHealth(
        currentSong: Song,
        currentIndex: Int,
        queue: List<Song>,
        isRadioMode: Boolean,
        isAutoplayEnabled: Boolean
    ): List<Song> = withContext(Dispatchers.IO) {
        if (!isRadioMode && !isAutoplayEnabled) return@withContext emptyList()
        
        val remainingSongs = queue.size - currentIndex - 1
        // Early-warning trigger — refill well before the queue drains.
        if (remainingSongs > EARLY_WARNING_LOOKAHEAD && remainingSongs >= MIN_LOOKAHEAD) {
            return@withContext emptyList()
        }

        Log.d(TAG, "Queue health check: $remainingSongs songs remaining, fetching more...")

        val existingIds = queue.map { it.id }.toSet()
        val recentlyServedIds = recentlyServedSnapshot()
        // Any song we've served this session OR that's already in the queue is blocked.
        val blockedIds = existingIds + recentlyServedIds

        var seedId = lastSeedId ?: currentSong.id
        var attempt = 0
        val allNewSongs = mutableListOf<Song>()
        val queueKeys = queue.mapTo(HashSet()) { songKey(it) }
        var radioFilled = false

        // A YouTube radio keeps going through its continuation pages — the same songs the
        // YT Music app would play next. Only when it runs out (or fails) do we fall back
        // to our own recommendations below.
        if (isRadioMode) {
            val token = radioContinuation
            val generation = radioGeneration
            if (token != null) {
                val page = youTubeRepository.getRadioPage(radioVideoId, radioPlaylistId, token)
                if (page != null && generation == radioGeneration) {
                    radioContinuation = page.continuation?.takeIf { it != token }
                }
                val fromRadio = recommendationEngine.filterDisliked(
                    acceptRadioSongs(page?.songs.orEmpty(), blockedIds.toMutableSet(), queueKeys)
                )
                allNewSongs.addAll(fromRadio)
                fromRadio.lastOrNull()?.let { seedId = it.id }
                // A real page keeps the radio pure; only pad it with our own picks when thin.
                radioFilled = fromRadio.size >= 10
                Log.d(TAG, "Radio continuation: ${fromRadio.size} songs (more=${radioContinuation != null})")
            }
        }

        while (!radioFilled && allNewSongs.size < BATCH_SIZE && attempt < MAX_SEED_RETRIES) {
            attempt++

            val candidates = if (isRadioMode) {
                recommendationEngine.getMoreForRadio(seedId, blockedIds, BATCH_SIZE)
            } else {
                // Autoplay follows the tail of the queue the way YouTube Music does, and
                // each retry needs a different seed — re-asking with the same song only
                // returned the same, already-queued results.
                val seedSong = when (attempt) {
                    1 -> queue.lastOrNull() ?: currentSong
                    2 -> currentSong
                    else -> queue.getOrNull((queue.size / 2).coerceAtLeast(0)) ?: currentSong
                }
                recommendationEngine.getUpNext(seedSong, queue, BATCH_SIZE)
            }

            val addedIds = allNewSongs.map { it.id }.toSet()
            val filtered = candidates.filter {
                it.id !in blockedIds && it.id !in addedIds && isPlayableForRadio(it) && claimKey(it, queueKeys)
            }
            allNewSongs.addAll(filtered)

            if (filtered.isEmpty()) {
                val midIndex = (queue.size / 2).coerceIn(0, queue.size - 1)
                seedId = queue.getOrNull(midIndex)?.id ?: currentSong.id
                Log.d(TAG, "No new songs from seed, trying alternative seed (attempt $attempt)")
            } else {
                seedId = filtered.last().id
            }
        }

        if (allNewSongs.isNotEmpty()) {
            lastSeedId = allNewSongs.last().id
            markServed(allNewSongs.map { it.id })
            Log.d(TAG, "Fetched ${allNewSongs.size} new songs for queue")
        } else {
            Log.w(TAG, "Could not find new songs after $MAX_SEED_RETRIES attempts")
        }

        allNewSongs
    }

    /**
     * Build the initial radio queue for a seed song.
     * Fetches a mix of related songs and personalized recommendations.
     *
     * @param seedSong The song to start radio from
     * @param initialQueue Optional songs already in the queue (e.g., from search results)
     * @return Songs to add to the queue after the seed
     */
    suspend fun buildRadioQueue(
        seedSong: Song,
        initialQueue: List<Song> = emptyList()
    ): List<Song> = withContext(Dispatchers.IO) {
        // HQ / device songs have no YouTube id, so YouTube's related songs need a match first.
        val ytSeed = resolveYouTubeSeed(seedSong) ?: seedSong
        lastSeedId = ytSeed.id
        val existingIds = mutableSetOf(seedSong.id, ytSeed.id)
        initialQueue.forEach { existingIds.add(it.id) }

        // Fetch up to 50 songs for initial queue
        val songs = recommendationEngine.getUpNext(ytSeed, initialQueue, 50)
        val filtered = songs.filter { it.id !in existingIds }

        if (filtered.isNotEmpty()) {
            lastSeedId = filtered.last().id
        }

        Log.d(TAG, "Built radio queue: ${filtered.size} songs for seed '${seedSong.title}'")
        filtered
    }

    /**
     * Reset the queue manager state (e.g., when radio is stopped).
     */
    fun reset() {
        radioGeneration++
        radioContinuation = null
        radioVideoId = null
        radioPlaylistId = null
        seedTitleKey = null
        radioKeys.clear()
        lastSeedId = null
        synchronized(recentlyServedLock) { recentlyServed.clear() }
    }

    // ============================================================================================
    // Radio — YouTube Music style "Start radio"
    // ============================================================================================

    /**
     * Starts a new radio session and returns the songs to queue after [seed].
     *
     * Order of sources, like YouTube Music:
     * 1. [stationPlaylistId] — an artist / playlist station (`RDEM…`, `RDAMPL…`) when known.
     * 2. The seed's own radio (`RDAMVM<videoId>`), paged until there's a healthy queue. HQ
     *    and device songs are first matched to their YouTube track. With [extraSeeds]
     *    (playlist / album radio) the first page of each extra seed's radio is interleaved
     *    so the station reflects the whole collection, not one song.
     * 3. The app's own recommendations when YouTube gave nothing (logged out, offline,
     *    unmatched song).
     *
     * The continuation of the main radio is kept so [ensureQueueHealth] keeps extending it.
     *
     * @param alreadyQueued songs already in the queue that must not be repeated.
     */
    suspend fun startRadio(
        seed: Song,
        alreadyQueued: List<Song> = emptyList(),
        extraSeeds: List<Song> = emptyList(),
        stationPlaylistId: String? = null
    ): RadioStart = withContext(Dispatchers.IO) {
        reset()
        val generation = radioGeneration
        seedTitleKey = titleKey(seed.title)
        val blockedIds = HashSet<String>().apply {
            add(seed.id)
            alreadyQueued.forEach { add(it.id) }
        }
        val baseKeys = HashSet<String>().apply {
            add(songKey(seed))
            alreadyQueued.forEach { add(songKey(it)) }
        }
        radioKeys.addAll(baseKeys)

        var requestFailed = false
        val collected = mutableListOf<Song>()

        // 1. Artist / playlist station.
        if (!stationPlaylistId.isNullOrBlank()) {
            val station = fetchRadio(null, stationPlaylistId, RADIO_INITIAL_MAX_PAGES, RADIO_INITIAL_TARGET, blockedIds, baseKeys)
            if (station == null) {
                requestFailed = true
            } else {
                collected.addAll(station.first)
                if (generation == radioGeneration) {
                    radioVideoId = null
                    radioPlaylistId = stationPlaylistId
                    radioContinuation = station.second
                }
            }
        }

        // 2. Song radio from the seed (+ interleaved collection seeds).
        val ytSeed = if (collected.size < RADIO_INITIAL_TARGET) resolveYouTubeSeed(seed) else null
        if (ytSeed != null) {
            blockedIds.add(ytSeed.id)
            val playlistId = "RDAMVM${ytSeed.id}"
            val pages = if (extraSeeds.isEmpty()) RADIO_INITIAL_MAX_PAGES else 1
            val main = fetchRadio(ytSeed.id, playlistId, pages, RADIO_INITIAL_TARGET - collected.size, blockedIds, baseKeys)
            if (main == null) {
                requestFailed = true
            } else {
                val lanes = mutableListOf(main.first)
                for (extra in extraSeeds.filter { it.id != seed.id }.distinctBy { it.id }.take(2)) {
                    val extraYt = resolveYouTubeSeed(extra) ?: continue
                    fetchRadio(extraYt.id, "RDAMVM${extraYt.id}", 1, RADIO_INITIAL_TARGET, blockedIds, baseKeys)
                        ?.let { lanes.add(it.first) }
                }
                collected.addAll(interleave(lanes))
                if (generation == radioGeneration && radioContinuation == null) {
                    radioVideoId = ytSeed.id
                    radioPlaylistId = playlistId
                    radioContinuation = main.second
                }
            }
        }

        var songs = recommendationEngine.filterDisliked(collected)

        // 3. Our own recommendations.
        if (songs.isEmpty()) {
            val fallbackSeed = ytSeed ?: seed
            val fallback = try {
                recommendationEngine.getUpNext(fallbackSeed, alreadyQueued + seed, RADIO_INITIAL_TARGET)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Radio fallback failed", e)
                emptyList()
            }
            songs = acceptRadioSongs(fallback, blockedIds, baseKeys)
        }

        if (generation == radioGeneration) {
            lastSeedId = songs.lastOrNull()?.id ?: ytSeed?.id ?: seed.id
            markServed(songs.map { it.id })
        }
        Log.d(TAG, "Radio for '${seed.title}': ${songs.size} songs (yt seed=${ytSeed?.id}, station=$stationPlaylistId, more=${radioContinuation != null})")
        RadioStart(songs, networkError = songs.isEmpty() && requestFailed)
    }

    /**
     * Fetches up to [maxPages] pages of a radio. Returns accepted songs plus the next
     * continuation, or null when the very first request failed.
     */
    private suspend fun fetchRadio(
        videoId: String?,
        playlistId: String?,
        maxPages: Int,
        target: Int,
        blockedIds: MutableSet<String>,
        baseKeys: Set<String>
    ): Pair<List<Song>, String?>? {
        val songs = mutableListOf<Song>()
        var token: String? = null
        var page = 0
        while (page < maxPages && songs.size < target) {
            val result = youTubeRepository.getRadioPage(videoId, playlistId, token)
            if (result == null) {
                if (page == 0) return null
                break
            }
            page++
            songs.addAll(acceptRadioSongs(result.songs, blockedIds, baseKeys))
            val next = result.continuation
            if (next == null || next == token) { token = null; break }
            token = next
        }
        return songs to token
    }

    /** Filters unplayable items and duplicates (by id and by normalized title|artist). */
    private fun acceptRadioSongs(
        songs: List<Song>,
        blockedIds: MutableSet<String>,
        baseKeys: Set<String>
    ): List<Song> = songs.filter { song ->
        isPlayableForRadio(song) && song.id !in blockedIds && claimKey(song, baseKeys) && blockedIds.add(song.id)
    }

    private fun isPlayableForRadio(song: Song): Boolean {
        if (song.isMembersOnly) return false
        val d = song.duration
        return d <= 0L || d in MIN_RADIO_DURATION_MS..MAX_RADIO_DURATION_MS
    }

    /**
     * Claims [song]'s normalized key for this session; false if it's a duplicate of a song
     * already queued (or the seed itself under another upload).
     */
    private fun claimKey(song: Song, extraKeys: Set<String>): Boolean {
        val tKey = titleKey(song.title)
        if (tKey.isNotEmpty() && tKey == seedTitleKey) return false
        val key = "$tKey|${artistKey(song.artist)}"
        if (key in extraKeys) return false
        return radioKeys.add(key)
    }

    private fun interleave(lanes: List<List<Song>>): List<Song> {
        if (lanes.size <= 1) return lanes.firstOrNull().orEmpty()
        val longest = lanes.maxOf { it.size }
        return (0 until longest).flatMap { i -> lanes.mapNotNull { it.getOrNull(i) } }
    }

    /**
     * The YouTube track for [song]: itself when it already has a YouTube id, otherwise the
     * best YouTube Music match for its title and artist (HQ Audio and device songs). Null
     * when nothing convincing is found or the search fails.
     */
    suspend fun resolveYouTubeSeed(song: Song): Song? {
        if (hasYouTubeId(song)) return song
        val title = song.title.trim()
        if (title.isBlank()) return null
        val artist = song.artist.trim().takeUnless {
            it.isBlank() || it.equals("<unknown>", ignoreCase = true) || it.equals("Unknown Artist", ignoreCase = true)
        }
        val query = listOfNotNull(title, artist).joinToString(" ")
        return try {
            val results = youTubeRepository.search(query, YouTubeRepository.FILTER_SONGS)
            VideoMatcher.rank(song, results).firstOrNull()?.song
                ?: results.firstOrNull { titleKey(it.title) == titleKey(title) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't match '${song.title}' to YouTube for radio", e)
            null
        }
    }
}
