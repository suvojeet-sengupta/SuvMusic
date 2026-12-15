package com.suvojeet.suvmusic.util

import com.suvojeet.suvmusic.core.model.Song
import java.util.Locale
import java.util.concurrent.TimeUnit

object TimeUtil {

    /**
     * Formats duration in milliseconds to a verbose string like "3hrs 21min 32sec".
     */
    fun formatDurationVerbose(durationMillis: Long): String {
        val hours = TimeUnit.MILLISECONDS.toHours(durationMillis)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(durationMillis) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(durationMillis) % 60

        val sb = StringBuilder()
        if (hours > 0) {
            sb.append("${hours}hrs ")
        }
        if (minutes > 0 || hours > 0) {
            sb.append("${minutes}min ")
        }
        sb.append("${seconds}sec")

        return sb.toString().trim()
    }

    /**
     * Formats duration in milliseconds to "mm:ss" or "hh:mm:ss" (zero-padded).
     */
    fun formatTime(millis: Long): String {
        val hours = TimeUnit.MILLISECONDS.toHours(millis)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(millis) % 60

        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Formats a playback position/duration as "m:ss", widening to "h:mm:ss" past an hour.
     * Unlike [formatTime] the leading unit is not zero-padded.
     */
    fun formatPosition(millis: Long): String {
        val safe = millis.coerceAtLeast(0L)
        val hours = TimeUnit.MILLISECONDS.toHours(safe)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(safe) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(safe) % 60

        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    /**
     * Calculates total duration of songs and returns a formatted string with count.
     * Example: "48 songs • 3hrs 21min 32sec"
     */
    fun formatSongCountAndDuration(songs: List<Song>): String {
        val count = songs.size
        if (count == 0) return "0 songs"
        
        val totalDuration = songs.fold(0L) { acc, song -> acc + song.duration }
        if (totalDuration <= 0L) return songCount(count)
        return "${songCount(count)} • ${formatTotalLength(totalDuration)}"
    }

    /** "1 song", "12 songs". */
    fun songCount(count: Int): String = if (count == 1) "1 song" else "$count songs"

    /**
     * Length of a whole collection, the way music apps print it: "2 hr 54 min",
     * "38 min", and seconds only when it is under a minute.
     */
    fun formatTotalLength(durationMillis: Long): String {
        val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(durationMillis)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "$hours hr $minutes min"
            hours > 0 -> "$hours hr"
            minutes > 0 -> "$minutes min"
            else -> "${TimeUnit.MILLISECONDS.toSeconds(durationMillis)} sec"
        }
    }
}
