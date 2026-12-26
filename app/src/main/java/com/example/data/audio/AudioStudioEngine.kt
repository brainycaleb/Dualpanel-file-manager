package com.example.data.audio

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

enum class AudioConvertPreset(
    val id: String,
    val label: String,
    val extension: String,
    val mimeType: String,
    val bitrateBps: Int,
    val subtitle: String
) {
    AAC_320("aac_320", "M4A / AAC High (320 kbps)", "m4a", MimeTypes.AUDIO_AAC, 320_000, "Mastering quality stereo"),
    AAC_192("aac_192", "M4A / AAC Standard (192 kbps)", "m4a", MimeTypes.AUDIO_AAC, 192_000, "Balanced size & clarity"),
    AAC_128("aac_128", "M4A / AAC Compact (128 kbps)", "m4a", MimeTypes.AUDIO_AAC, 128_000, "Everyday portable listening"),
    AAC_64("aac_64", "M4A / Voice & Podcast (64 kbps)", "m4a", MimeTypes.AUDIO_AAC, 64_000, "Small speech & audiobook files"),
    AMR_WB("amr_wb", "3GP / AMR-WB Voice", "3gp", MimeTypes.AUDIO_AMR_WB, 23_850, "Ultra-compact voice recording")
}

/**
 * Real Media3 Transformer engine for audio trimming and format conversion presets.
 */
object AudioStudioEngine {

    @OptIn(UnstableApi::class)
    suspend fun trimAndConvert(
        context: Context,
        sourceUri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        preset: AudioConvertPreset,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.Main.immediate) {
        val startedAt = System.currentTimeMillis()
        var tempFile: File? = null
        try {
            val parent = outputFile.parentFile
            if (parent != null && !parent.exists()) parent.mkdirs()
            val candidateTmp = File(parent ?: context.cacheDir, ".${outputFile.name}.${startedAt}.tmp")
            if (candidateTmp.exists()) candidateTmp.delete()
            tempFile = candidateTmp

            OperationLog.action(
                "AUDIO_STUDIO",
                "Trim/convert started: ${outputFile.name}",
                "preset=${preset.id} range=${startMs}ms..${endMs}ms"
            )

            val itemBuilder = MediaItem.Builder().setUri(sourceUri)
            if (endMs > startMs + 100L) {
                itemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs.coerceAtLeast(0L))
                        .setEndPositionMs(endMs)
                        .build()
                )
            }
            val editedItem = EditedMediaItem.Builder(itemBuilder.build())
                .setRemoveVideo(true)
                .build()

            var completed = false
            val transformer = Transformer.Builder(context.applicationContext)
                .setAudioMimeType(preset.mimeType)
                .build()
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            val holder = ProgressHolder()
            lateinit var tick: Runnable

            val res = suspendCancellableCoroutine<Result<File>> { cont ->
                tick = object : Runnable {
                    override fun run() {
                        if (completed || !cont.isActive) return
                        if (runCatching { transformer.getProgress(holder) }.getOrDefault(Transformer.PROGRESS_STATE_UNAVAILABLE) ==
                            Transformer.PROGRESS_STATE_AVAILABLE
                        ) {
                            onProgress((holder.progress / 100f).coerceIn(0f, 1f))
                        }
                        handler.postDelayed(this, 180L)
                    }
                }

                transformer.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        completed = true
                        handler.removeCallbacks(tick)
                        val finalizeResult = runCatching {
                            if (outputFile.exists() && !candidateTmp.renameTo(outputFile)) {
                                outputFile.delete()
                                if (!candidateTmp.renameTo(outputFile)) {
                                    candidateTmp.copyTo(outputFile, overwrite = true)
                                    candidateTmp.delete()
                                }
                            } else if (!outputFile.exists() && !candidateTmp.renameTo(outputFile)) {
                                candidateTmp.copyTo(outputFile, overwrite = true)
                                candidateTmp.delete()
                            }
                            outputFile
                        }
                        finalizeResult.onSuccess {
                            onProgress(1f)
                            OperationLog.info(
                                "AUDIO_STUDIO",
                                "Trim/convert completed: ${it.name}",
                                "size=${it.length()}B elapsed=${System.currentTimeMillis() - startedAt}ms"
                            )
                        }.onFailure { err ->
                            OperationLog.error("AUDIO_STUDIO", "Failed to finalize ${outputFile.name}", throwable = err, detail = err.message)
                        }
                        if (cont.isActive) cont.resume(finalizeResult)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        completed = true
                        handler.removeCallbacks(tick)
                        runCatching { candidateTmp.delete() }
                        OperationLog.error(
                            "AUDIO_STUDIO",
                            "Trim/convert failed: ${outputFile.name}",
                            throwable = exportException,
                            detail = "errorCode=${exportException.errorCodeName}"
                        )
                        if (cont.isActive) cont.resume(Result.failure(exportException))
                    }
                })
                cont.invokeOnCancellation {
                    completed = true
                    handler.removeCallbacks(tick)
                    runCatching { transformer.cancel() }
                    runCatching { candidateTmp.delete() }
                    OperationLog.warn("AUDIO_STUDIO", "Trim/convert cancelled: ${outputFile.name}")
                }
                transformer.start(editedItem, candidateTmp.absolutePath)
                handler.postDelayed(tick, 180L)
            }
            res
        } catch (e: Exception) {
            runCatching { tempFile?.delete() }
            OperationLog.error("AUDIO_STUDIO", "Trim/convert exception: ${outputFile.name}", throwable = e, detail = e.message)
            Result.failure(e)
        }
    }
}
