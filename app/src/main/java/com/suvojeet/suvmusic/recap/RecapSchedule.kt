package com.suvojeet.suvmusic.recap

import java.util.Calendar

/** The Recap for a year unlocks on 3 December and stays featured until the end of January. */
object RecapSchedule {

    const val REVEAL_MONTH = Calendar.DECEMBER
    const val REVEAL_DAY = 3

    fun revealTime(year: Int): Long = Calendar.getInstance().apply {
        clear()
        set(year, REVEAL_MONTH, REVEAL_DAY, 0, 0, 0)
    }.timeInMillis

    fun yearStart(year: Int): Long = Calendar.getInstance().apply {
        clear()
        set(year, Calendar.JANUARY, 1, 0, 0, 0)
    }.timeInMillis

    fun yearEnd(year: Int): Long = yearStart(year + 1)

    /** Latest year whose Recap is unlocked at [now]. */
    fun availableYear(now: Long = System.currentTimeMillis()): Int {
        val year = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.YEAR)
        return if (now >= revealTime(year)) year else year - 1
    }

    /** True from 3 December through 31 January, when the Recap is promoted on Home. */
    fun isRevealSeason(now: Long = System.currentTimeMillis()): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val year = cal.get(Calendar.YEAR)
        return when (cal.get(Calendar.MONTH)) {
            Calendar.DECEMBER -> now >= revealTime(year)
            Calendar.JANUARY -> true
            else -> false
        }
    }
}
