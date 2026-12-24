package com.suvojeet.suvmusic.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.di.Q_PLAYER_DATA_SOURCE
import com.suvojeet.suvmusic.ui.theme.PillShape
import com.suvojeet.suvmusic.util.RingtoneHelper
import com.suvojeet.suvmusic.util.TimeUtil
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import org.koin.core.qualifier.named

/** Used for the slider while the song length is unknown (until the preview reports it). */
private const val UNKNOWN_DURATION_FALLBACK_MS = 5 * 60_000L

private enum class PreviewState { Loading, Ready, Unavailable }

/**
 * Lets the user pick the part of [song] to use as a ringtone (5 to 40 seconds, 30 by
 * default) and preview it before saving.
 *
 * @param canSetDefault false when the clip can only be saved (no Modify system settings permission).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RingtoneTrimmerDialog(
    song: Song,
    canSetDefault: Boolean,
    onDismiss: () -> Unit,
    onResolvePreviewUri: suspend (Song) -> String?,
    onConfirm: (startMs: Long, endMs: Long) -> Unit
) {
    val context = LocalContext.current
    val dataSourceFactory = koinInject<DataSource.Factory>(named(Q_PLAYER_DATA_SOURCE))

    val player = remember(song.id) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .build()
            .apply { repeatMode = Player.REPEAT_MODE_OFF }
    }

    var previewState by remember(song.id) { mutableStateOf(PreviewState.Loading) }
    var isPlaying by remember(song.id) { mutableStateOf(false) }
    var positionMs by remember(song.id) { mutableLongStateOf(0L) }
    var durationMs by remember(song.id) { mutableLongStateOf(song.duration.coerceAtLeast(0L)) }
    val durationKnown = durationMs > 0
    val sliderMax = (if (durationKnown) durationMs else UNKNOWN_DURATION_FALLBACK_MS).toFloat()

    var rangeStart by remember(song.id) { mutableFloatStateOf(0f) }
    var rangeEnd by remember(song.id) {
        mutableFloatStateOf(minOf(RingtoneHelper.DEFAULT_LENGTH_MS.toFloat(), sliderMax))
    }
    val currentRangeStart by rememberUpdatedState(rangeStart)
    val currentRangeEnd by rememberUpdatedState(rangeEnd)

    // Keep the selection inside the song once the real length is known.
    LaunchedEffect(sliderMax) {
        val fixed = constrainRange(rangeStart..rangeEnd, rangeStart..rangeEnd, sliderMax)
        rangeStart = fixed.start
        rangeEnd = fixed.endInclusive
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    previewState = PreviewState.Ready
                    val d = player.duration
                    if (d != C.TIME_UNSET && d > 0 && durationMs <= 0) durationMs = d
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                previewState = PreviewState.Unavailable
                isPlaying = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(song.id) {
        previewState = PreviewState.Loading
        val uri = onResolvePreviewUri(song)
        if (uri == null) {
            previewState = PreviewState.Unavailable
        } else {
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
        }
    }

    // Stop the preview at the end of the selection.
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            positionMs = player.currentPosition
            if (positionMs >= currentRangeEnd.toLong()) {
                player.pause()
                player.seekTo(currentRangeStart.toLong())
            }
            delay(100)
        }
    }

    fun stopPreview() {
        if (player.isPlaying) player.pause()
    }

    val selectedMs = (rangeEnd - rangeStart).toLong().coerceAtLeast(0L)

    RingtoneDialogFrame(
        title = "Set as ringtone",
        onDismissRequest = {
            stopPreview()
            onDismiss()
        },
        content = {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (song.artist.isNotBlank()) {
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TimeLabel("Start", TimeUtil.formatTime(rangeStart.toLong()), Alignment.Start)
                        TimeLabel("Length", TimeUtil.formatTime(selectedMs), Alignment.CenterHorizontally)
                        TimeLabel("End", TimeUtil.formatTime(rangeEnd.toLong()), Alignment.End)
                    }

                    RangeSlider(
                        value = rangeStart..rangeEnd,
                        onValueChange = { new ->
                            val fixed = constrainRange(new, rangeStart..rangeEnd, sliderMax)
                            rangeStart = fixed.start
                            rangeEnd = fixed.endInclusive
                            stopPreview()
                        },
                        valueRange = 0f..sliderMax,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                if (isPlaying) {
                                    player.pause()
                                } else {
                                    player.seekTo(rangeStart.toLong())
                                    player.play()
                                }
                            },
                            enabled = previewState == PreviewState.Ready
                        ) {
                            if (previewState == PreviewState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause preview" else "Play preview"
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = when (previewState) {
                                PreviewState.Loading -> "Loading preview"
                                PreviewState.Unavailable -> "Preview unavailable"
                                PreviewState.Ready ->
                                    if (isPlaying) "Playing ${TimeUtil.formatTime(positionMs)}" else "Preview"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = buildString {
                    append("Choose 5 to 40 seconds.")
                    if (!durationKnown) append(" The song length isn't known yet, so stay within the song.")
                    if (!canSetDefault) append(" The clip will be saved to your ringtones; pick it in sound settings.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        actions = {
            TextButton(onClick = {
                stopPreview()
                onDismiss()
            }) { Text("Cancel") }
            Button(
                onClick = {
                    stopPreview()
                    onConfirm(rangeStart.toLong(), rangeEnd.toLong())
                },
                shape = PillShape
            ) { Text(if (canSetDefault) "Set as ringtone" else "Save to ringtones") }
        }
    )
}

@Composable
private fun TimeLabel(label: String, value: String, alignment: Alignment.Horizontal) {
    Column(horizontalAlignment = alignment) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Keeps the selection between [RingtoneHelper.MIN_LENGTH_MS] and [RingtoneHelper.MAX_LENGTH_MS]
 * and inside 0..[maxMs]. The thumb the user is dragging wins; the other one follows.
 */
private fun constrainRange(
    new: ClosedFloatingPointRange<Float>,
    old: ClosedFloatingPointRange<Float>,
    maxMs: Float
): ClosedFloatingPointRange<Float> {
    val minLen = minOf(RingtoneHelper.MIN_LENGTH_MS.toFloat(), maxMs)
    val maxLen = minOf(RingtoneHelper.MAX_LENGTH_MS.toFloat(), maxMs)
    val startMoved = new.start != old.start
    var s = new.start.coerceIn(0f, maxMs)
    var e = new.endInclusive.coerceIn(0f, maxMs)
    if (startMoved) {
        if (e - s > maxLen) e = s + maxLen
        if (e - s < minLen) e = s + minLen
        if (e > maxMs) {
            e = maxMs
            s = (e - minLen).coerceAtLeast(0f)
        }
    } else {
        if (e - s > maxLen) s = e - maxLen
        if (e - s < minLen) s = e - minLen
        if (s < 0f) {
            s = 0f
            e = minLen
        }
    }
    return s..e
}
