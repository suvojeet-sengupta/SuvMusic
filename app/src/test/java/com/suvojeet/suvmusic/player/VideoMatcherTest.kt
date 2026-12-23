package com.suvojeet.suvmusic.player

import com.suvojeet.suvmusic.core.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Candidate lists mimic what a YouTube "Videos" search returns for a song: the official
 * video mixed with lyric edits, covers, slowed re-uploads and other songs. Ids are made up.
 */
class VideoMatcherTest {

    private fun song(id: String, title: String, artist: String, seconds: Int, album: String = "", isVideo: Boolean = false): Song =
        Song.fromYouTube(
            videoId = id,
            title = title,
            artist = artist,
            album = album,
            duration = seconds * 1000L,
            thumbnailUrl = null,
            isVideo = isVideo
        )!!

    private fun video(id: String, title: String, channel: String, seconds: Int) =
        song(id, title, channel, seconds, isVideo = true)

    @Test
    fun `prefers the official video over lyric, cover, slowed and remix uploads`() {
        val target = song("atv1", "Kesariya (From \"Brahmastra\")", "Arijit Singh", 268, album = "Brahmastra")
        val candidates = listOf(
            video("lyric", "Kesariya - Brahmastra | Lyrical | Arijit Singh", "Sony Music India", 268),
            video("cover", "Kesariya Song Cover by Someone | Arijit Singh", "Someone", 250),
            video("slowed", "Kesariya (Slowed + Reverb) | Arijit Singh", "Lofi Zone", 310),
            video("remix", "Kesariya Remix | DJ Somebody | Arijit Singh", "DJ Somebody", 230),
            video("omv", "Full Video: Kesariya | Brahmastra | Ranbir Kapoor | Alia Bhatt | Pritam | Arijit Singh", "Sony Music India", 280)
        )
        assertEquals("omv", VideoMatcher.pickBest(target, candidates)?.id)
    }

    @Test
    fun `falls back to a lyric video when that is the only real match`() {
        val target = song("atv1", "Kesariya (From \"Brahmastra\")", "Arijit Singh", 268)
        val candidates = listOf(
            video("cover", "Kesariya Cover | Arijit Singh", "Someone", 250),
            video("lyric", "Kesariya - Brahmastra | Lyrical | Arijit Singh", "Sony Music India", 268)
        )
        assertEquals("lyric", VideoMatcher.pickBest(target, candidates)?.id)
    }

    @Test
    fun `returns nothing rather than a different song`() {
        val target = song("atv2", "Tum Tak", "Javed Ali, Pooja Vaidyanath & Keerthi Sagathia", 300)
        val candidates = listOf(
            video("other", "Tum Hi Ho - Aashiqui 2 | Official Video | Arijit Singh", "T-Series", 262)
        )
        assertNull(VideoMatcher.pickBest(target, candidates))
    }

    @Test
    fun `keeps the female version for a female track`() {
        val target = song("atv3", "Ishq de Fanniyar - Female", "Jyotica Tangri, Shaarib Toshi, Kumaar", 240)
        val candidates = listOf(
            video("male", "Ishq De Fanniyar (Male Version) Official Video", "Zee Music Company", 245),
            video("female", "Ishq De Fanniyar Female Version | Jyotica Tangri", "Zee Music Company", 242)
        )
        assertEquals("female", VideoMatcher.pickBest(target, candidates)?.id)
    }

    @Test
    fun `rejects a dub in another language`() {
        val target = song("atv4", "Aaya Sher (From \"The Paradise\") (Telugu)", "Kasarla Shyam, Anirudh Ravichander", 220)
        val hindi = video("hindi", "Aaya Sher (Hindi) Full Video | Anirudh Ravichander", "Saregama", 220)
        val telugu = video("telugu", "Aaya Sher (Telugu) Full Video | Anirudh Ravichander", "Saregama", 221)
        assertNull(VideoMatcher.pickBest(target, listOf(hindi)))
        assertEquals("telugu", VideoMatcher.pickBest(target, listOf(hindi, telugu))?.id)
    }

    @Test
    fun `a remix track accepts its own remix video`() {
        val target = song("atv5", "Mujhe Rang De - Trap Mix", "DJ Harshit Shah", 200)
        val candidates = listOf(
            video("trap", "Mujhe Rang De Trap Mix | DJ Harshit Shah | Official Video", "DJ Harshit Shah", 202)
        )
        assertEquals("trap", VideoMatcher.pickBest(target, candidates)?.id)
    }

    @Test
    fun `rejects loops and far-off durations`() {
        val target = song("atv6", "Sajni", "Arijit Singh", 170)
        val candidates = listOf(
            video("loop", "Sajni 1 Hour | Arijit Singh", "Loops", 3600),
            video("long", "Sajni | Arijit Singh | Official Video", "Someone", 170 + 400)
        )
        assertTrue(VideoMatcher.rank(target, candidates).isEmpty())
    }
}
