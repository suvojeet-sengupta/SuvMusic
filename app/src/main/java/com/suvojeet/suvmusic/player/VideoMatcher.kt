package com.suvojeet.suvmusic.player

import com.suvojeet.suvmusic.core.model.Song
import kotlin.math.abs

/**
 * Picks the music video that belongs to a song out of a YouTube video search.
 *
 * Used only when YouTube Music has no linked counterpart for the track (see
 * YouTubeRepository.getBestVideoId). Taking the first search hit used to land on lyric
 * edits, covers, reaction videos, slowed/8D re-uploads or a different song altogether;
 * this scores every candidate on title, artist, duration and what kind of upload it is,
 * and returns nothing when no candidate is convincing — playing the song's own track
 * is better than playing the wrong video.
 */
internal object VideoMatcher {

    /** Minimum score for a candidate to be accepted. */
    const val ACCEPT_SCORE = 0.55

    /** Share of the song's title words that must appear in the video title. */
    private const val TITLE_RECALL_FLOOR = 0.75

    /** Music videos often carry intros/outros; beyond this they're a different cut. */
    private const val MAX_DURATION_DIFF_MS = 150_000L

    data class Verdict(val song: Song, val score: Double, val reason: String)

    fun pickBest(target: Song, candidates: List<Song>): Song? =
        rank(target, candidates).firstOrNull()?.song

    fun rank(target: Song, candidates: List<Song>): List<Verdict> {
        val t = Target.of(target)
        if (t.titleTokens.isEmpty()) return emptyList()
        return candidates
            .distinctBy { it.id }
            .mapNotNull { evaluate(t, it) }
            .filter { it.score >= ACCEPT_SCORE }
            .sortedByDescending { it.score }
    }

    // ── Target ──────────────────────────────────────────────────────────────────────

    private class Target(
        val titleTokens: Set<String>,
        val allTitleTokens: Set<String>,
        val artistNames: List<Set<String>>,
        val artistCompact: List<String>,
        val durationMs: Long
    ) {
        val artistKnown get() = artistNames.isNotEmpty()

        companion object {
            fun of(song: Song): Target {
                // Main title only: drop "(From …)", "| movie | cast", "- Female" etc.
                val stripped = song.title.replace(BRACKETED, " ")
                val core = stripped.substringBefore(" | ").substringBefore(" - ")
                    .ifBlank { stripped }
                val names = splitArtists(song.artist)
                    .filterNot { looksLikeLabel(it) }
                    .map { tokens(it) - GENERIC_ARTIST_WORDS }
                    .filter { it.isNotEmpty() }
                return Target(
                    titleTokens = tokens(core) - TITLE_NOISE,
                    // Tags like "female", "trap mix", "(Telugu)", "DJ …" sit in brackets,
                    // the album or the artist, so compare tags against all of them.
                    allTitleTokens = tokens("${song.title} ${song.album} ${song.artist}"),
                    artistNames = names,
                    artistCompact = names.map { it.sorted().joinToString("") },
                    durationMs = song.duration
                )
            }
        }
    }

    // ── Scoring ─────────────────────────────────────────────────────────────────────

