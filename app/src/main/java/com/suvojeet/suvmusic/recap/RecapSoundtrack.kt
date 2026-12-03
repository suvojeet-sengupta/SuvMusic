package com.suvojeet.suvmusic.recap

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.suvojeet.suvmusic.data.repository.RemoteAudioRepository
import com.suvojeet.suvmusic.data.repository.YouTubeRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** Background music for the Recap story: plays the chorus of a song and crossfades when the song changes. */
class RecapSoundtrack(
    context: Context,
    dataSourceFactory: DataSource.Factory,
    private val youTubeRepository: YouTubeRepository,
    private val remoteAudioRepository: RemoteAudioRepository
) {
    private val player: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .build(),
            true
        )
        .build()
        .apply {
            repeatMode = Player.REPEAT_MODE_ONE
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .build()
        }

    private val urls = HashMap<String, String>()
    private var currentId: String? = null
    private var released = false
    private var held = false

    var muted: Boolean = false
        set(value) {
            field = value
            if (!released) player.volume = if (value) 0f else MAX_VOLUME
        }

    /** Switches to [song]; a no-op when it is already playing. Cancel-safe. */
    suspend fun play(song: RecapSong) {
        if (released || song.id == currentId) return
        val url = urls[song.id] ?: resolve(song)?.also { urls[song.id] = it } ?: return
        if (released) return
        if (player.isPlaying) fadeTo(0f, 600)
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        val ready = withTimeoutOrNull(10_000) {
            while (!released && player.playerError == null && player.playbackState != Player.STATE_READY) delay(40)
            !released && player.playbackState == Player.STATE_READY
        }
        if (ready != true) return
        val duration = player.duration
        player.seekTo(if (duration > 0) (duration * 0.3).toLong().coerceAtMost(75_000L) else 30_000L)
        player.volume = 0f
        currentId = song.id
        if (!held) player.play()
        fadeTo(if (muted) 0f else MAX_VOLUME, 1_200)
    }

    fun hold() {
        held = true
        if (!released) player.pause()
    }

    fun resume() {
        held = false
        if (!released && currentId != null) player.play()
    }

    fun release() {
        if (released) return
        released = true
        player.stop()
        player.release()
    }

    /** Audio source for [song]: a local file when there is one, otherwise a fresh stream URL. */
    suspend fun resolve(song: RecapSong): String? = when {
        !song.localUri.isNullOrBlank() -> song.localUri
        song.source == "LOCAL" -> null
        song.source == "REMOTE" -> remoteAudioRepository.getStreamUrl(song.id)
        else -> youTubeRepository.getStreamUrl(song.id)
    }

    private suspend fun fadeTo(target: Float, durationMs: Long) {
        val start = player.volume
        val steps = (durationMs / 30).coerceAtLeast(1)
        for (i in 1..steps) {
            if (released) return
            player.volume = if (muted && target > 0f) 0f else start + (target - start) * i / steps
            delay(30)
        }
    }

    private companion object {
        const val MAX_VOLUME = 0.85f
    }
}
