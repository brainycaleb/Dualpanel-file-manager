package com.example.data.media

import android.content.Context
import android.net.Uri
import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Free-licensed (LGPL v3.0) FFmpeg 6.1 video engine integration backed by ffmpeg-kit-16kb.
 * Provides deep FFprobe stream inspection, smart lossless remux / AAC audio compatibility
 * fallback, hardware/LGPL software filter rendering (YADIF deinterlace, hqdn3d denoise,
 * eq tone/contrast/saturation, unsharp detail enhancement, 10-bit -> 8-bit yuv420p),
 * clip export fallback, and frame-accurate PNG frame capture.
 */
object FfmpegVideoEngine {

    private const val TAG = "FfmpegVideoEngine"
    const val LICENSE_LABEL = "LGPL-3.0 (Free / Non-GPL)"
    const val ARTIFACT_LABEL = "FFmpeg 6.1.1 (16KB aligned)"

    enum class FfmpegRenderPreset(val label: String, val subtitle: String) {
        NATIVE_DIRECT("Native Direct", "Zero-overhead Media3 GPU path + live GL tuning"),
        COMPAT_REMUX("FFmpeg Compat", "Fast stream-copy video & transcode exotic audio to AAC"),
        CINEMA_SHARP("Cinema Sharp", "Unsharp crispness + rich contrast & color boost"),
        DEINTERLACE_YADIF("Deinterlace (YADIF)", "Adaptive field deinterlacing for broadcast/DVD streams"),
        CLEAN_DENOISE("Clean Denoise", "Spatial/temporal hqdn3d noise & grain reduction"),
        TEN_BIT_TO_8BIT("10-bit → 8-bit", "Normalize 10-bit/exotic pixel formats to yuv420p MP4")
    }

    data class VideoRenderTuning(
        val preset: FfmpegRenderPreset = FfmpegRenderPreset.NATIVE_DIRECT,
        /** -0.35f .. +0.35f (0f = neutral) */
        val brightness: Float = 0f,
        /** 0.6f .. 1.6f (1f = neutral) */
        val contrast: Float = 1f,
        /** 0.0f .. 1.8f (1f = neutral) */
        val saturation: Float = 1f,
        /** 0.0f .. 1.0f (0f = off) */
        val sharpen: Float = 0f,
        val deinterlace: Boolean = false
    ) {
        val hasVisualAdjustments: Boolean
            get() = abs(brightness) > 0.015f ||
                abs(contrast - 1f) > 0.02f ||
                abs(saturation - 1f) > 0.02f ||
                sharpen > 0.03f ||
                deinterlace ||
                preset != FfmpegRenderPreset.NATIVE_DIRECT

        val requiresFfmpegVideoTranscode: Boolean
            get() = preset == FfmpegRenderPreset.CINEMA_SHARP ||
                preset == FfmpegRenderPreset.DEINTERLACE_YADIF ||
                preset == FfmpegRenderPreset.CLEAN_DENOISE ||
                preset == FfmpegRenderPreset.TEN_BIT_TO_8BIT ||
                sharpen > 0.03f ||
                deinterlace ||
                abs(brightness) > 0.015f ||
                abs(contrast - 1f) > 0.02f ||
                abs(saturation - 1f) > 0.02f
    }

    data class FfmpegRuntimeInfo(
        val available: Boolean,
        val ffmpegVersion: String,
        val license: String = LICENSE_LABEL,
        val artifact: String = ARTIFACT_LABEL
    )

    data class FfmpegProbeInfo(
        val formatName: String = "unknown",
        val videoCodec: String = "unknown",
        val pixelFormat: String = "unknown",
        val bitDepth: Int = 8,
        val width: Int = 0,
        val height: Int = 0,
        val colorSpace: String = "unknown",
        val colorTransfer: String = "unknown",
        val fieldOrder: String = "progressive",
        val isInterlaced: Boolean = false,
        val audioCodec: String = "unknown",
        val audioSampleRateHz: Int = 0,
        val audioChannels: Int = 0,
        val subtitleStreams: Int = 0,
        val bitrateKbps: Long = -1L,
        val durationMs: Long = 0L,
        val requiresCompatibilityPipeline: Boolean = false,
        val compatibilityReason: String? = null
    )

