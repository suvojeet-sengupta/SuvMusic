package com.suvojeet.suvmusic.recap

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceInputStream
import androidx.media3.datasource.DataSpec
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume

/** Turns captured Recap pages into a 9:16 MP4 slideshow with the top song as its soundtrack. */
object RecapVideoExporter {

    const val WIDTH = 720
    const val HEIGHT = 1280
    private const val FPS = 30
    private const val SLIDE_MS = 3_000L
    private const val FADE_MS = 600L
    private const val ZOOM = 0.06f
    private const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC

    fun durationMs(slides: Int): Long = slides * SLIDE_MS

    /** Scales [source] to cover the video frame, cropping the overflow. */
    fun toSlide(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val scale = maxOf(WIDTH.toFloat() / source.width, HEIGHT.toFloat() / source.height)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate((WIDTH - source.width * scale) / 2f, (HEIGHT - source.height * scale) / 2f)
        }
        Canvas(out).apply {
            drawColor(Color.BLACK)
            drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return out
    }

    /**
     * Fetches [audioUri] through [dataSourceFactory] and cuts [durationMs] from the chorus into an AAC file.
     * Returns null when the audio cannot be prepared; the video is then exported silent.
     */
    suspend fun prepareAudio(
        context: Context,
        audioUri: String,
        cacheKey: String,
        durationMs: Long,
        dataSourceFactory: DataSource.Factory
    ): File? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "recap").apply { mkdirs() }
        val raw = File(dir, "soundtrack_src")
        val trimmed = File(dir, "soundtrack.m4a")
        raw.delete()
        trimmed.delete()
        runCatching {
            val uri = Uri.parse(audioUri)
            if (uri.scheme == "content" || uri.scheme == "file") {
                context.contentResolver.openInputStream(uri)?.use { input -> raw.outputStream().use { input.copyTo(it) } }
            } else {
                val spec = DataSpec.Builder().setUri(uri).setKey(cacheKey).build()
                val source = dataSourceFactory.createDataSource()
                DataSourceInputStream(source, spec).use { input -> raw.outputStream().use { input.copyTo(it) } }
            }
        }.onFailure { return@withContext null }
        if (!raw.exists() || raw.length() == 0L) return@withContext null

        val startMs = probeStartMs(raw, durationMs)
        val ok = withContext(Dispatchers.Main) { trim(context, raw, trimmed, startMs, startMs + durationMs) }
        raw.delete()
        if (ok && trimmed.length() > 0L) trimmed else null
    }

    private fun probeStartMs(file: File, durationMs: Long): Long {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.path)
            val trackDurationUs = (0 until extractor.trackCount)
                .map { extractor.getTrackFormat(it) }
                .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?.takeIf { it.containsKey(MediaFormat.KEY_DURATION) }
                ?.getLong(MediaFormat.KEY_DURATION) ?: 0L
            val songMs = trackDurationUs / 1000
            when {
                songMs <= 0L -> 30_000L
                songMs <= durationMs -> 0L
                else -> minOf((songMs * 0.3).toLong(), songMs - durationMs)
            }
        } catch (e: Exception) {
            0L
        } finally {
            extractor.release()
        }
    }

    private suspend fun trim(context: Context, input: File, output: File, startMs: Long, endMs: Long): Boolean =
        suspendCancellableCoroutine { cont ->
            val item = MediaItem.Builder()
                .setUri(Uri.fromFile(input))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(endMs)
                        .build()
                )
                .build()
            val edited = EditedMediaItem.Builder(item).setRemoveVideo(true).build()
            val transformer = Transformer.Builder(context)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .build()
            transformer.addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    if (cont.isActive) cont.resume(false)
                }
            })
            try {
                transformer.start(edited, output.absolutePath)
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(false)
            }
            cont.invokeOnCancellation { transformer.cancel() }
        }

    /** Encodes [slides] (each [WIDTH]x[HEIGHT]) into [output], muxing [audio] when given. */
    suspend fun encode(
        slides: List<Bitmap>,
        audio: File?,
        output: File,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.Default) {
        require(slides.isNotEmpty())
        output.delete()
        val totalMs = durationMs(slides.size)
        val totalFrames = (totalMs * FPS / 1000).toInt()

        val format = MediaFormat.createVideoFormat(MIME, WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MIME)
        val muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var extractor: MediaExtractor? = null
        var audioFormat: MediaFormat? = null
        if (audio != null) {
            val ex = MediaExtractor()
            val track = runCatching {
                ex.setDataSource(audio.path)
                (0 until ex.trackCount).firstOrNull {
                    ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                }
            }.getOrNull()
            if (track != null) {
                ex.selectTrack(track)
                extractor = ex
                audioFormat = ex.getTrackFormat(track)
            } else {
                ex.release()
            }
        }

        val frame = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val matrix = Matrix()
        val argb = IntArray(WIDTH * HEIGHT)
        val row = ByteArray(WIDTH)
        val info = MediaCodec.BufferInfo()

        var videoTrack = -1
        var audioTrack = -1
        var muxerStarted = false
        var frameIndex = 0
        var inputDone = false
        var outputDone = false

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            while (!outputDone) {
                ensureActive()
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val ptsUs = frameIndex * 1_000_000L / FPS
                        if (frameIndex >= totalFrames) {
                            codec.queueInputBuffer(inIndex, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            drawFrame(frameIndex * 1000L / FPS, slides, canvas, paint, matrix)
                            frame.getPixels(argb, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
                            val capacity = codec.getInputBuffer(inIndex)?.capacity() ?: (WIDTH * HEIGHT * 3 / 2)
                            val image = codec.getInputImage(inIndex)
                                ?: error("Encoder does not expose YUV input images")
                            writeYuv(argb, image, row)
                            codec.queueInputBuffer(inIndex, 0, capacity, ptsUs, 0)
                            frameIndex++
                            onProgress(frameIndex.toFloat() / totalFrames)
                        }
                    }
                }

                while (true) {
                    val outIndex = codec.dequeueOutputBuffer(info, if (inputDone) 10_000 else 0)
                    if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) break
                    if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        videoTrack = muxer.addTrack(codec.outputFormat)
                        if (audioFormat != null) audioTrack = muxer.addTrack(audioFormat)
                        muxer.start()
                        muxerStarted = true
                        continue
                    }
                    if (outIndex < 0) continue
                    val buffer = codec.getOutputBuffer(outIndex)
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (buffer != null && info.size > 0 && muxerStarted) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        muxer.writeSampleData(videoTrack, buffer, info)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                        break
                    }
                }
            }

            val audioSource = extractor
            if (audioSource != null && audioTrack >= 0) {
                val buffer = ByteBuffer.allocate(512 * 1024)
                val sample = MediaCodec.BufferInfo()
                val limitUs = totalMs * 1000
                while (true) {
                    val size = audioSource.readSampleData(buffer, 0)
                    if (size < 0) break
                    val time = audioSource.sampleTime
                    if (time > limitUs) break
                    val flags = if (audioSource.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    sample.set(0, size, time, flags)
                    muxer.writeSampleData(audioTrack, buffer, sample)
                    audioSource.advance()
                }
            }
        } finally {
            val _ = runCatching { codec.stop() }
            codec.release()
            if (muxerStarted) { val _ = runCatching { muxer.stop() } }
            val _ = runCatching { muxer.release() }
            extractor?.release()
            frame.recycle()
        }
    }

    private fun drawFrame(timeMs: Long, slides: List<Bitmap>, canvas: Canvas, paint: Paint, matrix: Matrix) {
        val index = (timeMs / SLIDE_MS).toInt().coerceAtMost(slides.lastIndex)
        val local = timeMs - index * SLIDE_MS
        canvas.drawColor(Color.BLACK)
        paint.alpha = 255
        drawZoomed(slides[index], local, canvas, paint, matrix)
        val fadeStart = SLIDE_MS - FADE_MS
        if (local > fadeStart && index < slides.lastIndex) {
            paint.alpha = (255 * (local - fadeStart) / FADE_MS).toInt().coerceIn(0, 255)
            drawZoomed(slides[index + 1], 0L, canvas, paint, matrix)
            paint.alpha = 255
        }
    }

    private fun drawZoomed(slide: Bitmap, localMs: Long, canvas: Canvas, paint: Paint, matrix: Matrix) {
        val scale = 1f + ZOOM * (localMs.toFloat() / SLIDE_MS)
        matrix.reset()
        matrix.setScale(scale, scale, WIDTH / 2f, HEIGHT / 2f)
        canvas.drawBitmap(slide, matrix, paint)
    }

    private fun writeYuv(argb: IntArray, image: Image, row: ByteArray) {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuf = yPlane.buffer
        val yRow = yPlane.rowStride
        val yPix = yPlane.pixelStride
        for (j in 0 until HEIGHT) {
            val base = j * WIDTH
            if (yPix == 1) {
                for (i in 0 until WIDTH) {
                    val c = argb[base + i]
                    row[i] = luma(c).toByte()
                }
                yBuf.position(j * yRow)
                yBuf.put(row, 0, WIDTH)
            } else {
                for (i in 0 until WIDTH) yBuf.put(j * yRow + i * yPix, luma(argb[base + i]).toByte())
            }
        }
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val uRow = uPlane.rowStride
        val vRow = vPlane.rowStride
        val uPix = uPlane.pixelStride
        val vPix = vPlane.pixelStride
        for (j in 0 until HEIGHT / 2) {
            val base = (j * 2) * WIDTH
            for (i in 0 until WIDTH / 2) {
                val c = argb[base + i * 2]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                uBuf.put(j * uRow + i * uPix, u.coerceIn(0, 255).toByte())
                vBuf.put(j * vRow + i * vPix, v.coerceIn(0, 255).toByte())
            }
        }
    }

    private fun luma(c: Int): Int {
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        return (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
    }

    /** Copies [video] into the shared Movies/SuvMusic folder; returns where it was saved, or null. */
    suspend fun saveToGallery(context: Context, video: File, year: Int): Uri? = withContext(Dispatchers.IO) {
        val name = "SuvMusic_Recap_${year}_${System.currentTimeMillis() / 1000}.mp4"
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SuvMusic")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
                resolver.openOutputStream(uri)?.use { out -> video.inputStream().use { it.copyTo(out) } }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: return@runCatching null
                val file = File(dir, name)
                video.copyTo(file, overwrite = true)
                Uri.fromFile(file)
            }
        }.getOrNull()
    }

    fun shareUri(context: Context, video: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.provider", video)
}