    private fun evaluate(t: Target, c: Song): Verdict? {
        val cTitleTokens = tokens(c.title)
        val channelTokens = tokens(c.artist)

        // A different recording or a non-music upload: reject unless the song itself
        // is that kind of recording (a remix stays a remix, a live song stays live).
        val extraHard = tagsOf(cTitleTokens, HARD_TAGS) - tagsOf(t.allTitleTokens, HARD_TAGS)
        if (extraHard.isNotEmpty()) return null
        if (NON_MUSIC_PHRASES.any { c.title.contains(it, ignoreCase = true) }) return null

        // A dub or regional version of the song is a different video.
        val tLang = tagsOf(t.allTitleTokens, LANGUAGE_TAGS)
        val cLang = tagsOf(cTitleTokens, LANGUAGE_TAGS)
        if (tLang.isNotEmpty() && cLang.isNotEmpty() && (tLang intersect cLang).isEmpty()) return null

        val recall = fuzzyRecall(t.titleTokens, cTitleTokens)
        val floor = if (t.titleTokens.size <= 2) 1.0 else TITLE_RECALL_FLOOR
        if (recall < floor - 1e-9) return null

        var score = 0.5 * recall
        val why = StringBuilder("title=${fmt(recall)}")

        // Artist named in the title or as the uploading channel.
        val haystack = cTitleTokens + channelTokens
        val artistHit = t.artistNames.any { name -> fuzzyRecall(name, haystack) >= 0.99 }
        val channelCompact = (channelTokens - CHANNEL_NOISE).sorted().joinToString("")
        val channelIsArtist = channelCompact.isNotEmpty() && t.artistCompact.any { it == channelCompact }
        val isVevo = c.artist.contains("vevo", ignoreCase = true)
        when {
            artistHit -> { score += 0.25; why.append(" artist") }
            t.artistKnown -> { score -= 0.15; why.append(" no-artist") }
        }
        if (channelIsArtist || isVevo) { score += 0.1; why.append(" official-channel") }

        // Prefer an actual music video over the static-image or lyric uploads.
        if (OFFICIAL_VIDEO_PHRASES.any { c.title.contains(it, ignoreCase = true) }) {
            score += 0.15; why.append(" official-video")
        }
        if ("audio" in cTitleTokens && "video" !in cTitleTokens && "audio" !in t.allTitleTokens) {
            score -= 0.15; why.append(" audio-only")
        }
        if (cTitleTokens.any { it in LYRIC_WORDS } && t.allTitleTokens.none { it in LYRIC_WORDS }) {
            score -= 0.1; why.append(" lyric")
        }
        if ("visualizer" in cTitleTokens || "visualiser" in cTitleTokens) {
            score -= 0.1; why.append(" visualizer")
        }
        val softMismatch = tagsOf(cTitleTokens, SOFT_TAGS) xor tagsOf(t.allTitleTokens, SOFT_TAGS)
        if (softMismatch.isNotEmpty()) {
            score -= 0.2; why.append(" soft-tag=${softMismatch.joinToString(",")}")
        }
        if (cLang.isNotEmpty() && tLang.isEmpty()) {
            score -= 0.1; why.append(" lang=${cLang.joinToString(",")}")
        }

        if (t.durationMs > 0 && c.duration > 0) {
            val diff = abs(t.durationMs - c.duration)
            when {
                diff > MAX_DURATION_DIFF_MS -> return null
                diff <= 10_000L -> { score += 0.1; why.append(" dur~") }
                diff > 60_000L -> { score -= 0.15; why.append(" dur-far") }
            }
        }

        return Verdict(c, score, "${fmt(score)} [$why]")
    }

    // ── Helpers ─────────────────────────────────────────────────────────────────────

    private infix fun Set<String>.xor(other: Set<String>): Set<String> = (this - other) + (other - this)

    private fun tagsOf(tokens: Set<String>, table: Map<String, String>): Set<String> =
        tokens.mapNotNull { table[it] }.toSet()

    /** Share of [needles] found (fuzzily, one-to-one) in [haystack]. */
    private fun fuzzyRecall(needles: Set<String>, haystack: Set<String>): Double {
        if (needles.isEmpty()) return 0.0
        val used = HashSet<String>()
        var total = 0.0
        for (n in needles) {
            var best = 0.0
            var bestToken: String? = null
            for (h in haystack) {
                if (h in used) continue
                val sim = HqSongMatcher.tokenSimilarity(n, h)
                if (sim > best) { best = sim; bestToken = h }
                if (best == 1.0) break
            }
            if (bestToken != null) { used += bestToken; total += best }
        }
        return total / needles.size
    }

    internal fun tokens(s: String): Set<String> =
        s.lowercase()
            .replace(NON_WORD, " ")
            .split(WHITESPACE)
            .filter { it.isNotBlank() && (it.length > 1 || it.any(Char::isDigit)) }
            .toSet()

    private fun splitArtists(raw: String): List<String> =
        raw.replace(Regex("(?i)\\s*-\\s*topic$"), "")
            .split(ARTIST_SEPARATORS)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    private fun looksLikeLabel(name: String): Boolean =
        tokens(name).any { it in LABEL_WORDS }