    data class FfmpegRenderResult(
        val outputFile: File,
        val modeDescription: String,
        val usedStreamCopy: Boolean
    )

    fun getRuntimeInfo(): FfmpegRuntimeInfo {
        val version = runCatching { FFmpegKitConfig.getFFmpegVersion() }.getOrNull()
        val available = !version.isNullOrBlank()
        return FfmpegRuntimeInfo(
            available = available,
            ffmpegVersion = version?.takeIf { it.isNotBlank() } ?: "6.1.1 (native standby)"
        )
    }

    fun resolveInputSpec(context: Context, uri: Uri): String? {
        return when (uri.scheme?.lowercase(Locale.ROOT)) {
            "file" -> uri.path?.takeIf { it.isNotBlank() }
            "content" -> runCatching { FFmpegKitConfig.getSafParameterForRead(context, uri) }.getOrNull()
            else -> uri.toString().takeIf { it.isNotBlank() }
        }
    }

    fun requiresCompatibilityPipeline(
        formatName: String,
        videoCodec: String,
        audioCodec: String,
        pixelFormat: String,
        isInterlaced: Boolean
    ): Pair<Boolean, String?> {
        val fmt = formatName.lowercase(Locale.ROOT)
        val vc = videoCodec.lowercase(Locale.ROOT)
        val ac = audioCodec.lowercase(Locale.ROOT)
        val pix = pixelFormat.lowercase(Locale.ROOT)

        val unsupportedAudio = ac in setOf("ac3", "eac3", "dts", "dca", "truehd", "mlp", "wmav1", "wmav2", "wmapro", "mp2", "pcm_bluray")
        val legacyContainer = listOf("avi", "asf", "flv", "mpegts", "mpeg", "vob", "rm", "mxf").any { fmt.contains(it) }
        val legacyVideo = vc in setOf("mpeg2video", "msmpeg4v3", "wmv1", "wmv2", "wmv3", "vc1", "flv1", "rv40", "h263", "theora")
        val tenBit = pix.contains("10le") || pix.contains("10be") || pix.contains("p010")

        return when {
            legacyVideo -> true to "Legacy video codec ($videoCodec) suited for FFmpeg render"
            isInterlaced -> true to "Interlaced stream detected — FFmpeg YADIF deinterlace recommended"
            unsupportedAudio -> true to "Audio codec ($audioCodec) benefits from FFmpeg AAC compat remux"
            legacyContainer -> true to "Container ($formatName) works best via FFmpeg MP4 remux"
            tenBit -> true to "10-bit pixel format ($pixelFormat) detected"
            else -> false to null
        }
    }

    fun isVideoCodecMp4StreamCopyCompatible(videoCodec: String): Boolean {
        val vc = videoCodec.lowercase(Locale.ROOT)
        return vc in setOf("h264", "avc", "hevc", "h265", "vp9", "av1", "mpeg4")
    }

