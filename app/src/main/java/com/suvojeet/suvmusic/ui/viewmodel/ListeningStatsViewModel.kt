package com.suvojeet.suvmusic.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvojeet.suvmusic.data.repository.ListeningHistoryRepository
import com.suvojeet.suvmusic.recap.RecapGenerator
import com.suvojeet.suvmusic.recap.RecapReport
import com.suvojeet.suvmusic.recap.RecapSchedule
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

enum class StatsPeriod(val label: String, val comparisonLabel: String?) {
    WEEK("7 days", "the 7 days before"),
    MONTH("30 days", "the 30 days before"),
    YEAR("This year", "this point last year"),
    ALL("All time", null)
}

/** One bar of the activity chart; [minutes] is null when nothing was being recorded yet. */
data class ActivityBar(
    val label: String,
    val minutes: Long?,
    val isCurrent: Boolean
)

data class ListeningStatsUiState(
    val isLoading: Boolean = true,
    val period: StatsPeriod = StatsPeriod.MONTH,
    val report: RecapReport? = null,
    /** Minutes in the previous window of the same length; null when there is nothing to compare. */
    val previousMinutes: Long? = null,
    val bars: List<ActivityBar> = emptyList(),
    val barsAreMonths: Boolean = false,
    val daysInPeriod: Int = 0,
    val daysListened: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val busiestDayLabel: String? = null,
    val busiestDayMinutes: Long = 0L,
    val recapYear: Int = RecapSchedule.availableYear()
) {
    val hasData: Boolean get() = report?.hasData == true

    val changePercent: Int?
        get() {
            val prev = previousMinutes ?: return null
            val now = report?.totalMinutes ?: return null
            if (prev <= 0L) return null
            return (((now - prev) * 100) / prev).toInt()
        }
}

