package com.example

import com.example.data.media.FfmpegVideoEngine
import com.example.data.media.FfmpegVideoEngine.FfmpegRenderPreset
import com.example.data.media.FfmpegVideoEngine.VideoRenderTuning
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FfmpegVideoEngineTest {

    @Test
    fun `neutral native tuning produces no FFmpeg filter chain`() {
        val tuning = VideoRenderTuning()
        assertFalse(tuning.hasVisualAdjustments)
        assertFalse(tuning.requiresFfmpegVideoTranscode)
        assertNull(FfmpegVideoEngine.buildVideoFilterChain(tuning))
    }

    @Test
    fun `cinema sharp and yadif deinterlace presets build valid libavfilter chain`() {
        val tuning = VideoRenderTuning(
            preset = FfmpegRenderPreset.CINEMA_SHARP,
            brightness = 0.08f,
            contrast = 1.15f,
            saturation = 1.10f,
            sharpen = 0.60f,
            deinterlace = true
        )
        val filter = FfmpegVideoEngine.buildVideoFilterChain(tuning)
        assertNotNull(filter)
        val chain = filter.orEmpty()
        assertTrue(chain.contains("yadif="))
        assertTrue(chain.contains("eq=brightness="))
        assertTrue(chain.contains("unsharp=5:5:"))
        assertTrue(chain.endsWith("format=yuv420p"))
    }

    @Test
    fun `denoise preset builds hqdn3d and pixel format normalization`() {
        val filter = FfmpegVideoEngine.buildVideoFilterChain(
            VideoRenderTuning(preset = FfmpegRenderPreset.CLEAN_DENOISE)
        )
        assertNotNull(filter)
        assertTrue(filter!!.contains("hqdn3d="))
        assertTrue(filter.contains("format=yuv420p"))
    }

    @Test
    fun `render and clip arguments only use free LGPL-compatible codecs`() {
        val remuxArgs = FfmpegVideoEngine.buildRemuxArguments("/tmp/in.mkv", "/tmp/out.mp4").toList()
        assertTrue(remuxArgs.contains("copy"))
        assertTrue(remuxArgs.contains("aac"))
        assertFalse(remuxArgs.contains("libx264"))
        assertFalse(remuxArgs.contains("libx265"))

        val swArgs = FfmpegVideoEngine.buildRenderArguments(
            inputSpec = "/tmp/in.avi",
            outputPath = "/tmp/out.mp4",
            filterChain = "yadif=mode=send_frame:parity=auto:deint=all,format=yuv420p",
            useHardwareEncoder = false
        ).toList()
        assertTrue(swArgs.contains("mpeg4"))
        assertTrue(swArgs.contains("-vf"))
        assertFalse(swArgs.contains("libx264"))

        val clipArgs = FfmpegVideoEngine.buildClipArguments(
            inputSpec = "/tmp/in.mp4",
            outputPath = "/tmp/clip.mp4",
            startMs = 2_500L,
            endMs = 10_000L,
            filterChain = null,
            useHardwareEncoder = false,
            streamCopyWhenNoFilter = true
        ).toList()
        assertTrue(clipArgs.contains("2.500"))
        assertTrue(clipArgs.contains("7.500"))
        assertTrue(clipArgs.contains("copy"))
    }

    @Test
    fun `compatibility pipeline detection flags exotic audio, legacy containers, and interlaced streams`() {
        val (ac3Flag, ac3Reason) = FfmpegVideoEngine.requiresCompatibilityPipeline(
            formatName = "matroska,webm",
            videoCodec = "h264",
            audioCodec = "ac3",
            pixelFormat = "yuv420p",
            isInterlaced = false
        )
        assertTrue(ac3Flag)
        assertNotNull(ac3Reason)

        val (interlacedFlag, interlacedReason) = FfmpegVideoEngine.requiresCompatibilityPipeline(
            formatName = "mpegts",
            videoCodec = "h264",
            audioCodec = "aac",
            pixelFormat = "yuv420p",
            isInterlaced = true
        )
        assertTrue(interlacedFlag)
        assertTrue(interlacedReason!!.contains("YADIF"))

        val (okFlag, okReason) = FfmpegVideoEngine.requiresCompatibilityPipeline(
            formatName = "mov,mp4,m4a",
            videoCodec = "h264",
            audioCodec = "aac",
            pixelFormat = "yuv420p",
            isInterlaced = false
        )
        assertFalse(okFlag)
        assertNull(okReason)
    }
}
