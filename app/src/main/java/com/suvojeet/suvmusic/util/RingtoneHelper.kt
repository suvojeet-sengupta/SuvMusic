package com.suvojeet.suvmusic.util

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.data.repository.DownloadRepository
import com.suvojeet.suvmusic.data.repository.RemoteAudioRepository
import com.suvojeet.suvmusic.data.repository.YouTubeRepository
import com.suvojeet.suvmusic.di.DownloadDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Outcome of [RingtoneHelper.createRingtone]. */
sealed interface RingtoneResult {
    /**
     * The clip was saved to the system Ringtones collection.
     * [isDefault] is true when it was also set as the phone's ringtone.
     */
    data class Success(val uri: Uri, val isDefault: Boolean, val message: String) : RingtoneResult

    data class Failure(val message: String) : RingtoneResult
}

/** A failure that already carries the message to show the user. */
private class RingtoneException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Turns part of a song into a ringtone: gets the audio (downloaded file, device file,
 * HQ Audio or YouTube stream), trims it to AAC in an .m4a file, saves it to the Ringtones
 * collection and, when the Modify system settings permission is granted, sets it as the
 * default ringtone.
 */
@Singleton
class RingtoneHelper @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val youTubeRepository: YouTubeRepository,
    private val remoteAudioRepository: RemoteAudioRepository,
    private val downloadRepository: DownloadRepository,
    private val networkMonitor: NetworkMonitor,
    @param:DownloadDataSource private val dataSourceFactory: DataSource.Factory
) {

    companion object {
        private const val TAG = "RingtoneHelper"

        /** Shortest clip we accept. */
        const val MIN_LENGTH_MS = 5_000L

        /** Default clip length offered by the trimmer. */
        const val DEFAULT_LENGTH_MS = 30_000L

        /** Longest clip we produce. Phones loop ringtones, so longer clips only waste space. */
        const val MAX_LENGTH_MS = 40_000L

        private const val OUTPUT_MIME = "audio/mp4"
        private const val OUTPUT_EXTENSION = "m4a"

        /** Head-room kept free on top of the expected file sizes. */
        private const val STORAGE_MARGIN_BYTES = 20L * 1024 * 1024

        /** Used when the stream size is unknown (a full song at 256 kbps is well under this). */
        private const val UNKNOWN_SOURCE_SIZE_BYTES = 15L * 1024 * 1024
    }

    // ---------------------------------------------------------------------------------
    // Permissions
    // ---------------------------------------------------------------------------------

    /** True when we may change the default ringtone (Modify system settings). */
    fun hasSettingsPermission(): Boolean = Settings.System.canWrite(context)

    /** Android 9 and below need the storage permission to write to the public Ringtones folder. */
    fun needsStoragePermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED

    /**
     * Opens the system "Modify system settings" screen for this app (or the app info
     * screen when a ROM hides it). Returns false when nothing could be opened.
     */
    fun requestSettingsPermission(activityContext: Context): Boolean {
        val packageUri = Uri.parse("package:${activityContext.packageName}")
        val intents = listOf(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, packageUri),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        )
        for (intent in intents) {
            try {
                if (activityContext !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activityContext.startActivity(intent)
                return true
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "No activity for ${intent.action}")
            } catch (e: SecurityException) {
                Log.w(TAG, "Cannot open ${intent.action}: ${e.message}")
            }
        }
        return false
    }

    /** Opens the system sound settings so the user can pick the saved ringtone. */
    fun openRingtoneSettings(activityContext: Context) {
        val intents = listOf(
            Intent(Settings.ACTION_SOUND_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            try {
                if (activityContext !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activityContext.startActivity(intent)
                return
            } catch (e: Exception) {
                Log.w(TAG, "Cannot open ${intent.action}: ${e.message}")
            }
        }
        SnackbarUtil.showError("Couldn't open sound settings")
    }

    // ---------------------------------------------------------------------------------
    // Preview
    // ---------------------------------------------------------------------------------

    /** A URI the trimmer can preview, or null when the song can't be reached. */
    suspend fun resolvePreviewUri(song: Song): String? = withContext(Dispatchers.IO) {
        try {
            val local = readableLocalUri(song)
            when {
                local != null -> local.toString()
                song.source == SongSource.LOCAL || song.source == SongSource.DOWNLOADED -> null
                song.source == SongSource.REMOTE -> remoteAudioRepository.getStreamUrl(song.id, 160)
                    ?: song.streamUrl?.takeIf { it.isNotBlank() }
                else -> youTubeRepository.getStreamUrl(song.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Preview resolve failed for ${song.id}: ${e.message}")
            null
        }
    }

    // ---------------------------------------------------------------------------------
    // Create
    // ---------------------------------------------------------------------------------

    /**
     * Creates the ringtone. Never throws except [CancellationException]; temp files and
     * half-written MediaStore entries are removed on failure or cancellation.
     * [onProgress] may be called from a background thread.
     */
    suspend fun createRingtone(
        song: Song,
        startMs: Long,
        endMs: Long,
        onProgress: (Float, String) -> Unit
    ): RingtoneResult = withContext(Dispatchers.IO) {
        val tempFiles = mutableListOf<File>()
        try {
            val (clipStart, clipEnd) = clampRange(startMs, endMs, song.duration)

            onProgress(0.02f, "Getting the audio")
            val source: Uri = readableLocalUri(song) ?: run {
                if (song.source == SongSource.LOCAL || song.source == SongSource.DOWNLOADED) {
                    throw RingtoneException("This file is no longer on your device.")
                }
                val file = downloadSource(song, onProgress)
                tempFiles += file
                Uri.fromFile(file)
            }

            currentCoroutineContext().ensureActive()
            onProgress(0.55f, "Trimming")
            val trimmed = File(context.cacheDir, "ringtone_${safeId(song.id)}.$OUTPUT_EXTENSION")
            tempFiles += trimmed
            trimmed.delete()
            ensureFreeSpace(context.cacheDir, 4L * 1024 * 1024)
            trimAudio(source, trimmed, clipStart, clipEnd) { p ->
                onProgress(0.55f + p * 0.35f, "Trimming")
            }
            if (!trimmed.exists() || trimmed.length() < 1024) {
                throw RingtoneException("The selected part is empty. Pick a part inside the song.")
            }

            currentCoroutineContext().ensureActive()
            onProgress(0.92f, "Saving")
            val uri = saveToRingtones(trimmed, song)

            val isDefault = setAsDefault(uri)
            onProgress(1f, "Done")
            val message = if (isDefault) {
                "\"${song.title}\" is now your ringtone."
            } else {
                "\"${song.title}\" was saved to your ringtones. Choose it in sound settings."
            }
            RingtoneResult.Success(uri, isDefault, message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RingtoneException) {
            Log.w(TAG, "Ringtone failed for ${song.id}: ${e.message}", e.cause)
            RingtoneResult.Failure(e.message ?: "Couldn't create the ringtone.")
        } catch (e: Throwable) {
            Log.e(TAG, "Ringtone failed for ${song.id}", e)
            RingtoneResult.Failure(userMessageFor(e))
        } finally {
            tempFiles.forEach { val _ = runCatching { it.delete() } }
        }
    }

    /**
     * Validates a selection: start >= 0, at least [MIN_LENGTH_MS], at most [MAX_LENGTH_MS]
     * and inside the song when its duration is known ([durationMs] <= 0 means unknown).
     */
    fun clampRange(startMs: Long, endMs: Long, durationMs: Long): Pair<Long, Long> {
        val known = durationMs.takeIf { it > 0 }
        if (known != null && known <= MIN_LENGTH_MS) return 0L to known

        var start = startMs.coerceAtLeast(0L)
        if (known != null) start = start.coerceAtMost(known - MIN_LENGTH_MS)
        var end = if (endMs <= start) start + DEFAULT_LENGTH_MS else endMs
        end = end.coerceAtMost(start + MAX_LENGTH_MS)
        if (known != null) end = end.coerceAtMost(known)
        if (end - start < MIN_LENGTH_MS) end = start + MIN_LENGTH_MS
        return start to end
    }

    // ---------------------------------------------------------------------------------
    // Source
    // ---------------------------------------------------------------------------------

    /** A local copy of the song we can read: a finished download or a device file. */
    private fun readableLocalUri(song: Song): Uri? {
        val candidates = listOfNotNull(
            downloadRepository.downloadedSongs.value.firstOrNull { it.id == song.id }?.localUri,
            song.localUri
        ).filter { it.isNotBlank() }.distinct()

        for (raw in candidates) {
            val uri = if (raw.startsWith("/")) Uri.fromFile(File(raw)) else Uri.parse(raw)
            val readable = try {
                if (uri.scheme == "file") {
                    uri.path?.let { File(it).canRead() } == true
                } else {
                    context.contentResolver.openInputStream(uri)?.use { true } == true
                }
            } catch (e: Exception) {
                false
            }
            if (readable) return uri
        }
        return null
    }

    /** Streams the song into a temp file (the shared media cache is used when it has the bytes). */
    private suspend fun downloadSource(song: Song, onProgress: (Float, String) -> Unit): File {
        val stream = resolveStream(song)

        val dataSpec = DataSpec.Builder()
            .setUri(Uri.parse(stream.url))
            .setKey(stream.cacheKey)
            .build()

        val target = File(context.cacheDir, "ringtone_src_${safeId(song.id)}.${stream.extension}")
        target.delete()

        val dataSource = dataSourceFactory.createDataSource()
        try {
            val opened = try {
                dataSource.open(dataSpec)
            } catch (e: IOException) {
                throw RingtoneException(networkMessage(), e)
            }
            val length = if (opened != C.LENGTH_UNSET.toLong()) opened
            else Uri.parse(stream.url).getQueryParameter("clen")?.toLongOrNull() ?: -1L

            ensureFreeSpace(context.cacheDir, if (length > 0) length * 2 else UNKNOWN_SOURCE_SIZE_BYTES)

            onProgress(0.05f, "Downloading")
            // The DataSource is already open: read from it directly. Wrapping it in
            // DataSourceInputStream would open it a second time, which Cronet rejects.
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            var lastReported = 0f
            try {
                FileOutputStream(target).use { out ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = dataSource.read(buffer, 0, buffer.size)
                        if (n == C.RESULT_END_OF_INPUT) break
                        out.write(buffer, 0, n)
                        total += n
                        if (length > 0) {
                            val p = 0.05f + (total.toFloat() / length).coerceIn(0f, 1f) * 0.5f
                            if (p - lastReported >= 0.01f) {
                                lastReported = p
                                onProgress(p, "Downloading")
                            }
                        }
                    }
                }
            } catch (e: IOException) {
                if (isNoSpace(e)) throw RingtoneException(noSpaceMessage(), e)
                throw RingtoneException(networkMessage(), e)
            }
            if (total == 0L) throw RingtoneException("The audio stream was empty. Try again.")
            return target
        } catch (e: Throwable) {
            target.delete()
            throw e
        } finally {
            val _ = runCatching { dataSource.close() }
        }
    }

    private data class StreamInfo(val url: String, val extension: String, val cacheKey: String)

    private suspend fun resolveStream(song: Song): StreamInfo {
        val info = try {
            when (song.source) {
                SongSource.REMOTE -> {
                    val url = remoteAudioRepository.getStreamUrl(song.id, 320)
                        ?: song.streamUrl?.takeIf { it.isNotBlank() }
                    // Own cache key: the player may have cached another bitrate under the bare id.
                    url?.let { StreamInfo(it, "m4a", "${song.id}_ringtone_src") }
                }
                else -> youTubeRepository.getStreamUrlForDownload(song.id)?.let { (url, ext) ->
                    StreamInfo(url, ext.ifBlank { "m4a" }, StreamCacheKey.of(song.id, url))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Stream resolve failed for ${song.id}: ${e.message}")
            null
        }
        return info ?: throw RingtoneException(
            if (!networkMonitor.isCurrentlyConnected()) {
                "You're offline. Connect to the internet or download the song first."
            } else {
                "Couldn't get the audio for this song. Try again later."
            }
        )
    }

    // ---------------------------------------------------------------------------------
    // Trim
    // ---------------------------------------------------------------------------------

    /** Clips [input] to [startMs]..[endMs] and encodes it to AAC in an MP4 (.m4a) container. */
    private suspend fun trimAudio(
        input: Uri,
        output: File,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.Main) {
        // Transformer must be created and driven on a thread with a Looper.
        val mediaItem = MediaItem.Builder()
            .setUri(input)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
            )
            .build()
        val edited = EditedMediaItem.Builder(mediaItem)
            .setRemoveVideo(true)
            .build()
        val transformer = Transformer.Builder(context)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .build()

        val progressJob = launch {
            val holder = ProgressHolder()
            while (isActive) {
                delay(250)
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress((holder.progress / 100f).coerceIn(0f, 1f))
                }
            }
        }

        try {
            suspendCancellableCoroutine<Unit> { cont ->
                transformer.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (cont.isActive) {
                            cont.resumeWithException(
                                RingtoneException(trimErrorMessage(exportException), exportException)
                            )
                        }
                    }
                })
                cont.invokeOnCancellation {
                    // May run on the cancelling thread; Transformer must be touched on Main.
                    Handler(Looper.getMainLooper()).post { val _ = runCatching { transformer.cancel() } }
                }
                try {
                    transformer.start(edited, output.absolutePath)
                } catch (e: Exception) {
                    if (cont.isActive) {
                        cont.resumeWithException(RingtoneException("Couldn't trim this song.", e))
                    }
                }
            }
        } finally {
            progressJob.cancel()
        }
    }

    private fun trimErrorMessage(e: ExportException): String = when {
        isNoSpace(e) -> noSpaceMessage()
        // 2xxx: input/output errors (network, file access).
        e.errorCode / 1000 == 2 -> networkMessage()
        // 3xxx: decoder errors.
        e.errorCode / 1000 == 3 -> "This phone can't decode this song's audio format."
        else -> "Couldn't trim this song."
    }

    // ---------------------------------------------------------------------------------
    // Save
    // ---------------------------------------------------------------------------------

    private fun saveToRingtones(file: File, song: Song): Uri {
        val displayName = fileNameFor(song)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveScoped(file, displayName, song)
        } else {
            saveLegacy(file, displayName, song)
        }
    }

    private fun ringtoneValues(song: Song) = ContentValues().apply {
        put(MediaStore.Audio.Media.TITLE, song.title)
        put(MediaStore.Audio.Media.ARTIST, song.artist)
        put(MediaStore.Audio.Media.MIME_TYPE, OUTPUT_MIME)
        put(MediaStore.Audio.Media.IS_RINGTONE, true)
        put(MediaStore.Audio.Media.IS_NOTIFICATION, false)
        put(MediaStore.Audio.Media.IS_ALARM, true)
        // Keep ringtone clips out of music libraries (including our own device-songs list).
        put(MediaStore.Audio.Media.IS_MUSIC, false)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveScoped(file: File, displayName: String, song: Song): Uri {
        val resolver = context.contentResolver
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relativePath = Environment.DIRECTORY_RINGTONES + "/"

        // Replace our earlier clip of the same song so repeated attempts don't pile up copies.
        val existing = try {
            resolver.query(
                collection,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.RELATIVE_PATH}=? AND ${MediaStore.Audio.Media.DISPLAY_NAME}=?",
                arrayOf(relativePath, displayName),
                null
            )?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(collection, c.getLong(0)) else null }
        } catch (e: Exception) {
            null
        }

        if (existing != null) {
            try {
                resolver.update(existing, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 1) }, null, null)
                writeTo(existing, file, "wt")
                val values = ringtoneValues(song).apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                resolver.update(existing, values, null, null)
                return existing
            } catch (e: SecurityException) {
                // Not ours (e.g. left over from an earlier install): add a new entry instead.
                Log.i(TAG, "Existing ringtone entry not writable, adding a new one")
            }
        }

        val values = ringtoneValues(song).apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = try {
            resolver.insert(collection, values)
        } catch (e: Exception) {
            throw RingtoneException("Couldn't save to your ringtones.", e)
        } ?: throw RingtoneException("Couldn't save to your ringtones.")

        try {
            writeTo(uri, file, "w")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            return uri
        } catch (e: Throwable) {
            val _ = runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(file: File, displayName: String, song: Song): Uri {
        if (needsStoragePermission()) {
            throw RingtoneException("Storage access is needed to save ringtones.")
        }
        val resolver = context.contentResolver
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES)
        if (!dir.exists() && !dir.mkdirs()) {
            throw RingtoneException("Couldn't open the Ringtones folder.")
        }
        val target = File(dir, displayName)
        try {
            file.inputStream().use { input -> FileOutputStream(target).use { out -> input.copyTo(out) } }
        } catch (e: IOException) {
            target.delete()
            throw if (isNoSpace(e)) RingtoneException(noSpaceMessage(), e) else e
        }

        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val dataColumn = MediaStore.Audio.Media.DATA
        val values = ringtoneValues(song).apply {
            put(dataColumn, target.absolutePath)
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.SIZE, target.length())
        }
        val existing = try {
            resolver.query(collection, arrayOf(MediaStore.Audio.Media._ID), "$dataColumn=?", arrayOf(target.absolutePath), null)
                ?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(collection, c.getLong(0)) else null }
        } catch (e: Exception) {
            null
        }
        if (existing != null) {
            resolver.update(existing, values, null, null)
            return existing
        }
        return resolver.insert(collection, values)
            ?: throw RingtoneException("Couldn't add the ringtone to the system list.")
    }

    private fun writeTo(uri: Uri, file: File, mode: String) {
        val out: OutputStream = context.contentResolver.openOutputStream(uri, mode)
            ?: throw RingtoneException("Couldn't save to your ringtones.")
        try {
            out.use { o -> file.inputStream().use { it.copyTo(o) } }
        } catch (e: IOException) {
            throw if (isNoSpace(e)) RingtoneException(noSpaceMessage(), e) else e
        }
    }

    private fun setAsDefault(uri: Uri): Boolean {
        if (!hasSettingsPermission()) return false
        return try {
            RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't set default ringtone: ${e.message}")
            false
        }
    }

    // ---------------------------------------------------------------------------------
    // Utilities
    // ---------------------------------------------------------------------------------

    /** "Title - Artist.m4a" with characters that file systems reject removed. */
    private fun fileNameFor(song: Song): String {
        fun clean(s: String) = s
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .trim()
        val title = clean(song.title)
        val artist = clean(song.artist)
        val base = when {
            title.isEmpty() -> "Ringtone"
            artist.isEmpty() -> title
            else -> "$title - $artist"
        }.take(100).trim()
        return "$base.$OUTPUT_EXTENSION"
    }

    private fun safeId(id: String): String = id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64)

    private fun ensureFreeSpace(dir: File, neededBytes: Long) {
        val free = dir.usableSpace
        // 0 means "unknown" on some file systems: don't block on it.
        if (free > 0L && free < neededBytes + STORAGE_MARGIN_BYTES) {
            throw RingtoneException(noSpaceMessage())
        }
    }

    private fun isNoSpace(t: Throwable?): Boolean {
        var cur = t
        var depth = 0
        while (cur != null && depth < 8) {
            val msg = cur.message.orEmpty()
            if (msg.contains("ENOSPC") || msg.contains("No space left", ignoreCase = true)) return true
            cur = cur.cause
            depth++
        }
        return false
    }

    private fun userMessageFor(e: Throwable): String = when {
        isNoSpace(e) -> noSpaceMessage()
        e is SecurityException -> "SuvMusic isn't allowed to save ringtones on this phone."
        e is IOException -> networkMessage()
        else -> "Couldn't create the ringtone. Try again."
    }

    private fun noSpaceMessage() = "Not enough storage space. Free up some space and try again."

    private fun networkMessage() =
        if (!networkMonitor.isCurrentlyConnected()) "You're offline. Connect to the internet and try again."
        else "The download was interrupted. Check your connection and try again."
}