class ListeningStatsViewModel(
    private val recapGenerator: RecapGenerator,
    private val listeningHistoryRepository: ListeningHistoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ListeningStatsUiState())
    val uiState: StateFlow<ListeningStatsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        load(StatsPeriod.MONTH)
    }

    fun selectPeriod(period: StatsPeriod) {
        if (period == _uiState.value.period && _uiState.value.report != null) return
        load(period)
    }

    fun refresh() = load(_uiState.value.period)

    private fun load(period: StatsPeriod) {
        loadJob?.cancel()
        _uiState.update { it.copy(period = period, isLoading = true) }
        loadJob = viewModelScope.launch {
            val now = System.currentTimeMillis()
            val year = Calendar.getInstance().get(Calendar.YEAR)
            val (start, end) = window(period, now)
            val report = runCatching { recapGenerator.generateWindow(year, start, end) }.getOrNull()
            val previous = previousWindow(period, now, start, end)?.let { (ps, pe) ->
                runCatching { recapGenerator.generateWindow(year, ps, pe) }.getOrNull()
                    ?.takeIf { it.hasData }?.totalMinutes
            }
            val msByDay = runCatching { listeningHistoryRepository.getListeningActivityLog().msByDay }
                .getOrDefault(emptyMap())

            val windowDays = dayKeysBetween(maxOf(start, firstDayStart(msByDay, start)), now)
            val active = windowDays.filter { (msByDay[it] ?: 0L) > 0L }
            val busiest = windowDays.maxByOrNull { msByDay[it] ?: 0L }?.takeIf { (msByDay[it] ?: 0L) > 0L }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    period = period,
                    report = report,
                    previousMinutes = previous,
                    bars = bars(period, msByDay, now),
                    barsAreMonths = period == StatsPeriod.YEAR || period == StatsPeriod.ALL,
                    daysInPeriod = windowDays.size,
                    daysListened = active.size,
                    currentStreak = currentStreak(msByDay),
                    longestStreak = longestRun(windowDays, msByDay),
                    busiestDayLabel = busiest?.let(::dayLabel),
                    busiestDayMinutes = busiest?.let { key -> (msByDay[key] ?: 0L) / 60_000L } ?: 0L,
                    recapYear = RecapSchedule.availableYear(now)
                )
            }
        }
    }

    private fun window(period: StatsPeriod, now: Long): Pair<Long, Long> {
        val end = now + 1
        return when (period) {
            StatsPeriod.WEEK -> startOfDay(now, -6) to end
            StatsPeriod.MONTH -> startOfDay(now, -29) to end
            StatsPeriod.YEAR -> RecapSchedule.yearStart(Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.YEAR)) to end
            StatsPeriod.ALL -> 0L to end
        }
    }

    private fun previousWindow(period: StatsPeriod, now: Long, start: Long, end: Long): Pair<Long, Long>? = when (period) {
        StatsPeriod.WEEK, StatsPeriod.MONTH -> (start - (end - start)) to start
        StatsPeriod.YEAR -> {
            val lastYear = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.YEAR) - 1
            val lastStart = RecapSchedule.yearStart(lastYear)
            lastStart to lastStart + (end - start)
        }
        StatsPeriod.ALL -> null
    }

    private fun bars(period: StatsPeriod, msByDay: Map<Int, Long>, now: Long): List<ActivityBar> {
        val firstLogged = msByDay.keys.minOrNull()
        return when (period) {
            StatsPeriod.WEEK, StatsPeriod.MONTH -> {
                val days = if (period == StatsPeriod.WEEK) 7 else 30
                (days - 1 downTo 0).map { back ->
                    val cal = Calendar.getInstance().apply { timeInMillis = startOfDay(now, -back) }
                    val key = dayKey(cal)
                    ActivityBar(
                        label = if (period == StatsPeriod.WEEK) {
                            cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.getDefault()) ?: ""
                        } else {
                            cal.get(Calendar.DAY_OF_MONTH).toString()
                        },
                        minutes = if (firstLogged != null && key >= firstLogged) (msByDay[key] ?: 0L) / 60_000L else null,
                        isCurrent = back == 0
                    )
                }
            }
            StatsPeriod.YEAR, StatsPeriod.ALL -> {
                val cal = Calendar.getInstance().apply { timeInMillis = now }
                val months = if (period == StatsPeriod.YEAR) cal.get(Calendar.MONTH) + 1 else 12
                (months - 1 downTo 0).map { back ->
                    val m = Calendar.getInstance().apply {
                        timeInMillis = now
                        set(Calendar.DAY_OF_MONTH, 1)
                        add(Calendar.MONTH, -back)
                    }
                    val prefix = m.get(Calendar.YEAR) * 100 + (m.get(Calendar.MONTH) + 1)
                    val lastKeyOfMonth = prefix * 100 + 31
                    val recorded = firstLogged != null && lastKeyOfMonth >= firstLogged
                    ActivityBar(
                        label = m.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.getDefault())?.take(3) ?: "",
                        minutes = if (recorded) msByDay.filterKeys { it / 100 == prefix }.values.sum() / 60_000L else null,
                        isCurrent = back == 0
                    )
                }
            }
        }
    }

    private fun firstDayStart(msByDay: Map<Int, Long>, fallback: Long): Long {
        val first = msByDay.keys.minOrNull() ?: return fallback
        return Calendar.getInstance().apply {
            clear()
            set(first / 10000, (first / 100) % 100 - 1, first % 100)
        }.timeInMillis
    }

    private fun dayKeysBetween(start: Long, end: Long): List<Int> {
        val cal = Calendar.getInstance().apply { timeInMillis = startOfDay(start, 0) }
        val out = ArrayList<Int>()
        while (cal.timeInMillis < end && out.size < 4000) {
            out += dayKey(cal)
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return out
    }

    private fun longestRun(days: List<Int>, msByDay: Map<Int, Long>): Int {
        var best = 0
        var run = 0
        for (key in days) {
            run = if ((msByDay[key] ?: 0L) > 0L) run + 1 else 0
            best = maxOf(best, run)
        }
        return best
    }

    private fun currentStreak(msByDay: Map<Int, Long>): Int {
        if (msByDay.isEmpty()) return 0
        val cal = Calendar.getInstance()
        if ((msByDay[dayKey(cal)] ?: 0L) <= 0L) cal.add(Calendar.DAY_OF_MONTH, -1)
        var streak = 0
        while ((msByDay[dayKey(cal)] ?: 0L) > 0L) {
            streak++
            cal.add(Calendar.DAY_OF_MONTH, -1)
        }
        return streak
    }

    private fun startOfDay(ms: Long, offsetDays: Int): Long = Calendar.getInstance().apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, offsetDays)
    }.timeInMillis

    private fun dayKey(cal: Calendar): Int =
        cal.get(Calendar.YEAR) * 10000 + (cal.get(Calendar.MONTH) + 1) * 100 + cal.get(Calendar.DAY_OF_MONTH)

    private fun dayLabel(key: Int): String {
        val cal = Calendar.getInstance().apply {
            clear()
            set(key / 10000, (key / 100) % 100 - 1, key % 100)
        }
        val weekday = cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.getDefault()) ?: ""
        val month = cal.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.getDefault()) ?: ""
        return "$weekday, ${key % 100} $month"
    }
}