    fun buildVideoFilterChain(tuning: VideoRenderTuning): String? {
        val filters = mutableListOf<String>()

        if (tuning.deinterlace || tuning.preset == FfmpegRenderPreset.DEINTERLACE_YADIF) {
            filters += "yadif=mode=send_frame:parity=auto:deint=all"
        }
        if (tuning.preset == FfmpegRenderPreset.CLEAN_DENOISE) {
            filters += "hqdn3d=1.6:1.6:6:6"
        }

        val effectiveContrast = when (tuning.preset) {
            FfmpegRenderPreset.CINEMA_SHARP -> (tuning.contrast * 1.07f).coerceIn(0.5f, 2.0f)
            else -> tuning.contrast.coerceIn(0.5f, 2.0f)
        }
        val effectiveSaturation = when (tuning.preset) {
            FfmpegRenderPreset.CINEMA_SHARP -> (tuning.saturation * 1.12f).coerceIn(0.0f, 2.5f)
            else -> tuning.saturation.coerceIn(0.0f, 2.5f)
        }
        val effectiveBrightness = tuning.brightness.coerceIn(-0.5f, 0.5f)

        if (abs(effectiveBrightness) > 0.01f ||
            abs(effectiveContrast - 1f) > 0.01f ||
            abs(effectiveSaturation - 1f) > 0.01f
        ) {
            filters += String.format(
                Locale.US,
                "eq=brightness=%.3f:contrast=%.3f:saturation=%.3f",
                effectiveBrightness,
                effectiveContrast,
                effectiveSaturation
            )
        }

        val effectiveSharpen = when (tuning.preset) {
            FfmpegRenderPreset.CINEMA_SHARP -> tuning.sharpen.coerceAtLeast(0.45f)
            else -> tuning.sharpen
        }.coerceIn(0f, 1.5f)

        if (effectiveSharpen > 0.02f) {
            val amount = (0.35f + effectiveSharpen * 1.25f).coerceIn(0.35f, 1.65f)
            filters += String.format(Locale.US, "unsharp=5:5:%.2f:5:5:0.0", amount)
        }

        if (tuning.preset == FfmpegRenderPreset.TEN_BIT_TO_8BIT || filters.isNotEmpty()) {
            filters += "format=yuv420p"
        }

        return filters.takeIf { it.isNotEmpty() }?.joinToString(",")
    }

    fun buildRemuxArguments(
        inputSpec: String,
        outputPath: String,
        copyVideo: Boolean = true,
        transcodeAudioToAac: Boolean = true
    ): Array<String> {
        val args = mutableListOf(
            "-y",
            "-hide_banner",
            "-threads", "0",
            "-analyzeduration", "2000000",
            "-probesize", "2000000",
            "-fflags", "+genpts",
            "-i", inputSpec,
            "-map", "0:v:0?",
            "-map", "0:a:0?"
        )
        if (copyVideo) {
            args += listOf("-c:v", "copy")
        } else {
            args += listOf("-c:v", "mpeg4", "-q:v", "3", "-pix_fmt", "yuv420p")
        }
        if (transcodeAudioToAac) {
            args += listOf("-c:a", "aac", "-ac", "2", "-b:a", "224k")
        } else {
            args += listOf("-c:a", "copy")
        }
        args += listOf("-movflags", "+faststart", outputPath)
        return args.toTypedArray()
    }

    fun buildRenderArguments(
        inputSpec: String,
        outputPath: String,
        filterChain: String?,
        useHardwareEncoder: Boolean
    ): Array<String> {
        val args = mutableListOf(
            "-y",
            "-hide_banner",
            "-threads", "0",
            "-analyzeduration", "2000000",
            "-probesize", "2000000",
            "-fflags", "+genpts",
            "-i", inputSpec,
            "-map", "0:v:0?",
            "-map", "0:a:0?"
        )
        if (!filterChain.isNullOrBlank()) {
            args += listOf("-vf", filterChain)
        }
        if (useHardwareEncoder) {
            args += listOf("-c:v", "h264_mediacodec", "-b:v", "6M", "-tag:v", "avc1", "-pix_fmt", "yuv420p")
        } else {
            // Free LGPL software MPEG-4 Part 2 fallback when MediaCodec encoder cannot handle source dims/fps
            args += listOf("-c:v", "mpeg4", "-q:v", "3", "-pix_fmt", "yuv420p")
        }
        args += listOf("-c:a", "aac", "-ac", "2", "-b:a", "224k", "-movflags", "+faststart", outputPath)
        return args.toTypedArray()
    }

