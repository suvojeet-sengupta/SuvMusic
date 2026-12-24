package com.suvojeet.suvmusic.ui.viewmodel

import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.data.repository.youtube.playlist.AddToPlaylistResult

/**
 * Turns an [AddToPlaylistResult] into the line shown to the user.
 *
 * Both the player's add-to-playlist sheet and the playlist screen render results through
 * here, so the same outcome can't end up worded two different ways.
 *
 * @param playlistName the target's name, when known, so the message can say where.
 */
fun AddToPlaylistResult.describe(songs: List<Song>, playlistName: String? = null): String {
    val target = playlistName?.takeIf { it.isNotBlank() }?.let { "\"$it\"" } ?: "playlist"
    return when (this) {
        is AddToPlaylistResult.Added -> {
            val main = if (count == 1 && songs.size == 1) "Added ${songs.first().title} to $target"
            else "Added ${songCount(count)} to $target"
            val notes = listOfNotNull(
                skippedDuplicates.takeIf { it > 0 }?.let { "${songCount(it)} already there" },
                unavailable.takeIf { it > 0 }?.let { "${songCount(it)} not on YouTube Music" }
            )
            if (notes.isEmpty()) main else "$main · ${notes.joinToString(", ")}"
        }
        is AddToPlaylistResult.PartiallyAdded -> "Added $count of $total songs to $target"
        is AddToPlaylistResult.AlreadyPresent ->
            if (count <= 1) "$songTitle is already in $target"
            else "All ${songCount(count)} are already in $target"
        is AddToPlaylistResult.Failed -> reason
    }
}

private fun songCount(n: Int): String = if (n == 1) "1 song" else "$n songs"

/** True when at least one song made it in. */
val AddToPlaylistResult.isSuccess: Boolean
    get() = this is AddToPlaylistResult.Added || this is AddToPlaylistResult.PartiallyAdded
