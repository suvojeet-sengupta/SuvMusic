package com.suvojeet.suvmusic.data.repository.youtube.search

import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.core.model.Artist
import com.suvojeet.suvmusic.core.model.Playlist
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.cache.OfflineCache
import com.suvojeet.suvmusic.data.error.toAppError
import com.suvojeet.suvmusic.telemetry.Telemetry
import com.suvojeet.suvmusic.data.repository.youtube.internal.YouTubeConfig
import com.suvojeet.suvmusic.data.repository.youtube.internal.YouTubeJsonParser
import com.suvojeet.suvmusic.data.repository.youtube.internal.addYouTubeAuthHeaders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles all YouTube Music search functionality.
 * Includes song search, artist search, playlist search, suggestions, and recommendations.
 */
@Singleton
class YouTubeSearchService @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val sessionManager: SessionManager,
    private val jsonParser: YouTubeJsonParser
) {

    companion object {
        const val FILTER_SONGS = "music_songs"
        const val FILTER_VIDEOS = "music_videos"
        const val FILTER_ALBUMS = "music_albums"
        const val FILTER_PLAYLISTS = "music_playlists"
        const val FILTER_ARTISTS = "music_artists"

        const val MUSIC_VIDEO_TYPE_ATV = "MUSIC_VIDEO_TYPE_ATV"
    }

    /**
     * Search for songs/videos on YouTube Music.
     */
    suspend fun search(query: String, filter: String = FILTER_SONGS): List<Song> =
        searchOrNull(query, filter) ?: emptyList()

    /**
     * Same as [search] but reports a failed network call as null instead of collapsing it
     * into "no results". Bulk callers (playlist import) need that distinction: YouTube
     * throttles a long run of searches, and treating a throttled call as an empty result
     * silently drops tracks that do exist.
     */
    suspend fun searchOrNull(query: String, filter: String = FILTER_SONGS): List<Song>? = withContext(Dispatchers.IO) {
        // Namespaced per source+filter so YouTube song/video results never collide with
        // each other or with RemoteAudio's entries in the shared disk cache.
        val cacheKey = "yt:$filter:${query.trim().lowercase()}"
        try {
            val ytService = ServiceList.all().find { it.serviceInfo.name == "YouTube" }
                ?: return@withContext emptyList<Song>()

            val searchExtractor = ytService.getSearchExtractor(query, listOf(filter), "")
            searchExtractor.fetchPage()

            val songs = searchExtractor.initialPage.items.filterIsInstance<StreamInfoItem>().mapNotNull { item ->
                try {
                    // Extract artist ID from uploader URL (format: youtube.com/channel/UC...)
                    val artistId = item.uploaderUrl?.let { url ->
                        when {
                            url.contains("/channel/") -> url.substringAfter("/channel/").substringBefore("/").substringBefore("?")
                            url.contains("/@") -> null // Handle URLs don't have direct channel IDs
                            else -> null
                        }
                    }
                    
                    Song.fromYouTube(
                        videoId = jsonParser.extractVideoId(item.url),
                        title = item.name ?: "Unknown",
                        artist = item.uploaderName ?: "Unknown Artist",
                        album = "",
                        duration = item.duration * 1000L,
                        thumbnailUrl = item.thumbnails.maxByOrNull { it.width * it.height }?.url,
                        artistId = artistId,
                        isVideo = filter == FILTER_VIDEOS,
                        isMembersOnly = false // Default to false until we verify the field name
                    )
                } catch (e: Exception) {
                    // A dropped item usually means NewPipe's item shape drifted (e.g.
                    // extractVideoId couldn't parse item.url). Log so silent result
                    // loss is detectable instead of just showing fewer results.
                    android.util.Log.w("YouTubeSearch", "dropped search item (url=${item.url}): ${e.javaClass.simpleName}: ${e.message}")
                    null
                }
            }
            // Persist non-empty results so a cold start / offline launch can still show them.
            if (songs.isNotEmpty()) OfflineCache.putSearch(cacheKey, songs)
            songs
        } catch (e: Exception) {
            e.printStackTrace()
            Telemetry.report("search", "youtube", e.toAppError(), mapOf("qlen" to query.length.toString()))
            // Offline-first fallback: last-known results beat a blank screen.
            OfflineCache.getSearch(cacheKey)
        }
    }

    /**
     * Search for artists/channels on YouTube Music.
     * Returns a list of Artist objects with basic info (id, name, thumbnail, subscribers).
     */
    suspend fun searchArtists(query: String): List<Artist> = withContext(Dispatchers.IO) {
        val cacheKey = "yt:${query.trim().lowercase()}"
        try {
            val ytService = ServiceList.all().find { it.serviceInfo.name == "YouTube" }
                ?: return@withContext emptyList()

            val searchExtractor = ytService.getSearchExtractor(query, listOf("channels"), "")
            searchExtractor.fetchPage()

            val artists = searchExtractor.initialPage.items.filterIsInstance<org.schabi.newpipe.extractor.channel.ChannelInfoItem>().take(3).mapNotNull { item ->
                try {
                    val channelId = item.url?.substringAfter("/channel/")?.substringBefore("/")?.substringBefore("?")
                    if (channelId.isNullOrBlank()) return@mapNotNull null
                    
                    Artist(
                        id = channelId,
                        name = item.name ?: "Unknown Artist",
                        thumbnailUrl = item.thumbnails.lastOrNull()?.url,
                        subscribers = item.subscriberCount.let { 
                            if (it >= 1_000_000) "${it / 1_000_000}M subscribers"
                            else if (it >= 1_000) "${it / 1_000}K subscribers"
                            else "$it subscribers"
                        }
                    )
                } catch (e: Exception) {
                    null
                }
            }
            if (artists.isNotEmpty()) OfflineCache.putArtists(cacheKey, artists)
            artists
        } catch (e: Exception) {
            e.printStackTrace()
            Telemetry.report("searchArtists", "youtube", e.toAppError(), mapOf("qlen" to query.length.toString()))
            OfflineCache.getArtists(cacheKey) ?: emptyList()
        }
    }

    /**
     * Search for playlists on YouTube Music.
     * Returns a list of Playlist objects with basic info (id, title, author, thumbnail).
     */
    suspend fun searchPlaylists(query: String): List<Playlist> = withContext(Dispatchers.IO) {
        val cacheKey = "yt:${query.trim().lowercase()}"
        try {
            val ytService = ServiceList.all().find { it.serviceInfo.name == "YouTube" }
                ?: return@withContext emptyList()

            val searchExtractor = ytService.getSearchExtractor(query, listOf(FILTER_PLAYLISTS), "")
            searchExtractor.fetchPage()

            val playlists = searchExtractor.initialPage.items.filterIsInstance<org.schabi.newpipe.extractor.playlist.PlaylistInfoItem>().take(5).mapNotNull { item ->
                try {
                    val playlistId = item.url?.substringAfter("list=")?.substringBefore("&")
                    if (playlistId.isNullOrBlank()) return@mapNotNull null
                    
                    Playlist(
                        id = playlistId,
                        title = item.name ?: "Unknown Playlist",
                        author = item.uploaderName ?: "",
                        thumbnailUrl = item.thumbnails.lastOrNull()?.url,
                        songs = emptyList() // Will be loaded when clicked
                    )
                } catch (e: Exception) {
                    null
                }
            }
            if (playlists.isNotEmpty()) OfflineCache.putPlaylists(cacheKey, playlists)
            playlists
        } catch (e: Exception) {
            e.printStackTrace()
            Telemetry.report("searchPlaylists", "youtube", e.toAppError(), mapOf("qlen" to query.length.toString()))
            OfflineCache.getPlaylists(cacheKey) ?: emptyList()
        }
    }

    /**
     * Search for albums on YouTube Music.
     */
    suspend fun searchAlbums(query: String): List<com.suvojeet.suvmusic.core.model.Album> = withContext(Dispatchers.IO) {
        val cacheKey = "yt:${query.trim().lowercase()}"
        try {
            val ytService = ServiceList.all().find { it.serviceInfo.name == "YouTube" }
                ?: return@withContext emptyList()

            val searchExtractor = ytService.getSearchExtractor(query, listOf(FILTER_ALBUMS), "")
            searchExtractor.fetchPage()

            val albums = searchExtractor.initialPage.items.filterIsInstance<org.schabi.newpipe.extractor.playlist.PlaylistInfoItem>().mapNotNull { item ->
                try {
                    val albumId = item.url?.substringAfter("list=")?.substringBefore("&")
                    if (albumId.isNullOrBlank()) return@mapNotNull null
                    
                    com.suvojeet.suvmusic.core.model.Album(
                        id = albumId,
                        title = item.name ?: "Unknown Album",
                        artist = item.uploaderName ?: "Unknown Artist",
                        thumbnailUrl = item.thumbnails.lastOrNull()?.url,
                        year = "" // NewPipe often doesn't give year in search results
                    )
                } catch (e: Exception) {
                    null
                }
            }
            if (albums.isNotEmpty()) OfflineCache.putAlbums(cacheKey, albums)
            albums
        } catch (e: Exception) {
            e.printStackTrace()
            Telemetry.report("searchAlbums", "youtube", e.toAppError(), mapOf("qlen" to query.length.toString()))
            OfflineCache.getAlbums(cacheKey) ?: emptyList()
        }
    }

    /**
     * Get search suggestions for autocomplete.
     */
    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        
        try {
            val url = "https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&q=${java.net.URLEncoder.encode(query, "UTF-8")}"
            
            val request = okhttp3.Request.Builder()
                .url(url)
                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .build()
            
            val response = okHttpClient.newCall(request).execute()
            val body = response.body.string()
            
            // Response format: window.google.ac.h(["query",[["suggestion1",0],["suggestion2",0],...]])
            val jsonStart = body.indexOf("[[")
            val jsonEnd = body.lastIndexOf("]]") + 2
            
            if (jsonStart == -1 || jsonEnd <= jsonStart) return@withContext emptyList()
            
            val suggestionsArray = JSONArray(body.substring(jsonStart, jsonEnd))
            val suggestions = mutableListOf<String>()
            
            for (i in 0 until suggestionsArray.length()) {
                val suggestionItem = suggestionsArray.optJSONArray(i)
                if (suggestionItem != null && suggestionItem.length() > 0) {
                    val text = suggestionItem.optString(0)
                    if (text.isNotBlank()) {
                        suggestions.add(text)
                    }
                }
            }
            
            suggestions.take(8) // Limit to 8 suggestions
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    /**
     * Get related songs (Up Next / Radio) for a specific video.
     * Uses YouTube Music's "next" endpoint which provides the official recommendations.
     */
    suspend fun getRelatedSongs(videoId: String): List<Song> = withContext(Dispatchers.IO) {
        try {
            val cookies = sessionManager.getCookies()
            val authUser = sessionManager.getAuthUserIndex()

            val jsonBody = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", YouTubeConfig.CLIENT_NAME)
                        put("clientVersion", YouTubeConfig.CLIENT_VERSION)
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
                put("videoId", videoId)
                // RDAMVM + videoId is the standard radio playlist for a song on YT Music
                put("playlistId", "RDAMVM$videoId")
                put("enablePersistentPlaylistPanel", true)
                put("isAudioOnly", true)
            }

            val request = okhttp3.Request.Builder()
                .url("${YouTubeConfig.BASE_URL}/next")
                .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                .apply {
                    addYouTubeAuthHeaders(cookies, authUser)
                }
                .build()

            val response = okHttpClient.newCall(request).execute()
            val responseBody = response.body.string()
            
            parseSongsFromNextResponse(responseBody)
        } catch (e: Exception) {
            e.printStackTrace()
            Telemetry.report("relatedSongs", "youtube", e.toAppError())
            emptyList()
        }
    }

    /**
     * What YouTube Music itself knows about [videoId]'s video side.
     *
     * @property videoType the track's `musicVideoType`: `MUSIC_VIDEO_TYPE_ATV` for an
     *   audio "art track", `_OMV` for an official music video, `_UGC` for an upload, …
     * @property counterpartVideoId the official video YouTube Music pairs with an art
     *   track — the same link its own Song/Video toggle switches to.
     */
    data class MusicVideoInfo(val videoType: String?, val counterpartVideoId: String?) {
        val isArtTrack: Boolean get() = videoType == MUSIC_VIDEO_TYPE_ATV
    }

    /**
     * Asks YouTube Music's `next` endpoint for [videoId]'s type and its linked video
     * counterpart. Null when the request fails or the track isn't in the response.
     */
    suspend fun getMusicVideoInfo(videoId: String): MusicVideoInfo? = withContext(Dispatchers.IO) {
        try {
            val jsonBody = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", YouTubeConfig.CLIENT_NAME)
                        put("clientVersion", YouTubeConfig.CLIENT_VERSION)
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
                put("videoId", videoId)
                put("playlistId", "RDAMVM$videoId")
                put("enablePersistentPlaylistPanel", true)
                put("isAudioOnly", true)
            }
            val request = okhttp3.Request.Builder()
                .url("${YouTubeConfig.BASE_URL}/next")
                .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                .apply { addYouTubeAuthHeaders(sessionManager.getCookies(), sessionManager.getAuthUserIndex()) }
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                parseMusicVideoInfo(videoId, JSONObject(response.body.string()))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("YouTubeSearch", "musicVideoInfo($videoId) failed: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }

    internal fun parseMusicVideoInfo(videoId: String, root: JSONObject): MusicVideoInfo? {
        // An art track with a linked video arrives wrapped:
        // playlistPanelVideoWrapperRenderer { primaryRenderer {…}, counterpart: [ { counterpartRenderer {…} } ] }
        val wrappers = mutableListOf<JSONObject>()
        jsonParser.findAllObjects(root, "playlistPanelVideoWrapperRenderer", wrappers)
        for (wrapper in wrappers) {
            val primary = wrapper.optJSONObject("primaryRenderer")
                ?.optJSONObject("playlistPanelVideoRenderer") ?: continue
            if (primary.optString("videoId") != videoId) continue
            val counterpartArray = wrapper.optJSONArray("counterpart")
            var counterpartId: String? = null
            for (i in 0 until (counterpartArray?.length() ?: 0)) {
                val id = counterpartArray?.optJSONObject(i)
                    ?.optJSONObject("counterpartRenderer")
                    ?.optJSONObject("playlistPanelVideoRenderer")
                    ?.optString("videoId")
                if (!id.isNullOrBlank() && id != videoId) { counterpartId = id; break }
            }
            return MusicVideoInfo(musicVideoTypeOf(primary), counterpartId)
        }

        val items = mutableListOf<JSONObject>()
        jsonParser.findAllObjects(root, "playlistPanelVideoRenderer", items)
        val self = items.firstOrNull { it.optString("videoId") == videoId } ?: return null
        return MusicVideoInfo(musicVideoTypeOf(self), null)
    }

    private fun musicVideoTypeOf(renderer: JSONObject): String? =
        renderer.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optJSONObject("watchEndpointMusicSupportedConfigs")
            ?.optJSONObject("watchEndpointMusicConfig")
            ?.optString("musicVideoType")
            ?.takeIf { it.isNotBlank() }

    /**
     * One page of a YouTube Music radio / watch-next queue.
     *
     * @property continuation token for the next page, null when the radio has no more.
     */
    data class RadioPage(val songs: List<Song>, val continuation: String?)

    /**
     * Fetches one page of a YouTube Music radio through the `next` endpoint — the same
     * call the YT Music app makes for "Start radio".
     *
     * First page: pass [videoId] and/or [playlistId] (`RDAMVM<videoId>` for a song radio,
     * an artist's `RDEM…`/`RDCLAK…` station, `RDAMPL<playlistId>` for a playlist radio).
     * Later pages: pass the previous page's [RadioPage.continuation] as [continuation].
     *
     * Returns null when the request itself failed (offline, HTTP error), so callers can
     * tell a network problem from a radio that simply has nothing more.
     */
    suspend fun getRadioPage(
        videoId: String?,
        playlistId: String?,
        continuation: String? = null,
        params: String? = null
    ): RadioPage? = withContext(Dispatchers.IO) {
        try {
            val jsonBody = JSONObject().apply {
                put("context", JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", YouTubeConfig.CLIENT_NAME)
                        put("clientVersion", YouTubeConfig.CLIENT_VERSION)
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
                if (!videoId.isNullOrBlank()) put("videoId", videoId)
                if (!playlistId.isNullOrBlank()) put("playlistId", playlistId)
                if (!params.isNullOrBlank()) put("params", params)
                if (!continuation.isNullOrBlank()) put("continuation", continuation)
                put("enablePersistentPlaylistPanel", true)
                put("isAudioOnly", true)
            }
            val request = okhttp3.Request.Builder()
                .url("${YouTubeConfig.BASE_URL}/next")
                .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                .apply { addYouTubeAuthHeaders(sessionManager.getCookies(), sessionManager.getAuthUserIndex()) }
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    android.util.Log.w("YouTubeRadio", "radio page HTTP ${response.code}")
                    return@withContext null
                }
                parseRadioPage(JSONObject(response.body.string()))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("YouTubeRadio", "radio page failed: ${e.javaClass.simpleName}: ${e.message}")
            Telemetry.report("radioPage", "youtube", e.toAppError())
            null
        }
    }

    /**
     * Reads the queue items and the next-page token out of a `next` response. Only the
     * panel's own items are read — not the video counterparts YT Music nests inside
     * wrapper renderers, which are the same track again as a music video.
     */
    internal fun parseRadioPage(root: JSONObject): RadioPage {
        val panel = root.optJSONObject("continuationContents")?.optJSONObject("playlistPanelContinuation")
            ?: mutableListOf<JSONObject>().also { jsonParser.findAllObjects(root, "playlistPanelRenderer", it) }.firstOrNull()
            ?: return RadioPage(emptyList(), null)

        val songs = mutableListOf<Song>()
        val contents = panel.optJSONArray("contents")
        for (i in 0 until (contents?.length() ?: 0)) {
            val entry = contents?.optJSONObject(i) ?: continue
            val item = entry.optJSONObject("playlistPanelVideoRenderer")
                ?: entry.optJSONObject("playlistPanelVideoWrapperRenderer")
                    ?.optJSONObject("primaryRenderer")
                    ?.optJSONObject("playlistPanelVideoRenderer")
                ?: continue
            // Region-blocked / removed tracks still appear in the panel, greyed out.
            if (item.has("unplayableText")) continue
            val videoId = item.optString("videoId")
            if (videoId.isBlank()) continue

            val title = jsonParser.getRunText(item.optJSONObject("title")) ?: continue
            val bylineObj = item.optJSONObject("longBylineText") ?: item.optJSONObject("shortBylineText")
            val parts = (jsonParser.getRunText(bylineObj) ?: "").split(" • ").map { it.trim() }
            val artist = parts.firstOrNull()?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
            // Second byline part is the album for songs, but a view/like count for videos.
            val album = parts.getOrNull(1)
                ?.takeUnless { it.contains("views", ignoreCase = true) || it.contains("likes", ignoreCase = true) }
                .orEmpty()
            val artistId = bylineObj?.optJSONArray("runs")?.let { runs ->
                (0 until runs.length()).firstNotNullOfOrNull { r ->
                    runs.optJSONObject(r)?.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("browseEndpoint")?.optString("browseId")
                        ?.takeIf { it.startsWith("UC") }
                }
            }
            val duration = jsonParser.parseDurationText(jsonParser.getRunText(item.optJSONObject("lengthText")) ?: "")

            Song.fromYouTube(
                videoId = videoId,
                title = title,
                artist = artist,
                album = album,
                duration = duration,
                thumbnailUrl = jsonParser.extractThumbnail(item),
                artistId = artistId,
                isMembersOnly = false
            )?.let { songs.add(it) }
        }

        var token: String? = null
        val continuations = panel.optJSONArray("continuations")
        for (i in 0 until (continuations?.length() ?: 0)) {
            val c = continuations?.optJSONObject(i) ?: continue
            val data = c.optJSONObject("nextRadioContinuationData") ?: c.optJSONObject("nextContinuationData") ?: continue
            token = data.optString("continuation").takeIf { it.isNotBlank() }
            if (token != null) break
        }
        return RadioPage(songs.distinctBy { it.id }, token)
    }

    private fun parseSongsFromNextResponse(json: String): List<Song> {
        val songs = mutableListOf<Song>()
        try {
            val root = JSONObject(json)
            
            // Use a more robust deep search for the playlist items
            val playlistItems = mutableListOf<JSONObject>()
            jsonParser.findAllObjects(root, "playlistPanelVideoRenderer", playlistItems)
            
            if (playlistItems.isNotEmpty()) {
                for (item in playlistItems) {
                    val videoId = item.optString("videoId")
                    if (videoId.isNullOrBlank()) continue
                    
                    val title = jsonParser.getRunText(item.optJSONObject("title")) ?: "Unknown"
                    
                    // Extract artist and album from byline or longByline
                    val bylineObj = item.optJSONObject("longBylineText") ?: item.optJSONObject("shortBylineText")
                    val fullByline = jsonParser.getRunText(bylineObj) ?: ""
                    
                    val parts = fullByline.split(" • ").map { it.trim() }
                    val artist = parts.firstOrNull() ?: "Unknown Artist"
                    val album = parts.getOrNull(1) ?: ""
                    
                    val lengthText = jsonParser.getRunText(item.optJSONObject("lengthText")) ?: ""
                    val duration = jsonParser.parseDurationText(lengthText)
                    
                    val thumbnail = jsonParser.extractThumbnail(item)
                    val setVideoId = item.optString("setVideoId")

                    Song.fromYouTube(
                        videoId = videoId,
                        title = title,
                        artist = artist,
                        album = album,
                        duration = duration,
                        thumbnailUrl = thumbnail,
                        setVideoId = setVideoId,
                        isMembersOnly = false
                    )?.let { songs.add(it) }
                }
            } else {
                // Fallback to older navigation if deep search yielded nothing
                val contents = root.optJSONObject("contents")
                    ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
                    ?.optJSONObject("tabbedRenderer")
                    ?.optJSONObject("watchNextTabbedResultsRenderer")
                    ?.optJSONArray("tabs")
                    ?.optJSONObject(0)
                    ?.optJSONObject("tabRenderer")
                    ?.optJSONObject("content")
                    ?.optJSONObject("musicQueueRenderer")
                    ?.optJSONObject("content")
                    ?.optJSONObject("playlistPanelRenderer")
                    ?.optJSONArray("contents")

                if (contents != null) {
                    for (i in 0 until contents.length()) {
                        val item = contents.optJSONObject(i)?.optJSONObject("playlistPanelVideoRenderer")
                        if (item != null) {
                            val videoId = item.optString("videoId")
                            val title = jsonParser.getRunText(item.optJSONObject("title")) ?: "Unknown"
                            val longByline = jsonParser.getRunText(item.optJSONObject("longBylineText")) ?: ""
                            
                            val artist = longByline.split("•").firstOrNull()?.trim() ?: "Unknown Artist"
                            val album = if (longByline.contains("•")) longByline.split("•").lastOrNull()?.trim() ?: "" else ""
                            
                            val lengthText = jsonParser.getRunText(item.optJSONObject("lengthText")) ?: ""
                            val duration = jsonParser.parseDurationText(lengthText)
                            
                            val thumbnail = jsonParser.extractThumbnail(item)
                            val setVideoId = item.optString("setVideoId")

                            Song.fromYouTube(
                                videoId = videoId,
                                title = title,
                                artist = artist,
                                album = album,
                                duration = duration,
                                thumbnailUrl = thumbnail,
                                setVideoId = setVideoId,
                                isMembersOnly = false
                            )?.let { songs.add(it) }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return songs.distinctBy { it.id }
    }
}