    fun buildClipArguments(
        inputSpec: String,
        outputPath: String,
        startMs: Long,
        endMs: Long,
        filterChain: String?,
        useHardwareEncoder: Boolean,
        streamCopyWhenNoFilter: Boolean
    ): Array<String> {
        val startSec = formatTimeSeconds(startMs.coerceAtLeast(0L))
        val durMs = (endMs - startMs).coerceAtLeast(250L)
        val durSec = formatTimeSeconds(durMs)

        val args = mutableListOf(
            "-y",
            "-hide_banner",
            "-threads", "0",
            "-analyzeduration", "2000000",
            "-probesize", "2000000",
            "-ss", startSec,
            "-i", inputSpec,
            "-t", durSec,
            "-map", "0:v:0?",
            "-map", "0:a:0?"
        )
        if (!filterChain.isNullOrBlank()) {
            args += listOf("-vf", filterChain)
        }
        when {
            filterChain.isNullOrBlank() && streamCopyWhenNoFilter -> {
                args += listOf("-c:v", "copy", "-c:a", "aac", "-ac", "2", "-b:a", "192k")
            }
            useHardwareEncoder -> {
                args += listOf("-c:v", "h264_mediacodec", "-b:v", "6M", "-tag:v", "avc1", "-pix_fmt", "yuv420p", "-c:a", "aac", "-ac", "2", "-b:a", "192k")
            }
            else -> {
                args += listOf("-c:v", "mpeg4", "-q:v", "3", "-pix_fmt", "yuv420p", "-c:a", "aac", "-ac", "2", "-b:a", "192k")
            }
        }
        args += listOf("-movflags", "+faststart", outputPath)
        return args.toTypedArray()
    }

    fun buildFrameCaptureArguments(
        inputSpec: String,
        outputPngPath: String,
        positionMs: Long,
        filterChain: String?
    ): Array<String> {
        val args = mutableListOf(
            "-y",
            "-hide_banner",
            "-threads", "0",
            "-ss", formatTimeSeconds(positionMs.coerceAtLeast(0L)),
            "-i", inputSpec
        )
        if (!filterChain.isNullOrBlank()) {
            args += listOf("-vf", filterChain)
        }
        args += listOf("-frames:v", "1", "-q:v", "2", outputPngPath)
        return args.toTypedArray()
    }

    fun formatTimeSeconds(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val totalSec = safeMs / 1000.0
        return String.format(Locale.US, "%.3f", totalSec)
    }

    suspend fun probeMedia(context: Context, uri: Uri): FfmpegProbeInfo? = withContext(Dispatchers.IO) {
        val inputSpec = resolveInputSpec(context, uri) ?: return@withContext null
        runCatching {
            val session = FFprobeKit.getMediaInformation(inputSpec)
            val info = session.mediaInformation ?: return@runCatching null
            val streams = info.streams.orEmpty()
            val vStream = streams.firstOrNull { it.type.equals("video", ignoreCase = true) }
            val aStream = streams.firstOrNull { it.type.equals("audio", ignoreCase = true) }
            val subCount = streams.count { it.type.equals("subtitle", ignoreCase = true) }

            val fmtName = info.format.orEmpty().ifBlank { "unknown" }
            val vCodec = vStream?.codec.orEmpty().ifBlank { "unknown" }
            val aCodec = aStream?.codec.orEmpty().ifBlank { "none" }
            val props = vStream?.allProperties
            val pixFmt = props?.optString("pix_fmt").orEmpty().ifBlank { "yuv420p" }
            val colorSpace = props?.optString("color_space").orEmpty().ifBlank { "auto" }
            val colorTransfer = props?.optString("color_transfer").orEmpty().ifBlank { "auto" }
            val fieldOrder = props?.optString("field_order").orEmpty().ifBlank { "progressive" }
            val isInterlaced = fieldOrder in setOf("tt", "bb", "tb", "bt")
            val bitDepth = when {
                pixFmt.contains("12") -> 12
                pixFmt.contains("10") || pixFmt.contains("p010") -> 10
                else -> 8
            }
            val width = vStream?.width?.toInt() ?: 0
            val height = vStream?.height?.toInt() ?: 0
            val sampleRate = aStream?.sampleRate?.toIntOrNull() ?: 0
            val channels = aStream?.allProperties?.optInt("channels", 0) ?: 0
            val durMs = ((info.duration?.toDoubleOrNull() ?: 0.0) * 1000.0).toLong().coerceAtLeast(0L)
            val brKbps = (info.bitrate?.toDoubleOrNull()?.div(1000.0))?.toLong() ?: -1L

            val (needsCompat, reason) = requiresCompatibilityPipeline(
                formatName = fmtName,
                videoCodec = vCodec,
                audioCodec = aCodec,
                pixelFormat = pixFmt,
                isInterlaced = isInterlaced
            )

            FfmpegProbeInfo(
                formatName = fmtName,
                videoCodec = vCodec,
                pixelFormat = pixFmt,
                bitDepth = bitDepth,
                width = width,
                height = height,
                colorSpace = colorSpace,
                colorTransfer = colorTransfer,
                fieldOrder = fieldOrder,
                isInterlaced = isInterlaced,
                audioCodec = aCodec,
                audioSampleRateHz = sampleRate,
                audioChannels = channels,
                subtitleStreams = subCount,
                bitrateKbps = brKbps,
                durationMs = durMs,
                requiresCompatibilityPipeline = needsCompat,
                compatibilityReason = reason
            )
        }.onFailure { err ->
            Log.w(TAG, "FFprobe probe failed: ${err.message}")
        }.getOrNull()
    }