    private fun fmt(d: Double) = ((d * 100).toInt() / 100.0).toString()

    // ── Vocabulary ──────────────────────────────────────────────────────────────────

    private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
    private val WHITESPACE = Regex("\\s+")
    private val BRACKETED = Regex("[(\\[{][^)\\]}]*[)\\]}]")
    private val ARTIST_SEPARATORS = Regex("(?i)\\s*(?:,|&|\\+|/|\\bx\\b|\\band\\b|\\bfeat\\.?|\\bft\\.?|\\bwith\\b)\\s*")

    private val TITLE_NOISE = setOf(
        "official", "video", "music", "audio", "lyrics", "lyric", "lyrical", "full", "song",
        "hd", "4k", "mv", "feat", "ft", "the", "remastered", "version", "from"
    )

    private val GENERIC_ARTIST_WORDS = setOf("feat", "ft", "featuring", "topic", "official", "vevo", "the")

    private val CHANNEL_NOISE = setOf("vevo", "official", "music", "topic", "tv", "channel")

    private val LABEL_WORDS = setOf(
        "records", "films", "entertainment", "series", "company", "productions", "studios",
        "digital", "media", "network", "pictures", "label", "cassettes", "saregama", "tips",
        "zee", "sony", "universal", "warner", "eros", "venus", "shemaroo", "yrf", "various", "artists"
    )

    private val OFFICIAL_VIDEO_PHRASES = listOf(
        "official video", "official music video", "music video", "video song", "full video",
        "official mv", "(mv)", "[mv]"
    )

    private val LYRIC_WORDS = setOf("lyric", "lyrics", "lyrical")

    /** A candidate carrying one of these (and the song not) is a different recording. */
    private val HARD_TAGS: Map<String, String> = mapOf(
        "remix" to "remix", "remixed" to "remix", "dj" to "remix", "mix" to "remix",
        "jhankar" to "remix", "trap" to "remix", "edm" to "remix", "bass" to "remix",
        "lofi" to "lofi", "slowed" to "slowed", "reverb" to "slowed", "sped" to "sped",
        "nightcore" to "sped", "8d" to "8d", "16d" to "8d",
        "instrumental" to "instrumental", "karaoke" to "instrumental", "bgm" to "instrumental",
        "ringtone" to "instrumental",
        "cover" to "cover", "covered" to "cover", "reaction" to "reaction", "reacts" to "reaction",
        "react" to "reaction", "reacting" to "reaction",
        "unplugged" to "unplugged", "acoustic" to "unplugged",
        "mashup" to "mashup", "medley" to "mashup", "jukebox" to "mashup", "nonstop" to "mashup",
        "live" to "live", "concert" to "live",
        "tutorial" to "tutorial", "lesson" to "tutorial", "chords" to "tutorial", "tabs" to "tutorial",
        "shorts" to "shorts", "status" to "shorts", "teaser" to "teaser", "trailer" to "teaser",
        "promo" to "teaser", "parody" to "parody", "spoof" to "parody", "loop" to "loop",
        "hour" to "loop", "hours" to "loop", "extended" to "extended"
    )

    /** Mismatch is penalised but not fatal — catalogues use these inconsistently. */
    private val SOFT_TAGS: Map<String, String> = mapOf(
        "female" to "female", "male" to "male", "reprise" to "reprise", "sad" to "sad",
        "duet" to "duet", "solo" to "solo", "revisited" to "reprise"
    )

    private val LANGUAGE_TAGS: Map<String, String> = mapOf(
        "hindi" to "hindi", "tamil" to "tamil", "telugu" to "telugu", "kannada" to "kannada",
        "malayalam" to "malayalam", "bengali" to "bengali", "bangla" to "bengali",
        "marathi" to "marathi", "punjabi" to "punjabi", "gujarati" to "gujarati",
        "english" to "english", "spanish" to "spanish", "korean" to "korean", "japanese" to "japanese"
    )

    private val NON_MUSIC_PHRASES = listOf(
        "behind the scenes", "making of", "the making", "interview", "dance practice",
        "dance cover", "how to play", "how to sing", "fan made", "fanmade", "whatsapp"
    )
}
