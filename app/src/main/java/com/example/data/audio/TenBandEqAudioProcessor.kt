package com.example.data.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

object EqConstants {
    val BAND_FREQUENCIES_HZ = floatArrayOf(
        31.25f, 62.5f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )
    val BAND_LABELS = listOf(
        "31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K"
    )
    const val MIN_GAIN_DB = -12f
    const val MAX_GAIN_DB = 12f

    val PRESETS: Map<String, List<Float>> = linkedMapOf(
        "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        "Bass Boost" to listOf(7f, 6f, 5f, 3f, 1f, 0f, 0f, 0f, 0f, 0f),
        "Treble" to listOf(0f, 0f, 0f, 0f, 0f, 1f, 3f, 5f, 6f, 7f),
        "Vocal" to listOf(-2f, -1f, 0f, 2f, 4f, 4f, 3f, 1f, 0f, -1f),
        "Electronic" to listOf(6f, 5f, 2f, 0f, -2f, 1f, 0f, 3f, 5f, 6f),
        "Rock" to listOf(5f, 4f, 2f, -1f, -2f, 0f, 2f, 4f, 5f, 5f),
        "Jazz" to listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 2f, 3f, 4f),
        "Acoustic" to listOf(3f, 2f, 1f, 0f, 2f, 2f, 3f, 3f, 2f, 1f),
        "Night" to listOf(-3f, -2f, 0f, 2f, 3f, 2f, 1f, 0f, -2f, -3f)
    )
}

/**
 * Real-time 10-band cascaded RBJ peaking biquad equalizer running inside Media3 ExoPlayer.
 * Works across all Android API levels (24-37+) independent of hardware AudioEffect band limits.
 */
@OptIn(UnstableApi::class)
class TenBandEqAudioProcessor : BaseAudioProcessor() {

    private val lock = Any()
    private var enabled = true
    private var preampDb = 0f
    private val bandGainsDb = FloatArray(10) { 0f }

    // Biquad coefficients per band: [b0, b1, b2, a1, a2]
    private val b0 = DoubleArray(10)
    private val b1 = DoubleArray(10)
    private val b2 = DoubleArray(10)
    private val a1 = DoubleArray(10)
    private val a2 = DoubleArray(10)

    // Filter delay states [channel][band]
    private var z1 = Array(2) { DoubleArray(10) }
    private var z2 = Array(2) { DoubleArray(10) }
    private var currentSampleRate = 44100
    private var currentChannels = 2

    init {
        recomputeCoefficients()
    }

    fun updateSettings(enabled: Boolean, preampDb: Float, gainsDb: List<Float>) {
        synchronized(lock) {
            this.enabled = enabled
            this.preampDb = preampDb.coerceIn(-12f, 12f)
            for (i in 0 until 10) {
                bandGainsDb[i] = (gainsDb.getOrElse(i) { 0f }).coerceIn(EqConstants.MIN_GAIN_DB, EqConstants.MAX_GAIN_DB)
            }
            recomputeCoefficients()
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        synchronized(lock) {
            currentSampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
            currentChannels = inputAudioFormat.channelCount.coerceIn(1, 8)
            z1 = Array(currentChannels) { DoubleArray(10) }
            z2 = Array(currentChannels) { DoubleArray(10) }
            recomputeCoefficients()
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        synchronized(lock) {
            for (ch in z1.indices) {
                z1[ch].fill(0.0)
                z2[ch].fill(0.0)
            }
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining).order(ByteOrder.LITTLE_ENDIAN)
        val inputCopy = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        synchronized(lock) {
            if (!enabled) {
                outputBuffer.put(inputCopy)
                outputBuffer.flip()
                return
            }

            val preampLin = 10.0.pow(preampDb / 20.0)
            val channels = currentChannels
            val sampleCount = remaining / 2
            var ch = 0

            for (s in 0 until sampleCount) {
                val rawSample = inputCopy.short.toDouble() / 32768.0
                var x = rawSample * preampLin

                for (band in 0 until 10) {
                    if (bandGainsDb[band] == 0f) continue
                    val y = b0[band] * x + z1[ch][band]
                    z1[ch][band] = b1[band] * x - a1[band] * y + z2[ch][band]
                    z2[ch][band] = b2[band] * x - a2[band] * y
                    x = y
                }

                // Soft limiter prevents digital clipping when multiple bands are boosted
                val limited = if (x > 0.98 || x < -0.98) tanh(x) else x
                val outInt = (limited * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outputBuffer.putShort(outInt.toShort())

                ch++
                if (ch >= channels) ch = 0
            }
        }

        outputBuffer.flip()
    }

    private fun recomputeCoefficients() {
        val fs = currentSampleRate.toDouble()
        val q = 1.414 // ~1 octave bandwidth
        for (i in 0 until 10) {
            val freq = EqConstants.BAND_FREQUENCIES_HZ[i].toDouble().coerceAtMost(fs * 0.45)
            val gainDb = bandGainsDb[i].toDouble()
            if (gainDb == 0.0) {
                b0[i] = 1.0; b1[i] = 0.0; b2[i] = 0.0; a1[i] = 0.0; a2[i] = 0.0
                continue
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / fs
            val alpha = sin(w0) / (2.0 * q)
            val cosW0 = cos(w0)

            val b0r = 1.0 + alpha * a
            val b1r = -2.0 * cosW0
            val b2r = 1.0 - alpha * a
            val a0r = 1.0 + alpha / a
            val a1r = -2.0 * cosW0
            val a2r = 1.0 - alpha / a

            b0[i] = b0r / a0r
            b1[i] = b1r / a0r
            b2[i] = b2r / a0r
            a1[i] = a1r / a0r
            a2[i] = a2r / a0r
        }
    }
}