    suspend fun renderMediaForPlayback(
        context: Context,
        uri: Uri,
        cacheKey: String,
        durationHintMs: Long,
        tuning: VideoRenderTuning,
        probeInfo: FfmpegProbeInfo?,
        onProgress: (Float, String) -> Unit,
        onSessionCreated: (FFmpegSession) -> Unit = {}
    ): Result<FfmpegRenderResult> = withContext(Dispatchers.IO) {
        val inputSpec = resolveInputSpec(context, uri)
            ?: return@withContext Result.failure(IllegalArgumentException("Unsupported video source for FFmpeg"))

        val cacheDir = File(context.cacheDir, "ffmpeg_render_cache").apply { mkdirs() }
        pruneRenderCache(cacheDir, maxFiles = 3)

        val filterChain = buildVideoFilterChain(tuning)
        val totalMs = (probeInfo?.durationMs?.takeIf { it > 0L } ?: durationHintMs).coerceAtLeast(1L)
        val signature = "${cacheKey}_${tuning.preset.name}_${(tuning.brightness * 100).roundToInt()}_${(tuning.contrast * 100).roundToInt()}_${(tuning.saturation * 100).roundToInt()}_${(tuning.sharpen * 100).roundToInt()}_${tuning.deinterlace}"
        val outFile = File(cacheDir, "ffmpeg_${signature.hashCode()}.mp4")
        if (outFile.exists() && outFile.length() > 16_384L) {
            onProgress(1f, "Loaded cached FFmpeg render")
            return@withContext Result.success(
                FfmpegRenderResult(
                    outputFile = outFile,
                    modeDescription = "${tuning.preset.label} (cached)",
                    usedStreamCopy = !tuning.requiresFfmpegVideoTranscode
                )
            )
        }

        // Fast path: stream copy video + AAC audio when no video pixel filter is needed and codec is MP4-safe
        val canStreamCopyVideo = !tuning.requiresFfmpegVideoTranscode &&
            (probeInfo == null || isVideoCodecMp4StreamCopyCompatible(probeInfo.videoCodec)) &&
            probeInfo?.isInterlaced != true

        if (canStreamCopyVideo) {
            onProgress(0.05f, "FFmpeg remuxing stream & converting audio to AAC…")
            val remuxArgs = buildRemuxArguments(
                inputSpec = inputSpec,
                outputPath = outFile.absolutePath,
                copyVideo = true,
                transcodeAudioToAac = true
            )
            val remuxCode = executeAsyncAwait(
                args = remuxArgs,
                totalDurationMs = totalMs,
                phaseLabel = "FFmpeg Compat Remux",
                onProgress = onProgress,
                onSessionCreated = onSessionCreated
            )
            if (ReturnCode.isSuccess(remuxCode) && outFile.exists() && outFile.length() > 8_192L) {
                return@withContext Result.success(
                    FfmpegRenderResult(
                        outputFile = outFile,
                        modeDescription = "FFmpeg Compat Remux (Lossless Video + AAC)",
                        usedStreamCopy = true
                    )
                )
            }
            outFile.delete()
        }

        // Full video filter / software decode -> MediaCodec H.264 render first
        onProgress(0.05f, "FFmpeg rendering video frames (MediaCodec H.264)…")
        val hwArgs = buildRenderArguments(
            inputSpec = inputSpec,
            outputPath = outFile.absolutePath,
            filterChain = filterChain,
            useHardwareEncoder = true
        )
        val hwCode = executeAsyncAwait(
            args = hwArgs,
            totalDurationMs = totalMs,
            phaseLabel = "FFmpeg ${tuning.preset.label}",
            onProgress = onProgress,
            onSessionCreated = onSessionCreated
        )
        if (ReturnCode.isSuccess(hwCode) && outFile.exists() && outFile.length() > 8_192L) {
            return@withContext Result.success(
                FfmpegRenderResult(
                    outputFile = outFile,
                    modeDescription = "FFmpeg ${tuning.preset.label} (H.264)",
                    usedStreamCopy = false
                )
            )
        }
        if (ReturnCode.isCancel(hwCode)) {
            outFile.delete()
            return@withContext Result.failure(IllegalStateException("FFmpeg render cancelled"))
        }
        outFile.delete()

        // Pure free-licensed LGPL software render fallback (MPEG-4 Part 2)
        onProgress(0.05f, "FFmpeg software rendering (LGPL MPEG-4)…")
        val swArgs = buildRenderArguments(
            inputSpec = inputSpec,
            outputPath = outFile.absolutePath,
            filterChain = filterChain,
            useHardwareEncoder = false
        )
        val swSessionResult = executeAsyncAwaitDetailed(
            args = swArgs,
            totalDurationMs = totalMs,
            phaseLabel = "FFmpeg Software Render",
            onProgress = onProgress,
            onSessionCreated = onSessionCreated
        )
        if (ReturnCode.isSuccess(swSessionResult.first) && outFile.exists() && outFile.length() > 8_192L) {
            return@withContext Result.success(
                FfmpegRenderResult(
                    outputFile = outFile,
                    modeDescription = "FFmpeg ${tuning.preset.label} (LGPL SW)",
                    usedStreamCopy = false
                )
            )
        }
        outFile.delete()
        Result.failure(
            IllegalStateException(
                swSessionResult.second.ifBlank { "FFmpeg could not render this media stream" }
            )
        )
    }

