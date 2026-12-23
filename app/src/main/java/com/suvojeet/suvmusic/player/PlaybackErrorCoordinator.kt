package com.suvojeet.suvmusic.player

/**
 * Process-wide flag deciding who recovers from a playback error.
 *
 * Both [MusicPlayer] (via its MediaController listener) and MusicPlayerService
 * (via the ExoPlayer listener) receive every PlaybackException. When both reacted,
 * MusicPlayer would start re-resolving the stream while the service skipped to the
 * next track two seconds later, so a recoverable glitch (expired URL, network blip)
 * skipped the song anyway. While the app's controller is connected, MusicPlayer owns
 * recovery and the service stays out of it; the service only acts on its own when
 * nothing else is listening (e.g. Android Auto with the app process UI gone).
 */
object PlaybackErrorCoordinator {
    @Volatile
    var appRecoveryActive: Boolean = false
}
