package com.suvojeet.suvmusic.player

/**
 * Decides when a song has reached its outro: a sustained drop well below the song's
 * normal loudness, or silence, near the end of the track. AutoMix uses it to start the
 * next song as the current one fades instead of waiting out a long fade or dead air.
 *
 * Feed it one level sample per progress tick via [onTick]; call [reset] on every track change.
 */
class OutroDetector(
    private val windowMs: Long = DEFAULT_WINDOW_MS
) {
    private var bodySum = 0.0
    private var bodyCount = 0
    private var shortLevel = -1.0
    private var quietMs = 0L

    fun reset() {
        bodySum = 0.0
        bodyCount = 0
        shortLevel = -1.0
        quietMs = 0L
    }

    /** Returns true once the outro has been heard. [level] is null when no fresh reading exists. */
    fun onTick(level: Float?, positionMs: Long, durationMs: Long, tickMs: Long): Boolean {
        if (level == null || durationMs < MIN_DURATION_MS) {
            quietMs = 0L
            return false
        }
        shortLevel = if (shortLevel < 0) level.toDouble() else shortLevel * (1 - SMOOTHING) + level * SMOOTHING

        val remaining = durationMs - positionMs
        if (remaining > windowMs) {
            if (level > SILENCE) {
                bodySum += level
                bodyCount++
            }
            quietMs = 0L
            return false
        }
        if (remaining < MIN_REMAINING_MS || bodyCount < MIN_BODY_SAMPLES) return false

        val body = bodySum / bodyCount
        if (body < MIN_BODY_LEVEL) return false

        val silent = shortLevel < SILENCE
        val quiet = silent || shortLevel < body * QUIET_RATIO
        quietMs = if (quiet) quietMs + tickMs.coerceIn(0L, 1_000L) else 0L
        return quietMs >= (if (silent) SILENT_HOLD_MS else QUIET_HOLD_MS)
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 15_000L
        private const val MIN_DURATION_MS = 60_000L
        private const val MIN_REMAINING_MS = 1_500L
        private const val MIN_BODY_SAMPLES = 25
        private const val MIN_BODY_LEVEL = 0.02
        private const val SILENCE = 0.004
        private const val QUIET_RATIO = 0.3
        private const val SMOOTHING = 0.35
        private const val SILENT_HOLD_MS = 800L
        private const val QUIET_HOLD_MS = 1_600L
    }
}