    suspend fun exportClip(
        context: Context,
        uri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        tuning: VideoRenderTuning,
        onProgress: (Float) -> Unit,
        onSessionCreated: (FFmpegSession) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val inputSpec = resolveInputSpec(context, uri)
            ?: return@withContext Result.failure(IllegalArgumentException("Unsupported video source"))
        outputFile.parentFile?.mkdirs()

        val filterChain = buildVideoFilterChain(tuning)
        val clipDurationMs = (endMs - startMs).coerceAtLeast(250L)

        // Try stream copy first if no filter is needed, then H.264 MediaCodec, then LGPL MPEG-4
        val attempts = buildList {
            if (filterChain == null) {
                add(buildClipArguments(inputSpec, outputFile.absolutePath, startMs, endMs, null, useHardwareEncoder = false, streamCopyWhenNoFilter = true))
            }
            add(buildClipArguments(inputSpec, outputFile.absolutePath, startMs, endMs, filterChain, useHardwareEncoder = true, streamCopyWhenNoFilter = false))
            add(buildClipArguments(inputSpec, outputFile.absolutePath, startMs, endMs, filterChain, useHardwareEncoder = false, streamCopyWhenNoFilter = false))
        }

        var lastError = "FFmpeg clip export failed"
        for (args in attempts) {
            outputFile.delete()
            val (code, errMsg) = executeAsyncAwaitDetailed(
                args = args,
                totalDurationMs = clipDurationMs,
                phaseLabel = "FFmpeg Export",
                onProgress = { p, _ -> onProgress(p) },
                onSessionCreated = onSessionCreated
            )
            if (ReturnCode.isSuccess(code) && outputFile.exists() && outputFile.length() > 4_096L) {
                onProgress(1f)
                return@withContext Result.success(outputFile)
            }
            if (ReturnCode.isCancel(code)) {
                outputFile.delete()
                return@withContext Result.failure(IllegalStateException("Clip export cancelled"))
            }
            if (errMsg.isNotBlank()) lastError = errMsg
        }
        outputFile.delete()
        Result.failure(IllegalStateException(lastError))
    }

