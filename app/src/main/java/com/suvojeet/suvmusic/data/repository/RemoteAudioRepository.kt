package com.suvojeet.suvmusic.data.repository

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.suvojeet.suvmusic.core.model.Playlist
import com.suvojeet.suvmusic.core.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.DESKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import android.util.Base64
import com.suvojeet.suvmusic.util.encodeUrl
import com.suvojeet.suvmusic.util.decodeHtml
import com.suvojeet.suvmusic.util.toHighResImage
import com.suvojeet.suvmusic.data.repository.remote.RemoteConstants
import com.suvojeet.suvmusic.core.model.AppResult
import com.suvojeet.suvmusic.core.model.getOrDefault
import com.suvojeet.suvmusic.data.error.toAppError
import com.suvojeet.suvmusic.telemetry.Telemetry
import com.suvojeet.suvmusic.cache.OfflineCache
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.core.model.AudioQuality
import kotlinx.coroutines.runBlocking

/** Repository for fetching tracks from the remote HQ audio backend. */
@Singleton
class RemoteAudioRepository @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson,
    private val apiService: com.suvojeet.suvmusic.data.repository.remote.RemoteAudioApiService,
    private val playlistApiService: com.suvojeet.suvmusic.data.repository.remote.HqAudioPlaylistApiService,
    private val sessionManager: com.suvojeet.suvmusic.data.SessionManager
) {
    // In-memory caches to reduce server load and improve performance.
    // Bounded (LRU) so a long session can't leak memory by growing forever; the
    // least-recently-used entry is evicted past the cap. Thread-safe because these
    // are touched from multiple Dispatchers.IO coroutines concurrently.
    private fun <V> boundedCache(maxSize: Int): MutableMap<String, V> =
        java.util.Collections.synchronizedMap(
            object : LinkedHashMap<String, V>(16, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>): Boolean = size > maxSize
            }
        )

    private val searchCache = boundedCache<List<Song>>(80)
    private val songDetailsCache = boundedCache<Song>(300)
    private val streamUrlCache = boundedCache<String>(300)
    private val playlistCache = boundedCache<Playlist>(60)

    // Per-call timeout for raw HTTP requests. Shares the connection pool/dispatcher
    // with the injected client (newBuilder is cheap) but caps total call time so a
    // stalled legacy endpoint can't hang a resolve/prefetch indefinitely.
    private val boundedHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .callTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    /**
     * Drop any cached stream URL / song details for [songId] so the next resolve
     * re-fetches from the backend. Called by the player when a stream URL dies
     * (HTTP 403/410) mid-playback — without this the cache would keep handing back
     * the same dead URL and playback could never recover.
     */
    fun invalidate(songId: String) {
        // Both caches dropped under the same lock so a concurrent reader can't
        // observe a half-invalidated state (stream URL gone but stale details, or
        // vice versa).
        synchronized(streamUrlCache) {
            streamUrlCache.keys
                .filter { it == songId || it.startsWith("${songId}_") }
                .toList()
                .forEach { streamUrlCache.remove(it) }
            songDetailsCache.remove(songId)
        }
    }

    // --- 429 rate-limit backoff (shared across ALL RemoteAudio network calls) ---
    // The backend rate-limits aggressively, and the app used to fire many calls at once
    // (and retry failed ones every few seconds), which only deepened the throttle. When
    // we see a 429 we pause every RemoteAudio *network* call for a growing cooldown;
    // reads still hit the in-memory / disk caches. One 429 → all callers back off
    // together instead of hammering.
    @Volatile private var rateLimitedUntilMs = 0L
    @Volatile private var rateLimitStreak = 0

    // Separate gate for the legacy endpoints (home charts / trending / featured …) which
    // live on a different, third-party host. That host throttles routinely; its 429s used
    // to arm the SAME gate as the HQ API, so a throttled home screen froze HQ playback
    // ("HQ source busy" on every song) while the HQ backend was perfectly healthy.
    @Volatile private var legacyRateLimitedUntilMs = 0L
    @Volatile private var legacyRateLimitStreak = 0

    private fun isRateLimited(): Boolean = System.currentTimeMillis() < rateLimitedUntilMs

    private fun isLegacyRateLimited(): Boolean = System.currentTimeMillis() < legacyRateLimitedUntilMs

    // TTL rather than audioQualityFlow: the flow only re-emits on DataStore writes, so it
    // would miss the isOnWifi() switch that getAudioQuality() re-checks per call.
    @Volatile private var cachedQuality: AudioQuality = AudioQuality.HIGH
    @Volatile private var cachedQualityAtMs = 0L

    private fun cachedAudioQuality(): AudioQuality {
        val now = System.currentTimeMillis()
        if (now - cachedQualityAtMs < 1_000L) return cachedQuality
        return runBlocking {
            try {
                sessionManager.getAudioQuality()
            } catch (e: Exception) {
                AudioQuality.HIGH
            }
        }.also {
            cachedQuality = it
            cachedQualityAtMs = now
        }
    }

    private fun selectStreamUrl(
        downloadUrls: Map<String, String>,
        quality: AudioQuality
    ): String? {
        val targetKbps = when (quality) {
            AudioQuality.LOW -> 96
            AudioQuality.MEDIUM -> 160
            AudioQuality.HIGH -> 320
            AudioQuality.AUTO -> 160
        }
        return pickStreamUrl(downloadUrls, targetKbps)
    }

    private fun formatArtistRole(role: String?): String =
        (role ?: "Artist").replace("_", " ").split(" ").joinToString(" ") { it.capitalize() }

    /**
     * True when the shared 429 backoff gate is currently active. Lets callers (e.g. a
     * Listen Together guest) skip a doomed HQ resolve and fall straight to YouTube so
     * the room stays in sync instead of stalling on a rate-limited backend.
     */
    fun isInBackoff(): Boolean = isRateLimited()

    @Synchronized
    private fun noteRateLimited() {
        rateLimitStreak = (rateLimitStreak + 1).coerceAtMost(6)
        // 15s, 30s, 60s, 120s, 240s … capped at 5 min
        val backoff = (15_000L shl (rateLimitStreak - 1)).coerceAtMost(5 * 60_000L)
        rateLimitedUntilMs = System.currentTimeMillis() + backoff
        android.util.Log.w("RemoteAudio", "BACKOFF: 429 — pausing all RemoteAudio network for ${backoff / 1000}s (streak=$rateLimitStreak)")
        com.suvojeet.suvmusic.util.HqDiagnostics.log("backoff", "HQ gate ARMED for ${backoff / 1000}s (streak=$rateLimitStreak) — genuine 429 from the HQ API")
    }

    @Synchronized
    private fun noteSuccess() {
        if (rateLimitStreak != 0 || rateLimitedUntilMs != 0L) {
            rateLimitStreak = 0
            rateLimitedUntilMs = 0L
        }
    }

    @Synchronized
    private fun noteLegacyRateLimited() {
        legacyRateLimitStreak = (legacyRateLimitStreak + 1).coerceAtMost(6)
        val backoff = (15_000L shl (legacyRateLimitStreak - 1)).coerceAtMost(5 * 60_000L)
        legacyRateLimitedUntilMs = System.currentTimeMillis() + backoff
        android.util.Log.w("RemoteAudio", "BACKOFF(legacy): 429 — pausing legacy endpoints for ${backoff / 1000}s (streak=$legacyRateLimitStreak)")
        com.suvojeet.suvmusic.util.HqDiagnostics.log("backoff", "LEGACY gate armed for ${backoff / 1000}s (streak=$legacyRateLimitStreak) — home/charts host throttled (does NOT block HQ)")
    }

    @Synchronized
    private fun noteLegacySuccess() {
        if (legacyRateLimitStreak != 0 || legacyRateLimitedUntilMs != 0L) {
            legacyRateLimitStreak = 0
            legacyRateLimitedUntilMs = 0L
        }
    }

    /** True when [e] is a Retrofit HTTP 429 (rate limited). */
    private fun is429(e: Throwable): Boolean =
        e::class.qualifiedName == "retrofit2.HttpException" &&
            runCatching { e.javaClass.getMethod("code").invoke(e) as Int }.getOrNull() == 429

    companion object {
        /** Prefix for the synthetic playlist id behind an HQ artist's "Top songs → See all". */
        const val ARTIST_SONGS_PREFIX = "hqartist_songs:"
        private val API_BASE_URL get() = RemoteConstants.API_BASE_URL
        private val BASE_URL get() = RemoteConstants.LEGACY_BASE_URL
        private val DES_KEY get() = RemoteConstants.DES_KEY

        private const val QUALITY_96 = "_96.mp4"
        private const val QUALITY_160 = "_160.mp4"
        private const val QUALITY_320 = "_320.mp4"
    }
    
    /**
     * Search for songs on RemoteAudio.
     *
     * Legacy nullable-free entry point kept for existing callers; it collapses a typed
     * failure back to an empty list. Prefer [searchResult] in new code so the UI can tell
     * "no results" apart from "offline"/"upstream error".
     */
    suspend fun search(query: String): List<Song> = searchResult(query).getOrDefault(emptyList())

    /**
     * Typed variant of [search]: returns [AppResult.Success] (possibly with an empty list
     * when the backend genuinely had nothing) or [AppResult.Failure] with a classified
     * [com.suvojeet.suvmusic.core.model.AppError]. Failures are also reported to telemetry.
     *
     * POLICY: this backend rate-limits (429) aggressively. It must only be called from the
     * Search tab, song-detail resolution, and the hybrid HQ playback path — NEVER from home
     * / recommendation section generation (which fires one search per row). The recommendation
     * engine routes home content through YouTube only; do not add a RemoteAudio call there.
     * Every call is logged below, so a stray home-path call shows up as a burst of RemoteAudio
     * searches in logcat.
     */
    suspend fun searchResult(query: String): AppResult<List<Song>> = withContext(Dispatchers.IO) {
        val cacheKey = query.trim().lowercase()
        searchCache[cacheKey]?.let { cached ->
            android.util.Log.i("RemoteAudio", "search('$query') CACHE_HIT n=${cached.size}")
            com.suvojeet.suvmusic.util.HqDiagnostics.log("search", "'$query' cache hit (${cached.size} results)")
            return@withContext AppResult.Success(cached)
        }

        // Don't touch the network while backing off from a 429 — serve disk cache if any.
        if (isRateLimited()) {
            val stale = OfflineCache.getSearch("ra:$cacheKey")
            android.util.Log.w("RemoteAudio", "search('$query') SKIP backoff active; ${if (stale != null) "serving ${stale.size} cached" else "no cache"}")
            com.suvojeet.suvmusic.util.HqDiagnostics.log("search", "'$query' SKIPPED — HQ gate active for another ${(rateLimitedUntilMs - System.currentTimeMillis()) / 1000}s; ${if (stale != null) "served ${stale.size} from disk cache" else "no cache → RateLimited(backoff)"}")
            return@withContext if (stale != null) {
                searchCache[cacheKey] = stale
                AppResult.Success(stale)
            } else {
                AppResult.Failure(com.suvojeet.suvmusic.core.model.AppError.RateLimited("backoff"))
            }
        }

        val started = System.currentTimeMillis()
        try {
            android.util.Log.i("RemoteAudio", "search('$query') api=searchSongs start")
            val response = apiService.searchSongs(query)
            noteSuccess()
            // `/search/songs` returns a flat `data.results`; the global `/search`
            // endpoint nests them under `data.songs.results`. Accept either shape.
            val rawResults = response.data?.results ?: response.data?.songs?.results
            val rawCount = rawResults?.size ?: 0
            val songs = rawResults?.mapNotNull { parseSongDto(it) } ?: emptyList()
            val ms = System.currentTimeMillis() - started

            android.util.Log.i("RemoteAudio", "search('$query') OK in ${ms}ms raw=$rawCount parsed=${songs.size}")
            com.suvojeet.suvmusic.util.HqDiagnostics.log("search", "'$query' OK in ${ms}ms — $rawCount raw, ${songs.size} parsed")
            if (rawCount > 0 && songs.isEmpty()) {
                android.util.Log.w("RemoteAudio", "search('$query') had $rawCount raw results but all failed parseSongDto — backend schema may have shifted")
                // Raw rows arrived but none parsed → the backend schema likely shifted.
                Telemetry.report("search", "remoteaudio", com.suvojeet.suvmusic.core.model.AppError.Parse("$rawCount raw, 0 parsed"))
            }

            if (songs.isNotEmpty()) {
                searchCache[cacheKey] = songs
                // Also cache individual song details
                songs.forEach { song: Song -> songDetailsCache[song.id] = song }
                // Persist to disk so a cold start / offline launch can still show results.
                OfflineCache.putSearch("ra:$cacheKey", songs)
            }
            AppResult.Success(songs)
        } catch (e: Exception) {
            val ms = System.currentTimeMillis() - started
            val error = e.toAppError()
            if (error is com.suvojeet.suvmusic.core.model.AppError.RateLimited) noteRateLimited()
            // Name the classified error (RateLimited/Timeout/NoNetwork/…) so a 429 storm
            // is obvious in logcat and distinguishable from a parse or network failure.
            android.util.Log.e("RemoteAudio", "search('$query') FAIL in ${ms}ms ${e.javaClass.simpleName}: ${e.message} classified=${error::class.simpleName}", e)
            com.suvojeet.suvmusic.util.HqDiagnostics.log("search", "'$query' FAILED in ${ms}ms — ${e.javaClass.simpleName}: ${e.message} → classified ${error::class.simpleName}")
            Telemetry.report("search", "remoteaudio", error, mapOf("qlen" to query.length.toString()))
            // Offline-first fallback: serve last-known results from disk rather than a
            // blank screen. The failure is still recorded above for telemetry.
            val stale = OfflineCache.getSearch("ra:$cacheKey")
            if (stale != null) {
                android.util.Log.i("RemoteAudio", "search('$query') FALLBACK serving ${stale.size} STALE cached results (after ${error::class.simpleName})")
                searchCache[cacheKey] = stale
                AppResult.Success(stale)
            } else {
                android.util.Log.w("RemoteAudio", "search('$query') FALLBACK no cached results -> returning Failure(${error::class.simpleName})")
                AppResult.Failure(error)
            }
        }
    }
    
    /**
     * Search for artists on RemoteAudio.
     */
    suspend fun searchArtists(query: String): List<com.suvojeet.suvmusic.core.model.Artist> = withContext(Dispatchers.IO) {
        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", "searchArtists('$query') SKIP backoff active")
            return@withContext emptyList()
        }
        try {
            val response = playlistApiService.searchArtists(query)
            noteSuccess()
            response.data?.results.orEmpty().mapNotNull { dto ->
                val id = dto.id ?: return@mapNotNull null
                com.suvojeet.suvmusic.core.model.Artist(
                    id = id,
                    name = dto.name.orEmpty().decodeHtml(),
                    thumbnailUrl = bestImageUrl(dto.image)
                )
            }
        } catch (e: Exception) {
            if (is429(e)) noteRateLimited()
            android.util.Log.e("RemoteAudio", "searchArtists('$query') failed: ${e.javaClass.simpleName}: ${e.message}")
            emptyList()
        }
    }

    /**
     * Search for albums on RemoteAudio.
     */
    suspend fun searchAlbums(query: String): List<com.suvojeet.suvmusic.core.model.Album> = withContext(Dispatchers.IO) {
        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", "searchAlbums('$query') SKIP backoff active")
            return@withContext emptyList()
        }
        try {
            val response = apiService.searchAlbums(query, limit = 20)
            noteSuccess()
            response.data?.results?.mapNotNull { dto ->
                val id = dto.id ?: return@mapNotNull null
                com.suvojeet.suvmusic.core.model.Album(
                    id = id,
                    title = (dto.name ?: "").decodeHtml(),
                    artist = "",
                    thumbnailUrl = bestImageUrl(dto.image),
                    year = dto.year
                )
            } ?: emptyList()
        } catch (e: Exception) {
            if (is429(e)) noteRateLimited()
            android.util.Log.e("RemoteAudio", "searchAlbums('$query') failed: ${e.javaClass.simpleName}: ${e.message}")
            emptyList()
        }
    }

    /**
     * Search for playlists on RemoteAudio.
     */
    suspend fun searchPlaylists(query: String): List<com.suvojeet.suvmusic.core.model.Playlist> = withContext(Dispatchers.IO) {
        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", "searchPlaylists('$query') SKIP backoff active")
            throw IllegalStateException("Too many requests — please try again in a moment.")
        }
        try {
            val response = playlistApiService.searchPlaylists(query)
            noteSuccess()
            response.data?.results.orEmpty().mapNotNull { dto -> dto.toPlaylist(author = "Featured") }
        } catch (e: Exception) {
            if (is429(e)) noteRateLimited()
            android.util.Log.e("RemoteAudio", "searchPlaylists('$query') failed: ${e.javaClass.simpleName}: ${e.message}")
            throw e
        }
    }

    private fun com.suvojeet.suvmusic.data.repository.remote.PlaylistSearchItem.toPlaylist(
        author: String
    ): Playlist? {
        val id = id ?: return null
        return Playlist(
            id = id,
            title = title.orEmpty().decodeHtml().ifBlank { "Playlist" },
            author = author,
            thumbnailUrl = bestImageUrl(image),
            songs = emptyList()
        )
    }


    /**
     * Get detailed artist profile.
     */
    suspend fun getArtist(artistId: String): com.suvojeet.suvmusic.core.model.Artist? = withContext(Dispatchers.IO) {
        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", "getArtist($artistId) SKIP backoff active")
            return@withContext null
        }
        try {
            // Profile and the full album list in parallel: topAlbums is only the first
            // handful, and the discography "See all" shows whatever this returns.
            val (response, allAlbums) = coroutineScope {
                val profile = async { apiService.getArtist(artistId, songCount = 20, albumCount = 20) }
                val albums = async { getArtistAllAlbums(artistId, artistName = "") }
                profile.await() to albums.await()
            }
            noteSuccess()
            val data = response.data ?: return@withContext null
            val name = data.name ?: "Unknown Artist"
            val image = bestImageUrl(data.image)
            val fans = data.fanCount
            val description = data.wiki?.decodeHtml()

            val topSongs = data.topSongs?.mapNotNull { parseSongDto(it) } ?: emptyList()

            val topAlbums = data.topAlbums?.mapNotNull { albumDto ->
                val albumId = albumDto.id ?: return@mapNotNull null
                val title = albumDto.name ?: "Album"
                val albumImage = bestImageUrl(albumDto.image)
                val year = albumDto.year
                com.suvojeet.suvmusic.core.model.Album(
                    id = albumId,
                    title = title.decodeHtml(),
                    artist = name.decodeHtml(),
                    thumbnailUrl = albumImage,
                    year = year
                )
            } ?: emptyList()
            val albums = (topAlbums + allAlbums.map { it.copy(artist = name.decodeHtml()) })
                .distinctBy { it.id }

            com.suvojeet.suvmusic.core.model.Artist(
                id = artistId,
                name = name.decodeHtml(),
                thumbnailUrl = image,
                description = description,
                subscribers = if (!fans.isNullOrBlank()) "$fans Fans" else null,
                songs = topSongs,
                albums = albums,
                // Top songs → "See all" opens every song (paged /artists/{id}/songs).
                songsBrowseId = if (topSongs.isNotEmpty()) ARTIST_SONGS_PREFIX + artistId else null
            )
        } catch (e: Exception) {
            if (is429(e)) noteRateLimited()
            android.util.Log.e("RemoteAudio", "getArtist($artistId) failed: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }
    
    /**
     * Get song details by ID.
     */
    suspend fun getSongDetails(songId: String): Song? = withContext(Dispatchers.IO) {
        if (songDetailsCache.containsKey(songId)) {
            android.util.Log.i("RemoteAudio", "getSongDetails($songId) CACHE_HIT")
            return@withContext songDetailsCache[songId]
        }

        // Skip while backing off — prevents the player from re-hitting a 429 every few
        // seconds while resolving a stream URL.
        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", "getSongDetails($songId) SKIP backoff active")
            com.suvojeet.suvmusic.util.HqDiagnostics.log("details", "getSongDetails($songId) SKIPPED — HQ gate active")
            return@withContext null
        }

        val started = System.currentTimeMillis()
        try {
            android.util.Log.i("RemoteAudio", "getSongDetails($songId) api=getSongDetails start")
            val response = apiService.getSongDetails(songId)
            noteSuccess()
            val rawCount = response.data?.size ?: 0
            val dto = response.data?.firstOrNull()
            val downloadCount = dto?.downloadUrl?.size ?: 0
            val result = dto?.let { parseSongDto(it) }
            val ms = System.currentTimeMillis() - started

            if (result == null) {
                android.util.Log.e(
                    "RemoteAudio",
                    "getSongDetails($songId) FAIL_PARSE in ${ms}ms success=${response.success} raw=$rawCount downloadUrls=$downloadCount",
                )
            } else {
                android.util.Log.i(
                    "RemoteAudio",
                    "getSongDetails($songId) OK in ${ms}ms title='${result.title}' downloadUrls=$downloadCount streamUrl=${if (result.streamUrl.isNullOrBlank()) "BLANK" else "ok"}",
                )
            }

            result?.let { songDetailsCache[songId] = it }
            result
        } catch (e: Exception) {
            if (is429(e)) noteRateLimited()
            val ms = System.currentTimeMillis() - started
            android.util.Log.e("RemoteAudio", "getSongDetails($songId) FAIL in ${ms}ms ${e.javaClass.simpleName}: ${e.message}", e)
            Telemetry.report("song.details", "remoteaudio", e.toAppError(), mapOf("id" to songId))
            null
        }
    }
    
    /**
     * Get stream URL for a song (320kbps).
     */
    suspend fun getStreamUrl(songId: String, quality: Int = 320): String? = withContext(Dispatchers.IO) {
        val cacheKey = "${songId}_$quality"
        streamUrlCache[cacheKey]?.let {
            android.util.Log.i("RemoteAudio", ">> getStreamUrl ENTER vid=$songId q=$quality CACHE_HIT")
            return@withContext it
        }

        // Don't even attempt while backing off from a 429 — the player would just
        // re-trigger the throttle and stall waiting for a URL that won't come.
        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", ">> getStreamUrl SKIP vid=$songId q=$quality backoff active")
            com.suvojeet.suvmusic.util.HqDiagnostics.log("stream", "getStreamUrl($songId) SKIPPED — HQ gate active for another ${(rateLimitedUntilMs - System.currentTimeMillis()) / 1000}s")
            return@withContext null
        }

        android.util.Log.i("RemoteAudio", ">> getStreamUrl ENTER vid=$songId q=$quality")
        // Retry transient failures (network blip / null) up to 2 attempts so a single
        // hiccup doesn't stop playback. Parity with the YouTube path, which already retries.
        val maxAttempts = 2
        var lastError: Exception? = null
        repeat(maxAttempts) { attempt ->
            val started = System.currentTimeMillis()
            try {
                val song = getSongDetails(songId)
                val downloadUrls = song?.remoteAudioMetadata?.downloadUrls ?: emptyMap()
                val streamUrl = pickStreamUrl(downloadUrls, quality) ?: song?.streamUrl
                val ms = System.currentTimeMillis() - started

                if (streamUrl.isNullOrBlank()) {
                    android.util.Log.e("RemoteAudio", "<< getStreamUrl vid=$songId NULL (attempt ${attempt + 1}/$maxAttempts, details=${if (song == null) "null" else "ok but no streamUrl"}) in ${ms}ms")
                    // A genuinely blank stream URL won't change on retry — bail out.
                    if (song != null) return@withContext null
                } else {
                    android.util.Log.i("RemoteAudio", "<< getStreamUrl EXIT vid=$songId ok(${streamUrl.take(80)}) in ${ms}ms")
                    com.suvojeet.suvmusic.util.HqDiagnostics.log("stream", "getStreamUrl($songId) OK in ${ms}ms")
                    streamUrlCache[cacheKey] = streamUrl
                    return@withContext streamUrl
                }
            } catch (e: Exception) {
                lastError = e
                if (is429(e)) {
                    com.suvojeet.suvmusic.util.HqDiagnostics.log("stream", "getStreamUrl($songId) got 429 from HQ API")
                    noteRateLimited(); return@withContext null
                }
                val ms = System.currentTimeMillis() - started
                android.util.Log.e("RemoteAudio", "<< getStreamUrl vid=$songId FAIL (attempt ${attempt + 1}/$maxAttempts) in ${ms}ms ${e.javaClass.simpleName}: ${e.message}")
                com.suvojeet.suvmusic.util.HqDiagnostics.log("stream", "getStreamUrl($songId) attempt ${attempt + 1} failed in ${ms}ms — ${e.javaClass.simpleName}: ${e.message}")
            }
            if (attempt < maxAttempts - 1) kotlinx.coroutines.delay(800)
        }
        lastError?.let { Telemetry.report("stream.resolve", "remoteaudio", it.toAppError(), mapOf("id" to songId)) }
        null
    }

    // ==================== Radio / Related / Recommendations ====================

    private val relatedCache = boundedCache<List<Song>>(80)

    /**
     * Get songs related to [songId] using RemoteAudio's recommendation endpoint.
     * This powers native autoplay/radio when RemoteAudio is the active source.
     */
    suspend fun getRelatedSongs(songId: String): List<Song> = withContext(Dispatchers.IO) {
        relatedCache[songId]?.let { return@withContext it }

        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", "getRelatedSongs($songId) SKIP backoff active")
            return@withContext emptyList()
        }

        try {
            val response = apiService.getSongSuggestions(songId)
            noteSuccess()
            val songs = response.data?.mapNotNull { parseSongDto(it) } ?: emptyList()

            if (songs.isNotEmpty()) {
                relatedCache[songId] = songs
                songs.forEach { songDetailsCache[it.id] = it }
            }
            songs
        } catch (e: Exception) {
            if (is429(e)) noteRateLimited()
            android.util.Log.e("RemoteAudio", "getRelatedSongs($songId) failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * Build a pool of recommended songs seeded from the user's recent RemoteAudio plays.
     * Falls back to trending/home content when no seeds are available, so the
     * home screen and queue always have RemoteAudio material to work with.
     */
    suspend fun getRecommendations(seedSongIds: List<String>): List<Song> = withContext(Dispatchers.IO) {
        val pool = mutableListOf<Song>()
        try {
            for (seed in seedSongIds.take(5)) {
                pool.addAll(getRelatedSongs(seed))
                if (pool.size >= 40) break
            }
        } catch (e: Exception) {
            android.util.Log.w("RemoteAudio", "getRecommendations seed pass failed: ${e.message}")
        }

        // Fallback: pull songs out of the home/discover sections if seeds were dry.
        if (pool.isEmpty()) {
            try {
                getHomeSections().forEach { section ->
                    section.items.forEach { item ->
                        if (item is com.suvojeet.suvmusic.core.model.HomeItem.SongItem) pool.add(item.song)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("RemoteAudio", "getRecommendations home fallback failed: ${e.message}")
            }
        }

        pool.distinctBy { it.id }
    }

    /**
     * Get top songs for an artist (used for artist radio on RemoteAudio).
     */
    suspend fun getArtistTopSongs(artistId: String): List<Song> = withContext(Dispatchers.IO) {
        try {
            getArtist(artistId)?.songs ?: emptyList()
        } catch (e: Exception) {
            android.util.Log.e("RemoteAudio", "getArtistTopSongs($artistId) failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * Get playlist details with all songs.
     */
    suspend fun getPlaylist(playlistId: String): Playlist? = withContext(Dispatchers.IO) {
        playlistCache[playlistId]?.let { return@withContext it }

        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", "getPlaylist($playlistId) SKIP backoff active")
            return@withContext null
        }

        try {
            val response = playlistApiService.getPlaylistDetails(playlistId)
            noteSuccess()
            val data = response.data ?: return@withContext null

            val audioQuality = try {
                sessionManager.getAudioQuality()
            } catch (e: Exception) {
                AudioQuality.HIGH
            }
            val rawSongs = data.songs.orEmpty()
            val songs = rawSongs.mapNotNull { parseHqAudioPlaylistSong(it, audioQuality) }

            if (songs.isEmpty()) {
                android.util.Log.w("RemoteAudio", "getPlaylist($playlistId): raw=${rawSongs.size} parsed=0")
                return@withContext null
            }

            val title = data.name?.takeIf { it.isNotBlank() } ?: "Playlist"
            val image = bestImageUrl(data.image) ?: songs.firstOrNull()?.thumbnailUrl

            val playlist = Playlist(
                id = playlistId,
                title = title.decodeHtml(),
                author = "",
                thumbnailUrl = image,
                songs = songs
            )

            playlistCache[playlistId] = playlist
            playlist
        } catch (e: Exception) {
            if (is429(e)) noteRateLimited()
            android.util.Log.e("RemoteAudio", "getPlaylist($playlistId) failed: ${e.message}")
            null
        }
    }

    /**
     * Get album details with all songs.
     */
    suspend fun getAlbum(albumId: String): Playlist? = withContext(Dispatchers.IO) {
        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", "getAlbum($albumId) SKIP backoff active")
            return@withContext null
        }
        try {
            val response = apiService.getAlbumDetails(albumId)
            noteSuccess()
            val songs = response.data?.mapNotNull { parseSongDto(it) } ?: emptyList()
            
            if (songs.isEmpty()) return@withContext null
            
            val firstSong = response.data?.firstOrNull() ?: return@withContext null
            val albumName = firstSong.album?.name ?: "Album"
            val image = bestImageUrl(firstSong.image)
            val artist = firstSong.artists?.primary?.joinToString { it.name ?: "" } ?: ""

            Playlist(
                id = albumId,
                title = albumName.decodeHtml(),
                author = artist.decodeHtml(),
                thumbnailUrl = image,
                songs = songs
            )
        } catch (e: Exception) {
            if (is429(e)) noteRateLimited()
            android.util.Log.e("RemoteAudio", "getAlbum($albumId) failed: ${e.message}")
            null
        }
    }
    /**
     * Get plain lyrics from RemoteAudio (internal fallback).
     */
    /**
     * Get plain lyrics from RemoteAudio (internal fallback).
     */
    suspend fun getLyricsFromRemote(songId: String): String? = withContext(Dispatchers.IO) {
        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", "getLyricsFromRemote($songId) SKIP backoff active")
            return@withContext null
        }
        try {
            val response = apiService.getSongLyrics(songId)
            noteSuccess()
            response.data?.lyrics
        } catch (e: Exception) {
            if (is429(e)) noteRateLimited()
            null
        }
    }
    
    /**
     * Get lyrics for a song (legacy function - now returns plain text).
     */
    suspend fun getLyrics(songId: String): String? = getLyricsFromRemote(songId)
    
    /**
     * Get home sections with dynamic content from RemoteAudio Launch Data.
     * This provides a "For You" experience with Trending, Charts, New Releases, and customized modules.
     */
    suspend fun getHomeSections(): List<com.suvojeet.suvmusic.core.model.HomeSection> = withContext(Dispatchers.IO) {
        val sections = mutableListOf<com.suvojeet.suvmusic.core.model.HomeSection>()
        
        try {
            // Use the main launch data endpoint for dynamic homepage structure
            val launchUrl = "$BASE_URL?${RemoteConstants.PARAM_CALL}${RemoteConstants.EP_LAUNCH_DATA}&api_version=4&_format=json&_marker=0"
            val response = makeRequest(launchUrl)
            val json = JsonParser.parseString(response).asJsonObject
            
            // Helper to parse a list of items based on their type
            fun parseHomeItems(jsonArray: com.google.gson.JsonArray): List<com.suvojeet.suvmusic.core.model.HomeItem> {
                return jsonArray.mapNotNull { element ->
                    val obj = element.asJsonObject
                    val type = obj.get("type")?.asString ?: ""
                    
                    when (type) {
                        "song" -> {
                            parseSong(obj)?.let { com.suvojeet.suvmusic.core.model.HomeItem.SongItem(it) }
                        }
                        "album" -> {
                            val id = obj.get("id")?.asString?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            val title = obj.get("title")?.asString ?: obj.get("name")?.asString ?: ""
                            val image = obj.get("image")?.asString?.toHighResImage()
                            val artist = obj.get("primary_artists")?.asString ?: obj.get("music")?.asString ?: ""
                            val year = obj.get("year")?.asString
                            
                            com.suvojeet.suvmusic.core.model.HomeItem.AlbumItem(
                                com.suvojeet.suvmusic.core.model.Album(id = id, title = title.decodeHtml(), artist = artist.decodeHtml(), thumbnailUrl = image, year = year)
                            )
                        }
                        "playlist" -> {
                            val id = obj.get("id")?.asString?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            val title = obj.get("title")?.asString ?: obj.get("name")?.asString ?: ""
                            val image = obj.get("image")?.asString?.toHighResImage()
                            val count = obj.get("song_count")?.asInt ?: obj.get("count")?.asInt ?: 0
                            
                            com.suvojeet.suvmusic.core.model.HomeItem.PlaylistItem(
                                com.suvojeet.suvmusic.core.model.PlaylistDisplayItem(id, title.decodeHtml(), "", "Featured", image, count)
                            )
                        }
                        "chart" -> {
                            val id = obj.get("id")?.asString?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            val title = obj.get("title")?.asString ?: "Chart"
                            val image = obj.get("image")?.asString?.toHighResImage()
                            val count = obj.get("count")?.asInt ?: 0
                            
                            com.suvojeet.suvmusic.core.model.HomeItem.PlaylistItem(
                                com.suvojeet.suvmusic.core.model.PlaylistDisplayItem(id, title.decodeHtml(), "", "Top Charts", image, count)
                            )
                        }
                        "radio_station" -> {
                            val id = obj.get("id")?.asString?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            val title = obj.get("title")?.asString ?: "Radio"
                            val image = obj.get("image")?.asString?.toHighResImage()
                            
                            com.suvojeet.suvmusic.core.model.HomeItem.PlaylistItem(
                                com.suvojeet.suvmusic.core.model.PlaylistDisplayItem("radio_$id", title.decodeHtml(), "", "Radio", image, 0)
                            )
                        }
                        "artist" -> {
                             val id = obj.get("id")?.asString?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            val title = obj.get("title")?.asString ?: obj.get("name")?.asString ?: ""
                            val image = obj.get("image")?.asString?.toHighResImage()
                             com.suvojeet.suvmusic.core.model.HomeItem.ArtistItem(
                                com.suvojeet.suvmusic.core.model.Artist(id, title.decodeHtml(), image)
                            )
                        }
                        else -> null
                    }
                }
            }

            // 1. New Trending
            if (json.has("new_trending")) {
                val trendingList = json.getAsJsonArray("new_trending")
                val items = parseHomeItems(trendingList)
                if (items.isNotEmpty()) {
                    sections.add(com.suvojeet.suvmusic.core.model.HomeSection("Trending Now 🔥", items))
                }
            }
            
            // 2. Top Charts
            if (json.has("charts")) {
                val chartsList = json.getAsJsonArray("charts")
                val items = parseHomeItems(chartsList)
                if (items.isNotEmpty()) {
                    sections.add(com.suvojeet.suvmusic.core.model.HomeSection("Top Charts 📊", items))
                }
            }
            
            // 3. New Albums
            if (json.has("new_albums")) {
                val albumsList = json.getAsJsonArray("new_albums")
                val items = parseHomeItems(albumsList)
                if (items.isNotEmpty()) {
                    sections.add(com.suvojeet.suvmusic.core.model.HomeSection("New Releases 🆕", items))
                }
            }
            
            // 4. Browse Discover (Dynamic Sections)
            if (json.has("browse_discover")) {
                val discoverList = json.getAsJsonArray("browse_discover")
                discoverList.forEach { element ->
                    val sectionObj = element.asJsonObject
                    val title = sectionObj.get("title")?.asString
                    val data = sectionObj.getAsJsonArray("data")
                    
                    if (!title.isNullOrBlank() && data != null && data.size() > 0) {
                        val items = parseHomeItems(data)
                        if (items.isNotEmpty()) {
                            sections.add(com.suvojeet.suvmusic.core.model.HomeSection(title.decodeHtml(), items))
                        }
                    }
                }
            }
            
            // 5. Radio
            if (json.has("radio")) {
                val radioList = json.getAsJsonArray("radio")
                val items = parseHomeItems(radioList)
                if (items.isNotEmpty()) {
                    sections.add(com.suvojeet.suvmusic.core.model.HomeSection("Radio Stations 📻", items))
                }
            }
            
            // 6. Top Playlists (Global)
            if (json.has("top_playlists")) {
                val plList = json.getAsJsonArray("top_playlists")
                val items = parseHomeItems(plList)
                if (items.isNotEmpty()) {
                    sections.add(com.suvojeet.suvmusic.core.model.HomeSection("Featured Playlists 🎧", items))
                }
            }

        } catch (e: Exception) {
            android.util.Log.e("RemoteAudio", "Error fetching dynamic home sections", e)
        }

        // Always merge the static catalogue on top of whatever dynamic gave us.
        // Launch data is region-dependent and often returns only 1–2 sections,
        // which leaves the home screen feeling empty. Dedupe by title so a
        // section appearing in both sources isn't shown twice.
        try {
            val staticSections = fetchStaticHomeSections()
            if (staticSections.isNotEmpty()) {
                val existingTitles = sections.map { it.title }.toMutableSet()
                for (s in staticSections) {
                    if (existingTitles.add(s.title)) sections.add(s)
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("RemoteAudio", "Static home merge failed: ${e.message}")
        }

        sections
    }

    /**
     * Fallback: Get home sections with manual fetches if Launch Data fails.
     */
    private suspend fun fetchStaticHomeSections(): List<com.suvojeet.suvmusic.core.model.HomeSection> = withContext(Dispatchers.IO) {
        val sections = mutableListOf<com.suvojeet.suvmusic.core.model.HomeSection>()
        
        try {
            // Charts, new releases, trending songs and featured playlists come from the
            // HQ API now. They used to be scraped straight from the upstream web API
            // (own rate limit, DES-encrypted stream URLs, a different JSON shape per
            // endpoint).
            sections.addAll(fetchApiHomeSections())

            // 5. Top Artists - Using content.getArtists (trending artists)
            try {
                val artistsUrl = "$BASE_URL?${RemoteConstants.PARAM_CALL}${RemoteConstants.EP_SEARCH_ARTIST}&_format=json&q=top+indian+artists&n=15"
                val artistsResponse = makeRequest(artistsUrl)
                val artistsJson = JsonParser.parseString(artistsResponse)
                
                val artistResults = if (artistsJson.isJsonObject && artistsJson.asJsonObject.has("results")) {
                    artistsJson.asJsonObject.getAsJsonArray("results")
                } else {
                    null
                }
                
                if (artistResults != null && artistResults.size() > 0) {
                    val artistItems = artistResults.take(10).mapNotNull { artistElement ->
                        val artistObj = artistElement.asJsonObject
                        val artistId = artistObj.get("id")?.asString ?: return@mapNotNull null
                        val name = artistObj.get("name")?.asString 
                            ?: artistObj.get("title")?.asString ?: "Artist"
                        val image = artistObj.get("image")?.asString?.toHighResImage()
                        
                        com.suvojeet.suvmusic.core.model.HomeItem.ArtistItem(
                            com.suvojeet.suvmusic.core.model.Artist(
                                id = artistId,
                                name = name.decodeHtml(),
                                thumbnailUrl = image
                            )
                        )
                    }
                    if (artistItems.isNotEmpty()) {
                        sections.add(com.suvojeet.suvmusic.core.model.HomeSection("Top Artists 🎤", artistItems))
                    }
                }
            } catch (e: Exception) { android.util.Log.e("RemoteAudio", "Artists fetch error", e) }
            
            // 7. Editorial Picks / Radio Stations - Using content.getRadioStations
            try {
                val radioUrl = "$BASE_URL?${RemoteConstants.PARAM_CALL}${RemoteConstants.EP_RADIO_STATIONS}&_format=json&n=15"
                val radioResponse = makeRequest(radioUrl)
                val radioJson = JsonParser.parseString(radioResponse)
                
                val radioList = if (radioJson.isJsonObject && radioJson.asJsonObject.has("data")) {
                    radioJson.asJsonObject.getAsJsonArray("data")
                } else if (radioJson.isJsonArray) {
                    radioJson.asJsonArray
                } else {
                    null
                }
                
                if (radioList != null && radioList.size() > 0) {
                    val radioItems = radioList.take(8).mapNotNull { radioElement ->
                        val radioObj = radioElement.asJsonObject
                        val radioId = (radioObj.get("id")?.asString 
                            ?: radioObj.get("stationid")?.asString)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val name = radioObj.get("name")?.asString 
                            ?: radioObj.get("title")?.asString ?: "Radio"
                        val image = radioObj.get("image")?.asString?.toHighResImage()
                        
                        com.suvojeet.suvmusic.core.model.HomeItem.PlaylistItem(
                            com.suvojeet.suvmusic.core.model.PlaylistDisplayItem(
                                id = "radio_$radioId",
                                name = name.decodeHtml(),
                                url = "",
                                uploaderName = "Radio",
                                thumbnailUrl = image,
                                songCount = 0
                            )
                        )
                    }
                    if (radioItems.isNotEmpty()) {
                        sections.add(com.suvojeet.suvmusic.core.model.HomeSection("Radio Stations 📻", radioItems))
                    }
                }
            } catch (e: Exception) { android.util.Log.e("RemoteAudio", "Radio stations fetch error", e) }
            
        } catch (e: Exception) {
            android.util.Log.e("RemoteAudio", "Home sections error", e)
        }
        
        sections
    }
    
    /**
     * Get featured/trending playlists from RemoteAudio for the library.
     */
    suspend fun getFeaturedPlaylists(): List<com.suvojeet.suvmusic.core.model.PlaylistDisplayItem> = withContext(Dispatchers.IO) {
        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", "getFeaturedPlaylists SKIP backoff active")
            return@withContext emptyList()
        }
        val charts = apiCall("charts") { apiService.getCharts().data }.orEmpty()
            .mapNotNull { it.toDisplayItem("Top Charts") }
        val featured = apiCall("featured") { apiService.getFeaturedPlaylists(page = 1, limit = 20).data?.results }.orEmpty()
            .mapNotNull { it.toDisplayItem("Featured") }
        (charts + featured).distinctBy { it.id }
    }

    // ==================== HQ API catalogue (charts, trending, new, artist pages) ====================

    /** Runs an HQ API call; a failure yields null (and arms the 429 gate on a 429). */
    private suspend fun <T> apiCall(what: String, block: suspend () -> T?): T? = try {
        block().also { noteSuccess() }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        if (is429(e)) noteRateLimited()
        android.util.Log.e("RemoteAudio", "$what failed: ${e.javaClass.simpleName}: ${e.message}")
        null
    }

    private fun com.suvojeet.suvmusic.data.repository.remote.RemoteAudioPlaylistInfoDto.toDisplayItem(
        uploader: String
    ): com.suvojeet.suvmusic.core.model.PlaylistDisplayItem? {
        val id = id?.takeIf { it.isNotBlank() } ?: return null
        return com.suvojeet.suvmusic.core.model.PlaylistDisplayItem(
            id = id,
            name = (name ?: "Playlist").decodeHtml(),
            url = "",
            uploaderName = uploader,
            thumbnailUrl = bestImageUrl(image),
            songCount = songCount ?: 0
        )
    }

    private fun com.suvojeet.suvmusic.data.repository.remote.RemoteAudioAlbumDto.toAlbum(
        artist: String = ""
    ): com.suvojeet.suvmusic.core.model.Album? {
        val id = id?.takeIf { it.isNotBlank() } ?: return null
        return com.suvojeet.suvmusic.core.model.Album(
            id = id,
            title = (name ?: "Album").decodeHtml(),
            artist = artist.decodeHtml(),
            thumbnailUrl = bestImageUrl(image),
            year = year
        )
    }

    /** Home rows served by the HQ API, fetched in parallel. Empty rows are left out. */
    private suspend fun fetchApiHomeSections(): List<com.suvojeet.suvmusic.core.model.HomeSection> = coroutineScope {
        if (isRateLimited()) return@coroutineScope emptyList()
        val trendingSongs = async { apiCall("trending songs") { apiService.getTrending("song").data?.songs } }
        val charts = async { apiCall("charts") { apiService.getCharts().data } }
        val newAlbums = async { apiCall("new albums") { apiService.getNewAlbums(page = 1, limit = 20).data?.results } }
        val featured = async { apiCall("featured playlists") { apiService.getFeaturedPlaylists(page = 1, limit = 20).data?.results } }
        val trendingAlbums = async { apiCall("trending albums") { apiService.getTrending("album").data?.albums } }

        val sections = mutableListOf<com.suvojeet.suvmusic.core.model.HomeSection>()
        fun add(title: String, items: List<com.suvojeet.suvmusic.core.model.HomeItem>) {
            if (items.isNotEmpty()) sections.add(com.suvojeet.suvmusic.core.model.HomeSection(title, items))
        }
        add("Trending Now 🔥", trendingSongs.await().orEmpty().take(20).mapNotNull { dto ->
            parseSongDto(dto)?.also { songDetailsCache[it.id] = it }
                ?.let { com.suvojeet.suvmusic.core.model.HomeItem.SongItem(it) }
        })
        add("Top Charts 📊", charts.await().orEmpty().mapNotNull { dto ->
            dto.toDisplayItem("Top Charts")?.let { com.suvojeet.suvmusic.core.model.HomeItem.PlaylistItem(it) }
        })
        add("New Releases 🆕", newAlbums.await().orEmpty().mapNotNull { dto ->
            dto.toAlbum()?.let { com.suvojeet.suvmusic.core.model.HomeItem.AlbumItem(it) }
        })
        add("Featured Playlists 🎧", featured.await().orEmpty().mapNotNull { dto ->
            dto.toDisplayItem("Featured")?.let { com.suvojeet.suvmusic.core.model.HomeItem.PlaylistItem(it) }
        })
        add("Popular Albums 💿", trendingAlbums.await().orEmpty().mapNotNull { dto ->
            dto.toAlbum()?.let { com.suvojeet.suvmusic.core.model.HomeItem.AlbumItem(it) }
        })
        sections
    }

    /**
     * Every song by an HQ artist, most popular first, as a playlist (for "See all").
     * Pages through `/artists/{id}/songs` (0-based) until `lastPage`, capped at
     * [maxPages] so a 5000-song catalogue doesn't make hundreds of requests.
     */
    suspend fun getArtistSongsPlaylist(playlistId: String, maxPages: Int = 10): Playlist? = withContext(Dispatchers.IO) {
        val artistId = playlistId.removePrefix(ARTIST_SONGS_PREFIX)
        playlistCache[playlistId]?.let { return@withContext it }
        if (isRateLimited()) return@withContext null
        val songs = mutableListOf<Song>()
        for (page in 0 until maxPages) {
            val result = apiCall("artist songs p$page") { apiService.getArtistSongs(artistId, page = page).data } ?: break
            result.results.orEmpty().mapNotNullTo(songs) { parseSongDto(it) }
            if (result.lastPage != false || result.results.isNullOrEmpty()) break
        }
        if (songs.isEmpty()) return@withContext null
        val distinct = songs.distinctBy { it.id }
        distinct.forEach { songDetailsCache[it.id] = it }
        Playlist(
            id = playlistId,
            title = "Top songs",
            author = distinct.first().artist,
            thumbnailUrl = distinct.first().thumbnailUrl,
            songs = distinct
        ).also { playlistCache[playlistId] = it }
    }

    /** All of an HQ artist's albums (0-based pages), up to [maxPages] pages, fetched in parallel. */
    private suspend fun getArtistAllAlbums(
        artistId: String,
        artistName: String,
        maxPages: Int = 4
    ): List<com.suvojeet.suvmusic.core.model.Album> = coroutineScope {
        (0 until maxPages).map { page ->
            async { apiCall("artist albums p$page") { apiService.getArtistAlbums(artistId, page = page).data } }
        }.awaitAll()
            .takeWhileInclusive { it != null && it.lastPage == false }
            .flatMap { it?.results.orEmpty() }
            .mapNotNull { it.toAlbum(artistName) }
            .distinctBy { it.id }
    }

    private inline fun <T> List<T>.takeWhileInclusive(predicate: (T) -> Boolean): List<T> {
        val out = ArrayList<T>()
        for (item in this) {
            out.add(item)
            if (!predicate(item)) break
        }
        return out
    }

    /** What a jiosaavn.com (or hqaudio) share link points at, resolved through the HQ API. */
    sealed interface SharedLink {
        data class SongLink(val song: Song) : SharedLink
        data class AlbumLink(val albumId: String) : SharedLink
        data class PlaylistLink(val playlistId: String) : SharedLink
        data class ArtistLink(val artistId: String) : SharedLink
    }

    /** Resolves a share link; null when it isn't a song/album/playlist/artist link or the lookup fails. */
    suspend fun resolveSharedLink(link: String): SharedLink? = withContext(Dispatchers.IO) {
        val path = runCatching { java.net.URI(link).path.orEmpty() }.getOrDefault("")
        when {
            path.startsWith("/song/") ->
                apiCall("song link") { apiService.getSongByLink(link).data?.firstOrNull() }
                    ?.let { parseSongDto(it) }
                    ?.also { songDetailsCache[it.id] = it }
                    ?.let { SharedLink.SongLink(it) }
            path.startsWith("/album/") -> {
                // `albums?link=` has been seen answering with a different album's songs
                // (no stream URLs) for a valid link, so only accept an album whose name
                // matches the slug in the link (/album/<slug>/<token>).
                val slug = path.split('/').getOrNull(2).orEmpty()
                apiCall("album link") { apiService.getAlbumByLink(link).data?.firstOrNull() }
                    ?.album
                    ?.takeIf { slug.isNotBlank() && slugify(it.name.orEmpty().decodeHtml()) == slug }
                    ?.id?.takeIf { it.isNotBlank() }
                    ?.let { SharedLink.AlbumLink(it) }
            }
            path.startsWith("/featured/") || path.startsWith("/s/playlist/") ->
                apiCall("playlist link") { apiService.getPlaylistByLink(link, page = 1, limit = 1).data }
                    ?.id?.takeIf { it.isNotBlank() }
                    ?.let { SharedLink.PlaylistLink(it) }
            path.startsWith("/artist/") ->
                apiCall("artist link") { apiService.getArtistByLink(link, songCount = 1, albumCount = 1).data }
                    ?.id?.takeIf { it.isNotBlank() }
                    ?.let { SharedLink.ArtistLink(it) }
            else -> null
        }
    }

    // ==================== Private Helpers ====================

    /** "Animal (Original Soundtrack)" -> "animal-original-soundtrack", the way share-link slugs are built. */
    private fun slugify(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

    /** "320kbps" -> 320. Null when the label has no number. */
    private fun kbpsOf(quality: String): Int? = Regex("\\d+").find(quality)?.value?.toIntOrNull()

    /**
     * Picks a stream by its `quality` label, never by position: the API leaves out the
     * 320kbps entry for songs that have no 320 rendition, so "the last entry is 320"
     * and "there are always 5 entries" are both wrong. Takes the best quality at or
     * below [targetKbps]; when every rendition is above the target, the lowest of them.
     */
    private fun pickStreamUrl(downloadUrls: Map<String, String>, targetKbps: Int): String? {
        val ranked = downloadUrls.mapNotNull { (quality, url) ->
            val kbps = kbpsOf(quality) ?: return@mapNotNull null
            if (url.isBlank()) null else kbps to url
        }
        if (ranked.isEmpty()) return downloadUrls.values.firstOrNull { it.isNotBlank() }
        return ranked.filter { it.first <= targetKbps }.maxByOrNull { it.first }?.second
            ?: ranked.minByOrNull { it.first }?.second
    }

    /** Largest image by its `quality` label (50x50 / 150x150 / 500x500), not by position. */
    @JvmName("bestImageUrlDto")
    private fun bestImageUrl(images: List<com.suvojeet.suvmusic.data.repository.remote.RemoteAudioImageDto>?): String? =
        images.orEmpty()
            .filter { !it.url.isNullOrBlank() }
            .maxByOrNull { it.quality?.let { q -> kbpsOf(q) } ?: 0 }
            ?.url

    @JvmName("bestImageUrlLink")
    private fun bestImageUrl(images: List<com.suvojeet.suvmusic.data.repository.remote.DownloadLink>?): String? =
        images.orEmpty()
            .filter { !it.url.isNullOrBlank() }
            .maxByOrNull { it.quality?.let { q -> kbpsOf(q) } ?: 0 }
            ?.url
    
    private fun makeRequest(url: String): String {
        if (isLegacyRateLimited()) {
            throw java.io.IOException("legacy endpoint backoff active")
        }
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.6099.230 Mobile Safari/537.36")
            .addHeader("Referer", RemoteConstants.REFERER)
            .addHeader("Origin", RemoteConstants.ORIGIN)
            .addHeader("Accept", "application/json, text/plain, */*")
            .addHeader("Accept-Language", "en-US,en;q=0.9")
            .build()

        return boundedHttpClient.newCall(request).execute().use { response ->
            val body = response.body?.string() ?: ""
            if (!response.isSuccessful) {
                // Legacy endpoints live on their own (third-party) host, so a 429 here
                // arms the LEGACY backoff only — it must never pause the HQ API, whose
                // health is unrelated.
                if (response.code == 429) noteLegacyRateLimited()
                android.util.Log.e("RemoteAudio", "HTTP ${response.code} for ${request.url.host}${request.url.encodedPath} (body ${body.length} chars)")
                com.suvojeet.suvmusic.util.HqDiagnostics.log("legacy", "HTTP ${response.code} from ${request.url.host}${request.url.encodedPath}")
            } else {
                noteLegacySuccess()
                android.util.Log.d("RemoteAudio", "HTTP ${response.code} ${request.url.host} — ${body.length} chars")
            }
            body
        }
    }
    
    private fun artistDisplayName(
        artists: com.suvojeet.suvmusic.data.repository.remote.RemoteAudioArtistsDto?
    ): String {
        val credits = artists?.primary.orEmpty()
            .ifEmpty { artists?.all.orEmpty() }
            .ifEmpty { artists?.featured.orEmpty() }
        return credits
            .mapNotNull { it.name?.decodeHtml()?.takeIf(String::isNotBlank) }
            .distinct()
            .joinToString()
            .ifBlank { "Unknown Artist" }
    }

    private fun artistDisplayName(
        artists: com.suvojeet.suvmusic.data.repository.remote.ArtistGroup?
    ): String {
        val credits = artists?.primary.orEmpty()
            .ifEmpty { artists?.all.orEmpty() }
            .ifEmpty { artists?.featured.orEmpty() }
        return credits
            .mapNotNull { it.name?.decodeHtml()?.takeIf(String::isNotBlank) }
            .distinct()
            .joinToString()
            .ifBlank { "Unknown Artist" }
    }

    private fun parseSongDto(dto: com.suvojeet.suvmusic.data.repository.remote.RemoteAudioSongDto): Song? {
        return try {
            val downloadUrlsMap = dto.downloadUrl?.mapNotNull { item ->
                val q = item.quality ?: return@mapNotNull null
                val u = item.url ?: return@mapNotNull null
                q to u
            }?.toMap() ?: emptyMap()

            val audioQuality = cachedAudioQuality()

            val streamUrl = selectStreamUrl(downloadUrlsMap, audioQuality)

            val metadata = com.suvojeet.suvmusic.core.model.RemoteAudioMetadata(
                label = dto.label?.decodeHtml(),
                playCount = dto.playCount,
                language = dto.language,
                explicitContent = dto.explicitContent,
                copyright = dto.copyright?.decodeHtml(),
                hasLyrics = dto.hasLyrics,
                year = dto.year,
                releaseDate = dto.releaseDate,
                artists = dto.artists?.all?.mapNotNull { artist ->
                    val name = artist.name ?: return@mapNotNull null
                    com.suvojeet.suvmusic.core.model.ArtistCreditInfo(
                        name = name.decodeHtml(),
                        role = formatArtistRole(artist.role),
                        thumbnailUrl = bestImageUrl(artist.image),
                        artistId = artist.id
                    )
                } ?: emptyList(),
                downloadUrls = downloadUrlsMap
            )

            Song.fromRemoteAudio(
                songId = dto.id ?: return null,
                title = (dto.name ?: "Unknown").decodeHtml(),
                artist = artistDisplayName(dto.artists),
                album = dto.album?.name?.decodeHtml() ?: "",
                duration = (dto.duration ?: 0L) * 1000,
                thumbnailUrl = bestImageUrl(dto.image),
                streamUrl = streamUrl,
                releaseDate = dto.releaseDate,
                remoteAudioMetadata = metadata
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun parseHqAudioPlaylistSong(
        dto: com.suvojeet.suvmusic.data.repository.remote.HqAudioPlaylistSong,
        audioQuality: AudioQuality
    ): Song? {
        return try {
            val songId = dto.id ?: return null
            val downloadUrlsMap = dto.downloadUrl.orEmpty().mapNotNull { link ->
                val quality = link.quality ?: return@mapNotNull null
                val url = link.url ?: return@mapNotNull null
                quality to url
            }.toMap()

            val streamUrl = selectStreamUrl(downloadUrlsMap, audioQuality)

            val metadata = com.suvojeet.suvmusic.core.model.RemoteAudioMetadata(
                label = dto.label?.decodeHtml(),
                playCount = dto.playCount,
                language = dto.language,
                explicitContent = dto.explicitContent,
                copyright = dto.copyright?.decodeHtml(),
                hasLyrics = dto.hasLyrics,
                year = dto.year?.toString(),
                releaseDate = dto.releaseDate,
                artists = dto.artists?.all.orEmpty().map { artist ->
                    com.suvojeet.suvmusic.core.model.ArtistCreditInfo(
                        name = artist.name.orEmpty().decodeHtml(),
                        role = formatArtistRole(artist.role),
                        thumbnailUrl = bestImageUrl(artist.image),
                        artistId = artist.id
                    )
                },
                downloadUrls = downloadUrlsMap
            )

            Song.fromRemoteAudio(
                songId = songId,
                title = dto.name.orEmpty().decodeHtml(),
                artist = artistDisplayName(dto.artists),
                album = dto.album?.name.orEmpty().decodeHtml(),
                duration = (dto.duration?.toLong() ?: 0L) * 1000,
                thumbnailUrl = bestImageUrl(dto.image),
                streamUrl = streamUrl,
                releaseDate = dto.releaseDate,
                remoteAudioMetadata = metadata
            )
        } catch (e: Exception) {
            android.util.Log.e("RemoteAudio", "parseHqAudioPlaylistSong(${dto.id}) failed: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }

    private fun parseSong(json: JsonObject): Song? {
        return try {
            // Check if it's the new wrapper format (has 'success' and 'data')
            if (json.has("success") && json.has("data")) {
                val data = json.get("data")
                return if (data.isJsonArray) {
                    val first = data.asJsonArray.firstOrNull()?.asJsonObject
                    first?.let { parseSongJsonObject(it) }
                } else if (data.isJsonObject) {
                    parseSongJsonObject(data.asJsonObject)
                } else null
            }

            // Fallback for internal API format
            parseSongInternal(json)
        } catch (e: Exception) {
            null
        }
    }

    private fun parseSongJsonObject(json: JsonObject): Song? {
        return try {
            val id = json.get("id")?.asString ?: return null
            val title = json.get("name")?.asString ?: json.get("song")?.asString ?: "Unknown"
            
            val albumObj = if (json.has("album") && json.get("album").isJsonObject) {
                json.getAsJsonObject("album")
            } else null
            val albumName = albumObj?.get("name")?.asString ?: json.get("album")?.asString ?: ""
            
            val duration = (json.get("duration")?.asLong ?: 0L) * 1000
            
            val images = json.getAsJsonArray("image")
            val thumbnailUrl = if (images != null && images.size() > 0) {
                images.last().asJsonObject.get("url")?.asString
            } else json.get("image")?.asString?.toHighResImage()
            
            val releaseDate = json.get("releaseDate")?.asString ?: json.get("release_date")?.asString
            
            val artistsObj = if (json.has("artists") && json.get("artists").isJsonObject) {
                json.getAsJsonObject("artists")
            } else null
            
            val primaryArtists = artistsObj?.getAsJsonArray("primary")?.map { it.asJsonObject.get("name")?.asString ?: "" }
                ?: json.get("primary_artists")?.asString?.split(",")?.map { it.trim() }
                ?: emptyList()
            
            val artistName = primaryArtists.joinToString(", ").ifBlank { "Unknown Artist" }
            
            val allArtists = artistsObj?.getAsJsonArray("all")?.mapNotNull { element ->
                val obj = element.asJsonObject
                val name = obj.get("name")?.asString ?: return@mapNotNull null
                val role = obj.get("role")?.asString ?: "Artist"
                val artistId = obj.get("id")?.asString
                val artistImage = obj.getAsJsonArray("image")?.lastOrNull()?.asJsonObject?.get("url")?.asString
                
                com.suvojeet.suvmusic.core.model.ArtistCreditInfo(
                    name = name.decodeHtml(),
                    role = formatArtistRole(role),
                    thumbnailUrl = artistImage,
                    artistId = artistId
                )
            } ?: emptyList()

            val downloadUrlsMap = mutableMapOf<String, String>()
            json.getAsJsonArray("downloadUrl")?.forEach { element ->
                val obj = element.asJsonObject
                val q = obj.get("quality")?.asString
                val u = obj.get("url")?.asString
                if (q != null && u != null) {
                    downloadUrlsMap[q] = u
                }
            }

            val audioQuality = cachedAudioQuality()

            val streamUrl = selectStreamUrl(downloadUrlsMap, audioQuality)

            val metadata = com.suvojeet.suvmusic.core.model.RemoteAudioMetadata(
                label = json.get("label")?.asString?.decodeHtml(),
                playCount = json.get("playCount")?.asLong,
                language = json.get("language")?.asString,
                explicitContent = json.get("explicitContent")?.asBoolean,
                copyright = json.get("copyright")?.asString?.decodeHtml(),
                hasLyrics = json.get("hasLyrics")?.asBoolean,
                year = json.get("year")?.asString,
                releaseDate = releaseDate,
                artists = allArtists,
                downloadUrls = downloadUrlsMap
            )

            Song.fromRemoteAudio(
                songId = id,
                title = title.decodeHtml(),
                artist = artistName.decodeHtml(),
                album = albumName.decodeHtml(),
                duration = duration,
                thumbnailUrl = thumbnailUrl,
                streamUrl = streamUrl,
                releaseDate = releaseDate,
                remoteAudioMetadata = metadata
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun parseSongInternal(json: JsonObject): Song? {
        return try {
            val id = (json.get("id")?.asString 
                ?: json.get("perma_url")?.asString?.substringAfterLast("/"))
                ?.takeIf { it.isNotBlank() }
                ?: return null
            
            val moreInfo = if (json.has("more_info") && json.get("more_info").isJsonObject) {
                json.getAsJsonObject("more_info")
            } else null

            val title = json.get("song")?.asString ?: json.get("title")?.asString ?: json.get("name")?.asString ?: "Unknown"
            val artistsJson = moreInfo?.get("primary_artists")?.asString ?: json.get("primary_artists")?.asString ?: "Unknown Artist"
            val album = moreInfo?.get("album")?.asString ?: json.get("album")?.asString ?: ""
            val duration = (moreInfo?.get("duration")?.asString?.toLongOrNull() ?: json.get("duration")?.asString?.toLongOrNull() ?: 0L) * 1000
            val image = json.get("image")?.asString?.toHighResImage()
            val releaseDate = json.get("release_date")?.asString ?: moreInfo?.get("release_date")?.asString ?: json.get("year")?.asString

            Song.fromRemoteAudio(
                songId = id,
                title = title.decodeHtml(),
                artist = artistsJson.decodeHtml(),
                album = album.decodeHtml(),
                duration = duration,
                thumbnailUrl = image,
                releaseDate = releaseDate
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun String.capitalize(): String = this.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    
    /**
     * Decrypt RemoteAudio's encrypted media URL.
     *
     * Note: the algorithm (DES-ECB) is dictated by RemoteAudio's server format and
     * is not something we control. The defensive posture here is to fail hard
     * on decrypt errors and return null, rather than silently returning the
     * encrypted blob which the caller would then attempt to use as a URL.
     */
    private fun decryptUrl(encryptedUrl: String): String? {
        return try {
            val keySpec = DESKeySpec(DES_KEY.toByteArray())
            val keyFactory = SecretKeyFactory.getInstance("DES")
            val secretKey = keyFactory.generateSecret(keySpec)

            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey)

            val decoded = Base64.decode(encryptedUrl, Base64.DEFAULT)
            val decrypted = cipher.doFinal(decoded)

            String(decrypted)
        } catch (e: Exception) {
            android.util.Log.w("RemoteAudioRepository", "decryptUrl failed: ${e.javaClass.simpleName}")
            null
        }
    }
    
    // Extension functions moved to util/Extensions.kt
    
    /**
     * Comprehensive search for songs, albums, artists, and playlists.
     * Uses autocomplete endpoint for best "instant search" results.
     */
    suspend fun searchAll(query: String): SearchResults = withContext(Dispatchers.IO) {
        // While backing off, route through search() which serves cache / a typed failure
        // without piling more requests onto a throttled host.
        if (isRateLimited()) {
            android.util.Log.w("RemoteAudio", "searchAll('$query') SKIP backoff active -> cache/search fallback")
            return@withContext SearchResults(songs = search(query))
        }
        try {
            val response = apiService.searchAll(query)
            noteSuccess()
            val data = response.data

            // Parse Songs
            var songs = data?.songs?.results?.mapNotNull { parseSongDto(it) } ?: emptyList()
            if (songs.isEmpty()) {
                android.util.Log.w("RemoteAudio", "searchAll('$query'): autocomplete returned no songs, falling back to search.getResults")
                songs = search(query)
            }

            // Parse Albums
            val albums = emptyList<com.suvojeet.suvmusic.core.model.Album>()
            
            // Parse Artists and Playlists using the new API concurrently
            val artistsDeferred = async {
                try {
                    playlistApiService.searchArtists(query).data?.results.orEmpty().mapNotNull { dto ->
                        val id = dto.id ?: return@mapNotNull null
                        com.suvojeet.suvmusic.core.model.Artist(
                            id = id,
                            name = dto.name.orEmpty().decodeHtml(),
                            thumbnailUrl = bestImageUrl(dto.image)
                        )
                    }
                } catch (e: Exception) {
                    if (is429(e)) noteRateLimited()
                    android.util.Log.e("RemoteAudio", "searchAll('$query') artists failed: ${e.javaClass.simpleName}: ${e.message}")
                    emptyList()
                }
            }

            val playlistsDeferred = async {
                try {
                    playlistApiService.searchPlaylists(query).data?.results.orEmpty()
                        .mapNotNull { dto -> dto.toPlaylist(author = "") }
                } catch (e: Exception) {
                    if (is429(e)) noteRateLimited()
                    android.util.Log.e("RemoteAudio", "searchAll('$query') playlists failed: ${e.javaClass.simpleName}: ${e.message}")
                    emptyList()
                }
            }

            val artists = artistsDeferred.await()
            val playlists = playlistsDeferred.await()
            
            return@withContext SearchResults(songs, albums, artists, playlists)

        } catch (e: Exception) {
            if (is429(e)) noteRateLimited()
            android.util.Log.e("RemoteAudio", "searchAll('$query') failed: ${e.message} — falling back to search.getResults")
            // Even if autocomplete fails entirely, still try to return songs so the tab isn't empty.
            return@withContext SearchResults(songs = search(query))
        }
    }
}

data class SearchResults(
    val songs: List<Song> = emptyList(),
    val albums: List<com.suvojeet.suvmusic.core.model.Album> = emptyList(),
    val artists: List<com.suvojeet.suvmusic.core.model.Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList()
)
