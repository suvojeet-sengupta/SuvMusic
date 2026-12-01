package com.suvojeet.suvmusic.player

import android.content.Context
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Short-lived player that keeps the outgoing song audible while the main player has
 * already moved on to the next one, so AutoMix can overlap the two.
 *
 * It reads through the same cached data source as the main player, so the tail of the
 * current song normally comes straight from the cache.
 */
class MixTailPlayer(
    context: Context,
    dataSourceFactory: DataSource.Factory
) {
    private val player: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .build(),
            false
        )
        .setLooper(Looper.getMainLooper())
        .build()
        .apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .build()
        }

    private var released = false

    var volume: Float
        get() = if (released) 0f else player.volume
        set(value) {
            if (!released) player.volume = value.coerceIn(0f, 1f)
        }

    /** Loads [item] paused at [positionMs]. Returns false if it isn't ready within [timeoutMs]. */
    suspend fun prepare(item: MediaItem, positionMs: Long, startVolume: Float, timeoutMs: Long): Boolean {
        if (released) return false
        player.volume = startVolume.coerceIn(0f, 1f)
        player.playWhenReady = false
        player.setMediaItem(item, positionMs)
        player.prepare()
        val ready = withTimeoutOrNull(timeoutMs) {
            while (!released && player.playerError == null && player.playbackState != Player.STATE_READY) {
                delay(20)
            }
            !released && player.playbackState == Player.STATE_READY
        }
        return ready == true
    }

    fun play() {
        if (!released) player.play()
    }

    fun release() {
        if (released) return
        released = true
        player.stop()
        player.release()
    }
}