    suspend fun captureFramePng(
        context: Context,
        uri: Uri,
        positionMs: Long,
        outputPngFile: File,
        tuning: VideoRenderTuning
    ): Result<File> = withContext(Dispatchers.IO) {
        val inputSpec = resolveInputSpec(context, uri)
            ?: return@withContext Result.failure(IllegalArgumentException("Unsupported video source"))
        outputPngFile.parentFile?.mkdirs()
        val filterChain = buildVideoFilterChain(tuning)
        val args = buildFrameCaptureArguments(
            inputSpec = inputSpec,
            outputPngPath = outputPngFile.absolutePath,
            positionMs = positionMs,
            filterChain = filterChain
        )
        val (code, errMsg) = executeAsyncAwaitDetailed(
            args = args,
            totalDurationMs = 1000L,
            phaseLabel = "FFmpeg Frame Capture",
            onProgress = { _, _ -> }
        )
        if (ReturnCode.isSuccess(code) && outputPngFile.exists() && outputPngFile.length() > 512L) {
            Result.success(outputPngFile)
        } else {
            outputPngFile.delete()
            Result.failure(IllegalStateException(errMsg.ifBlank { "Frame capture failed" }))
        }
    }

    private suspend fun executeAsyncAwait(
        args: Array<String>,
        totalDurationMs: Long,
        phaseLabel: String,
        onProgress: (Float, String) -> Unit,
        onSessionCreated: (FFmpegSession) -> Unit = {}
    ): ReturnCode? = executeAsyncAwaitDetailed(args, totalDurationMs, phaseLabel, onProgress, onSessionCreated).first

    private suspend fun executeAsyncAwaitDetailed(
        args: Array<String>,
        totalDurationMs: Long,
        phaseLabel: String,
        onProgress: (Float, String) -> Unit,
        onSessionCreated: (FFmpegSession) -> Unit = {}
    ): Pair<ReturnCode?, String> = suspendCancellableCoroutine { cont ->
        val safeTotal = totalDurationMs.coerceAtLeast(1L).toFloat()
        var sessionRef: FFmpegSession? = null
        val session = try {
            FFmpegKit.executeWithArgumentsAsync(
                args,
                { completed ->
                    val tailErr = completed.failStackTrace
                        ?: completed.allLogsAsString?.lines()?.takeLast(3)?.joinToString(" ")
                        ?: ""
                    if (cont.isActive) {
                        cont.resume(completed.returnCode to tailErr.trim())
                    }
                },
                { /* log output captured in session */ },
                { stats ->
                    val pct = (stats.time.toFloat() / safeTotal).coerceIn(0.02f, 0.99f)
                    val speed = if (stats.speed > 0.0) String.format(Locale.US, " • %.1fx", stats.speed) else ""
                    onProgress(pct, "$phaseLabel ${(pct * 100).roundToInt()}%$speed")
                }
            )
        } catch (t: Throwable) {
            if (cont.isActive) {
                cont.resume(null to (t.message ?: "FFmpeg runtime unavailable"))
            }
            return@suspendCancellableCoroutine
        }
        sessionRef = session
        onSessionCreated(session)
        cont.invokeOnCancellation {
            runCatching { sessionRef?.let { FFmpegKit.cancel(it.sessionId) } }
        }
    }

    private fun pruneRenderCache(cacheDir: File, maxFiles: Int) {
        runCatching {
            val files = cacheDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()
            files.drop(maxFiles).forEach { it.delete() }
        }
    }
}
