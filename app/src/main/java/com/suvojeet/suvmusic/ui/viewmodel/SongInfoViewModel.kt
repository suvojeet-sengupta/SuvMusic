package com.suvojeet.suvmusic.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvojeet.suvmusic.core.model.ArtistCreditInfo
import com.suvojeet.suvmusic.core.model.RemoteAudioMetadata
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.data.repository.RemoteAudioRepository
import com.suvojeet.suvmusic.data.repository.YouTubeRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for fetching artist credits with thumbnails from YouTube Music or RemoteAudio
 */
class SongInfoViewModel @Inject constructor(
    private val youTubeRepository: YouTubeRepository,
    private val remoteAudioRepository: RemoteAudioRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    
    private val _artistCredits = MutableStateFlow<List<ArtistCreditInfo>>(emptyList())
    val artistCredits: StateFlow<List<ArtistCreditInfo>> = _artistCredits.asStateFlow()
    
    private val _releaseDate = MutableStateFlow<String?>(null)
    val releaseDate: StateFlow<String?> = _releaseDate.asStateFlow()

    private val _remoteAudioMetadata = MutableStateFlow<RemoteAudioMetadata?>(null)
    val remoteAudioMetadata: StateFlow<RemoteAudioMetadata?> = _remoteAudioMetadata.asStateFlow()
    
    private val _matchedRemoteId = MutableStateFlow<String?>(null)
    val matchedRemoteId: StateFlow<String?> = _matchedRemoteId.asStateFlow()

    /** True when credits/release came from the same recording found on HQ Audio. */
    private val _detailsFromHq = MutableStateFlow(false)
    val detailsFromHq: StateFlow<Boolean> = _detailsFromHq.asStateFlow()

    /** The YouTube video of an HQ song, when one matches confidently. */
    private val _youTubeMatch = MutableStateFlow<YouTubeMatch?>(null)
    val youTubeMatch: StateFlow<YouTubeMatch?> = _youTubeMatch.asStateFlow()

    data class YouTubeMatch(val videoId: String, val title: String, val views: String?)

    private var lastArtistString: String? = null
    private var lastSongId: String? = null
    // Set once the song's own metadata supplied real credits (with artist ids). The
    // name-based artist search runs in parallel and must never overwrite those.
    @Volatile private var hasDetailedCredits = false
    
    fun getMatchedRemoteId(songId: String): String? {
        return sessionManager.getMatchedRemoteSongId(songId)
    }

    fun fetchSongDetails(
        songId: String,
        source: SongSource,
        originalSource: SongSource? = null,
        shown: Song? = null
    ) {
        if (songId == lastSongId) return
        lastSongId = songId
        _releaseDate.value = null
        _remoteAudioMetadata.value = null
        _detailsFromHq.value = false
        _youTubeMatch.value = null
        hasDetailedCredits = false
        _matchedRemoteId.value = sessionManager.getMatchedRemoteSongId(songId)
        
        viewModelScope.launch {
            try {
                // Bug Fix #3: Handle DOWNLOADED source by checking originalSource for details
                val effectiveSource = if (source == SongSource.DOWNLOADED && originalSource != null) {
                    originalSource
                } else {
                    source
                }

                val matchedRemoteId = sessionManager.getMatchedRemoteSongId(songId)
                val (fetchId, fetchSource) = if (matchedRemoteId != null) {
                    Pair(matchedRemoteId, SongSource.REMOTE)
                } else {
                    Pair(songId, effectiveSource)
                }

                val song = if (fetchSource == SongSource.YOUTUBE) {
                    youTubeRepository.getSongDetails(fetchId)
                } else if (fetchSource == SongSource.REMOTE) {
                    remoteAudioRepository.getSongDetails(fetchId)
                } else {
                    null
                }
                
                if (song != null) {
                    val date = song.releaseDate
                    if (date.isNullOrBlank()) {
                        _releaseDate.value = song.remoteAudioMetadata?.year?.takeIf { it.isNotBlank() }
                    } else {
                        _releaseDate.value = if (date.contains("T")) {
                            formatDateString(date)
                        } else {
                            date
                        }
                    }
                    
                    val metadata = song.remoteAudioMetadata
                    if (metadata != null) {
                        _remoteAudioMetadata.value = metadata
                        val credits = metadata.artists.filter { it.name.isNotBlank() }
                        if (credits.isNotEmpty()) {
                            hasDetailedCredits = true
                            _artistCredits.value = credits
                        }
                    }
                }

                // Fill in what this source lacks from the other one.
                val target = shown ?: song ?: return@launch
                val isYouTube = effectiveSource == SongSource.YOUTUBE || effectiveSource == SongSource.YOUTUBE_MUSIC
                when {
                    isYouTube && matchedRemoteId != null -> _detailsFromHq.value = song?.remoteAudioMetadata != null
                    isYouTube -> mergeFromHq(target)
                    effectiveSource == SongSource.REMOTE -> findYouTubeVideo(target)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * YouTube has no credits, label or exact release date. When HQ Audio holds the same
     * recording (judged by [com.suvojeet.suvmusic.player.HqSongMatcher], the matcher
     * playback uses), its catalogue entry fills those in.
     */
    private suspend fun mergeFromHq(song: Song) {
        val title = song.title.replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ").replace(Regex("\\s+"), " ").trim()
        val artist = song.artist.split(",", "&", " feat", " ft.").firstOrNull()?.replace(Regex("(?i)-\\s*topic"), "")?.trim().orEmpty()
        val candidates = remoteAudioRepository.search("$title $artist".trim())
        val match = com.suvojeet.suvmusic.player.HqSongMatcher.pickBest(song, candidates) ?: return
        val details = remoteAudioRepository.getSongDetails(match.id) ?: return
        val metadata = details.remoteAudioMetadata ?: return
        _remoteAudioMetadata.value = metadata
        if (_releaseDate.value == null) {
            _releaseDate.value = details.releaseDate?.takeIf { it.isNotBlank() } ?: metadata.year
        }
        val credits = metadata.artists.filter { it.name.isNotBlank() }
        if (credits.isNotEmpty()) {
            hasDetailedCredits = true
            _artistCredits.value = credits
        }
        _detailsFromHq.value = true
    }

    /** HQ songs have no view count; the matching YouTube video supplies it. */
    private suspend fun findYouTubeVideo(song: Song) {
        val candidates = youTubeRepository.search("${song.title} ${song.artist}".trim(), YouTubeRepository.FILTER_VIDEOS)
        val video = com.suvojeet.suvmusic.player.VideoMatcher.pickBest(song, candidates) ?: return
        val views = listOfNotNull(video.album, video.artist)
            .flatMap { it.split("•", "·") }
            .map { it.trim() }
            .firstOrNull { Regex("""(?i)^[\d.,]+\s*[KMB]?\s+views?$""").matches(it) }
        _youTubeMatch.value = YouTubeMatch(video.id, video.title, views)
    }
    
    private fun formatDateString(isoDate: String): String {
        return try {
            // ISO8601 is yyyy-MM-ddTHH:mm:ss
            val parts = isoDate.split("T")[0].split("-")
            if (parts.size >= 3) {
                val year = parts[0]
                val month = parts[1]
                val day = parts[2]
                
                val monthName = when (month) {
                    "01" -> "Jan"
                    "02" -> "Feb"
                    "03" -> "Mar"
                    "04" -> "Apr"
                    "05" -> "May"
                    "06" -> "Jun"
                    "07" -> "Jul"
                    "08" -> "Aug"
                    "09" -> "Sep"
                    "10" -> "Oct"
                    "11" -> "Nov"
                    "12" -> "Dec"
                    else -> month
                }
                
                "$monthName $day, $year"
            } else {
                isoDate
            }
        } catch (e: Exception) {
            isoDate
        }
    }
    
    fun fetchArtistCredits(artistString: String, source: SongSource) {
        // Bug Fix #2: Avoid flicker by checking if the artist string has actually changed
        if (artistString == lastArtistString && _artistCredits.value.isNotEmpty()) return
        lastArtistString = artistString
        
        viewModelScope.launch {
            val artistNames = parseArtistNames(artistString)
            
            // Set initial state with placeholders ONLY if we don't have existing credits
            if (_artistCredits.value.isEmpty()) {
                _artistCredits.value = artistNames.map { name ->
                    ArtistCreditInfo(
                        name = name,
                        role = "Vocals",
                        thumbnailUrl = null,
                        artistId = null
                    )
                }
            }
            
            // Bug Fix #1: Parallel metadata fetching using async/awaitAll
            val updatedCredits = artistNames.map { name ->
                async {
                    try {
                        val searchResults = if (source == SongSource.REMOTE) {
                            remoteAudioRepository.searchArtists(name)
                        } else {
                            youTubeRepository.searchArtists(name)
                        }
                        
                        // A blank result name would "contain" every query, so only
                        // named results take part in matching.
                        val matchingArtist = searchResults.firstOrNull {
                            it.name.isNotBlank() && (
                                it.name.contains(name, ignoreCase = true) ||
                                    name.contains(it.name, ignoreCase = true)
                                )
                        } ?: searchResults.firstOrNull()
                        
                        ArtistCreditInfo(
                            name = name,
                            role = "Vocals",
                            thumbnailUrl = matchingArtist?.thumbnailUrl,
                            artistId = matchingArtist?.id
                        )
                    } catch (e: Exception) {
                        ArtistCreditInfo(
                            name = name,
                            role = "Vocals",
                            thumbnailUrl = null,
                            artistId = null
                        )
                    }
                }
            }.awaitAll()

            if (!hasDetailedCredits) _artistCredits.value = updatedCredits
        }
    }
    
    private fun parseArtistNames(artistString: String): List<String> {
        if (artistString.isBlank()) return emptyList()
        val separatorRegex = Regex("[,&]|\\b(feat\\.?|ft\\.?|with|x)\\b", RegexOption.IGNORE_CASE)
        return artistString.split(separatorRegex)
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }
}
