package com.suvojeet.suvmusic.data.repository.youtube.library

import java.util.Calendar
import java.util.Locale

/**
 * Turns a YouTube Music history section header ("Today", "Yesterday", "Last week",
 * "Monday", "December 2025", …) into an approximate play time.
 *
 * YouTube doesn't expose when each song was played, only which section it sits in, so
 * imported songs get a time inside that section. Unknown headers land well in the past
 * rather than "now", so they can never pose as today's listening.
 */
internal object HistoryDates {

    private const val HOUR = 60L * 60 * 1000

    fun estimate(label: String?, now: Long): Long {
        val l = label?.trim()?.lowercase(Locale.ENGLISH).orEmpty()
        fun dayStart(daysAgo: Int): Long = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -daysAgo)
        }.timeInMillis

        return when (l) {
            "today" -> now - 60_000L
            "yesterday" -> dayStart(1) + 18 * HOUR
            "this week" -> dayStart(3) + 12 * HOUR
            "last week" -> dayStart(10) + 12 * HOUR
            "this month", "earlier this month" -> dayStart(20) + 12 * HOUR
            "last month" -> dayStart(45) + 12 * HOUR
            else -> weekday(l, now, ::dayStart) ?: month(l, now) ?: (dayStart(60) + 12 * HOUR)
        }
    }

    private val WEEKDAYS = listOf("sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday")
    private val MONTHS = listOf(
        "january", "february", "march", "april", "may", "june",
        "july", "august", "september", "october", "november", "december"
    )

    /** "Monday" → the most recent Monday at least two days back (today/yesterday have their own headers). */
    private fun weekday(l: String, now: Long, dayStart: (Int) -> Long): Long? {
        val target = WEEKDAYS.indexOf(l).takeIf { it >= 0 } ?: return null
        val today = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_WEEK) - 1
        var back = (today - target + 7) % 7
        if (back < 2) back += 7
        return dayStart(back) + 12 * HOUR
    }

    /** "December 2025" / "December" → the 15th of that month, never in the future. */
    private fun month(l: String, now: Long): Long? {
        val parts = l.split(' ', ',').filter { it.isNotBlank() }
        val m = parts.firstNotNullOfOrNull { p -> MONTHS.indexOfFirst { it.startsWith(p.take(3)) && p.length >= 3 }.takeIf { it >= 0 } }
            ?: return null
        val year = parts.firstNotNullOfOrNull { it.toIntOrNull()?.takeIf { y -> y in 2000..2100 } }
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            if (year != null) set(Calendar.YEAR, year)
            set(Calendar.MONTH, m); set(Calendar.DAY_OF_MONTH, 15)
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis > now) {
            if (year == null) cal.add(Calendar.YEAR, -1) else cal.timeInMillis = now - 60_000L
        }
        return cal.timeInMillis
    }
}
