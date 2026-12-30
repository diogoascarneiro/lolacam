package com.lolacam

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.DefaultVideoFrameProcessor
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/** Bakes the look into a recorded video with [LookEffect]. The date stamp is photo-only. */
object VideoProcessor {
    private const val PROGRESS_POLL_MS = 200L
    private const val OUTPUT_PREFIX = "lolacam_out_"

    /** Video encoders are happiest with sides that are multiples of this. */
    private const val ENCODER_BLOCK = 16

    suspend fun render(context: Context, input: File, params: EditParams, onProgress: (Float) -> Unit): File {
        val (width, height) = withContext(Dispatchers.IO) { uprightSize(input) }
        val look = withContext(Dispatchers.Default) {
            val layout = videoLayout(width, height, params.frame)
            LookEffect(
                colorMatrix = params.filter.matrix4x4ColumnMajor(params.filterStrength),
                leak = Processor.leakLayer(layout.photoWidth, layout.photoHeight, params),
                cover = Processor.coverLayer(layout.photoWidth, layout.photoHeight, params),
                frame = Processor.frameLayer(layout, params),
                layout = layout,
                grain = params.grain,
            )
        }
        val edited = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(input)))
            .setEffects(Effects(emptyList(), ImmutableList.of<Effect>(look)))
            .build()
        val output = File(context.cacheDir, "$OUTPUT_PREFIX${System.currentTimeMillis()}.mp4")

        return withContext(Dispatchers.Main) { export(context, edited, output, onProgress) }
    }

    /** The photo's frame layout, shrunk so a framed clip is no longer than the recording. */
    private fun videoLayout(width: Int, height: Int, frame: FrameStyle): FrameLayout {
        val full = Processor.frameLayout(width, height, frame)
        if (frame == FrameStyle.None) return full
        val scale = maxOf(width, height).toFloat() / maxOf(full.width, full.height)
        fun scaled(value: Int) = (value * scale).roundToInt()
        fun block(value: Int) = (value * scale / ENCODER_BLOCK).roundToInt() * ENCODER_BLOCK
        val outputWidth = block(full.width)
        val outputHeight = block(full.height)
        return FrameLayout(
            width = outputWidth,
            height = outputHeight,
            photoLeft = scaled(full.photoLeft),
            photoTop = scaled(full.photoTop),
            photoWidth = scaled(full.photoWidth).coerceAtMost(outputWidth - scaled(full.photoLeft)),
            photoHeight = scaled(full.photoHeight).coerceAtMost(outputHeight - scaled(full.photoTop)),
        )
    }

    private suspend fun export(context: Context, item: EditedMediaItem, output: File, onProgress: (Float) -> Unit): File = coroutineScope {
        var transformerInUse: Transformer? = null
        val poller = launch {
            val holder = ProgressHolder()
            while (true) {
                delay(PROGRESS_POLL_MS)
                if (transformerInUse?.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(holder.progress / 100f)
                }
            }
        }
        val result = suspendCancellableCoroutine { continuation ->
            // The film matrices are tuned on gamma-encoded pixels, like photos. Linear light crushes the shadows.
            val frameProcessor = DefaultVideoFrameProcessor.Factory.Builder()
                .setSdrWorkingColorSpace(DefaultVideoFrameProcessor.WORKING_COLOR_SPACE_ORIGINAL)
                .build()
            val transformer = Transformer.Builder(context)
                .setVideoFrameProcessorFactory(frameProcessor)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(
                    object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            continuation.resume(output)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            continuation.resumeWithException(exportException)
                        }
                    },
                )
                .build()
            continuation.invokeOnCancellation { transformer.cancel() }
            transformerInUse = transformer
            transformer.start(item, output.absolutePath)
        }
        poller.cancel()
        result
    }

    fun deleteHalfDoneFiles(context: Context) {
        context.cacheDir.listFiles { file -> file.name.startsWith(OUTPUT_PREFIX) }?.forEach { it.delete() }
    }

    fun isPlayable(file: File): Boolean = runCatching { uprightSize(file).first > 0 }.getOrDefault(false)

    /** Width and height as the viewer sees them, after the recorder's rotation flag. */
    private fun uprightSize(file: File): Pair<Int, Int> {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            fun field(key: Int) = retriever.extractMetadata(key)?.toIntOrNull() ?: 0
            val width = field(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val height = field(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            val rotation = field(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            return if (rotation == 90 || rotation == 270) height to width else width to height
        } finally {
            retriever.release()
        }
    }
}
