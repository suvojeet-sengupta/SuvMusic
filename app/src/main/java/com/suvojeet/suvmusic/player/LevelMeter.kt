package com.suvojeet.suvmusic.player

import android.os.SystemClock
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/**
 * Loudness of the audio the main player is decoding right now, measured before effects
 * and before the player's volume is applied. Fed by [SpatialAudioProcessor].
 */
@Singleton
class LevelMeter @Inject constructor() {

    @Volatile private var rms: Float = 0f
    @Volatile private var updatedAtMs: Long = 0L

    /** Measures little-endian PCM16 between the buffer's position and limit without consuming it. */
    fun measurePcm16(buffer: ByteBuffer) {
        val start = buffer.position()
        val end = buffer.limit()
        if (end - start < 2) return
        var sum = 0.0
        var count = 0
        var i = start
        while (i + 1 < end) {
            val s = buffer.getShort(i) / 32768.0
            sum += s * s
            count++
            i += SAMPLE_STRIDE_BYTES
        }
        if (count == 0) return
        rms = sqrt(sum / count).toFloat()
        updatedAtMs = SystemClock.elapsedRealtime()
    }

    /** Latest level, or null when nothing has been decoded recently (paused, offloaded, ended). */
    fun current(nowMs: Long = SystemClock.elapsedRealtime()): Float? =
        if (updatedAtMs != 0L && nowMs - updatedAtMs <= STALE_MS) rms else null

    private companion object {
        // Odd number of 16-bit samples so stereo input alternates between channels.
        const val SAMPLE_STRIDE_BYTES = 2 * 3
        const val STALE_MS = 750L
    }
}
