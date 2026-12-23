package com.suvojeet.suvmusic.recap

data class RecapReport(
    val year: Int,
    val generatedAt: Long,
    val totalMinutes: Long,
    val totalPlays: Int,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    /** Null when the per-day log does not reach back far enough to be trusted. */
    val daysListened: Int?,
    val longestStreak: Int?,
    val biggestDay: RecapDay?,
    /** Minutes per month, January first; null when day data is incomplete. */
    val monthlyMinutes: List<Long>?,
    val peakHour: Int?,
    /** Share of listening per hour of day (24 entries, sums to 1). */
    val hourlyShare: List<Float>,
    val topSongs: List<RecapSong>,
    val topArtists: List<RecapArtist>,
    val topAlbum: RecapAlbum?,
    val topGenres: List<RecapGenre>,
    val newSongs: Int,
    val newArtists: Int,
    val discoveryShare: Float,
    val firstSong: RecapSong?,
    /** True when [firstSong] is the first new song of the year rather than the first play. */
    val firstSongIsDiscovery: Boolean,
    val oldFavourite: RecapSong?,
    val mostSkipped: RecapSong?,
    val likedSongs: Int,
    val playlistsAdded: Int,
    val topArtistShare: Float,
    val personality: RecapPersonality,
    /** True when part of the year predates per-play tracking and counts were estimated. */
    val isEstimated: Boolean,
    /** Skipped plays as a share of all plays. */
    val skipRate: Float = 0f
) {
    val hasData: Boolean get() = totalPlays > 0 && topSongs.isNotEmpty()
    val topMonth: Int? get() = monthlyMinutes?.withIndex()?.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.index

    companion object {
        fun empty(year: Int) = RecapReport(
            year = year,
            generatedAt = System.currentTimeMillis(),
            totalMinutes = 0,
            totalPlays = 0,
            uniqueSongs = 0,
            uniqueArtists = 0,
            daysListened = null,
            longestStreak = null,
            biggestDay = null,
            monthlyMinutes = null,
            peakHour = null,
            hourlyShare = List(24) { 0f },
            topSongs = emptyList(),
            topArtists = emptyList(),
            topAlbum = null,
            topGenres = emptyList(),
            newSongs = 0,
            newArtists = 0,
            discoveryShare = 0f,
            firstSong = null,
            firstSongIsDiscovery = false,
            oldFavourite = null,
            mostSkipped = null,
            likedSongs = 0,
            playlistsAdded = 0,
            topArtistShare = 0f,
            personality = RecapPersonality.CURATOR,
            isEstimated = false
        )
    }
}

data class RecapSong(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val plays: Int,
    val minutes: Long,
    val skips: Int = 0,
    val firstHeardYear: Int?,
    val source: String = "YOUTUBE",
    val localUri: String? = null
)

data class RecapArtist(
    val name: String,
    val plays: Int,
    val minutes: Long,
    val imageUrl: String?,
    val topSongTitle: String
)

data class RecapAlbum(
    val title: String,
    val artist: String,
    val plays: Int,
    val thumbnailUrl: String?
)

data class RecapGenre(val name: String, val share: Float)

data class RecapDay(val month: Int, val day: Int, val minutes: Long)

enum class RecapPersonality(val title: String, val tagline: String) {
    DEVOTEE("The Devotee", "One artist soundtracked your whole year."),
    EXPLORER("The Explorer", "Always chasing the next new sound."),
    REPLAYER("The Replayer", "When you love a song, you really love it."),
    NIGHT_OWL("The Night Owl", "Your best listening happened after dark."),
    EARLY_RISER("The Early Riser", "Your mornings came with a soundtrack."),
    GENRE_HOPPER("The Genre Hopper", "No single genre could hold you."),
    CURATOR("The Curator", "A carefully balanced mix, all year long.")
}
