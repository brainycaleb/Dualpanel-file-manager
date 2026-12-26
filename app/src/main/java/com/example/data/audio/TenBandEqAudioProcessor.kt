package com.example.data.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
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
 * Real-time DSP pipeline running inside Media3 ExoPlayer:
 * - 10-band cascaded RBJ peaking biquad equalizer
 * - Sub-bass resonant low-shelf boost (90 Hz)
 * - Analog vacuum-tube harmonic saturation
 * - 3D M/S stereo widener & binaural headphone crossfeed
 * - Stereo room reverb (multi-tap feedback comb delay)
 * - Dynamic range compressor + soft-knee brickwall limiter
 * - ReplayGain amplifier (up to 400x / +52 dB) with protective soft clipping
 * - RMS loudness normalisation targeting adjustable LUFS (-24 to -6 LUFS)
 * - Optional mono downmix
 * - Positive audio sync delay ring-buffer (0 to 2000 ms for video lip-sync)
 */
@OptIn(UnstableApi::class)
class TenBandEqAudioProcessor : BaseAudioProcessor() {

    private val lock = Any()
    private var enabled = true
    private var preampDb = 0f
    private val bandGainsDb = FloatArray(10) { 0f }

    // Biquad coefficients per band
    private val b0 = DoubleArray(10)
    private val b1 = DoubleArray(10)
    private val b2 = DoubleArray(10)
    private val a1 = DoubleArray(10)
    private val a2 = DoubleArray(10)

    // Low-shelf bass boost coefficients
    private var bassB0 = 1.0
    private var bassB1 = 0.0
    private var bassB2 = 0.0
    private var bassA1 = 0.0
    private var bassA2 = 0.0
    private var bassZ1 = DoubleArray(2)
    private var bassZ2 = DoubleArray(2)

    // Filter delay states [channel][band]
    private var z1 = Array(2) { DoubleArray(10) }
    private var z2 = Array(2) { DoubleArray(10) }
    private var currentSampleRate = 44100
    private var currentChannels = 2

    private var stereoWidth = 1.0f
    private var tubeHarmonics = 0.0f
    private var bassBoost = 0.0f
    private var reverbMix = 0.0f
    private var compressorAmount = 0.0f
    private var crossfeedAmount = 0.0f
    private var replayGainLinear = 1.0f
    private var loudnessNormEnabled = false
    private var loudnessTargetLufs = -14.0f
    private var monoFold = false
    private var limiterEnabled = true
    private var audioDelayMs = 0L

    // RMS loudness follower state
    private var rmsSqAvg = 0.02
    private var autoGainSmoothed = 1.0

    // Compressor envelope state
    private var compEnv = 0.0

    // Simple stereo reverb comb delay buffers
    private var revBufL = FloatArray(4096)
    private var revBufR = FloatArray(4600)
    private var revIdxL = 0
    private var revIdxR = 0

    // Positive audio sync delay ring buffer (up to 2 seconds @ 48kHz stereo)
    private var delayBufL = FloatArray(0)
    private var delayBufR = FloatArray(0)
    private var delayWritePos = 0

    // Crossfeed one-pole low-pass states
    private var cfLpL = 0.0
    private var cfLpR = 0.0

    init {
        recomputeCoefficients()
    }

    fun updateSettings(
        enabled: Boolean,
        preampDb: Float,
        gainsDb: List<Float>,
        stereoWidth: Float = 1.0f,
        tubeHarmonics: Float = 0.0f,
        bassBoost: Float = this.bassBoost,
        reverbMix: Float = this.reverbMix,
        compressorAmount: Float = this.compressorAmount,
        crossfeedAmount: Float = this.crossfeedAmount,
        replayGainLinear: Float = this.replayGainLinear,
        loudnessNormEnabled: Boolean = this.loudnessNormEnabled,
        loudnessTargetLufs: Float = this.loudnessTargetLufs,
        monoFold: Boolean = this.monoFold,
        limiterEnabled: Boolean = this.limiterEnabled
    ) {
        synchronized(lock) {
            this.enabled = enabled
            this.preampDb = preampDb.coerceIn(-12f, 12f)
            this.stereoWidth = stereoWidth.coerceIn(0.5f, 2.0f)
            this.tubeHarmonics = tubeHarmonics.coerceIn(0.0f, 1.0f)
            this.bassBoost = bassBoost.coerceIn(0.0f, 1.0f)
            this.reverbMix = reverbMix.coerceIn(0.0f, 1.0f)
            this.compressorAmount = compressorAmount.coerceIn(0.0f, 1.0f)
            this.crossfeedAmount = crossfeedAmount.coerceIn(0.0f, 1.0f)
            this.replayGainLinear = replayGainLinear.coerceIn(0.25f, 400.0f)
            this.loudnessNormEnabled = loudnessNormEnabled
            this.loudnessTargetLufs = loudnessTargetLufs.coerceIn(-24.0f, -6.0f)
            this.monoFold = monoFold
            this.limiterEnabled = limiterEnabled
            for (i in 0 until 10) {
                bandGainsDb[i] = (gainsDb.getOrElse(i) { 0f }).coerceIn(EqConstants.MIN_GAIN_DB, EqConstants.MAX_GAIN_DB)
            }
            recomputeCoefficients()
        }
    }

    fun updateAudioDelayMs(delayMs: Long) {
        synchronized(lock) {
            this.audioDelayMs = delayMs.coerceIn(0L, 2000L)
            ensureDelayBuffersLocked()
        }
    }

    private fun ensureDelayBuffersLocked() {
        val needed = ((currentSampleRate * 2.0).toInt()).coerceIn(1, 192000)
        if (delayBufL.size != needed && audioDelayMs > 0L) {
            delayBufL = FloatArray(needed)
            delayBufR = FloatArray(needed)
            delayWritePos = 0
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
            bassZ1 = DoubleArray(currentChannels)
            bassZ2 = DoubleArray(currentChannels)
            revBufL = FloatArray((currentSampleRate * 0.089f).toInt().coerceIn(512, 8192))
            revBufR = FloatArray((currentSampleRate * 0.107f).toInt().coerceIn(512, 9216))
            revIdxL = 0
            revIdxR = 0
            cfLpL = 0.0
            cfLpR = 0.0
            rmsSqAvg = 0.02
            autoGainSmoothed = 1.0
            compEnv = 0.0
            ensureDelayBuffersLocked()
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
            bassZ1.fill(0.0)
            bassZ2.fill(0.0)
            revBufL.fill(0f)
            revBufR.fill(0f)
            revIdxL = 0
            revIdxR = 0
            cfLpL = 0.0
            cfLpR = 0.0
            if (delayBufL.isNotEmpty()) {
                delayBufL.fill(0f)
                delayBufR.fill(0f)
                delayWritePos = 0
            }
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining).order(ByteOrder.LITTLE_ENDIAN)
        val inputCopy = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        synchronized(lock) {
            val needAny = enabled || audioDelayMs > 0L || replayGainLinear != 1.0f || loudnessNormEnabled
            if (!needAny) {
                outputBuffer.put(inputCopy)
                outputBuffer.flip()
                return
            }

            val preampLin = if (enabled) 10.0.pow(preampDb / 20.0) else 1.0
            val rgGain = replayGainLinear.toDouble()
            val delaySamples = ((currentSampleRate * audioDelayMs) / 1000L).toInt().coerceIn(0, (delayBufL.size - 1).coerceAtLeast(0))
            val channels = currentChannels
            val sampleCount = remaining / 2
            val trailingByte = (remaining % 2 != 0)
            val targetRms = 10.0.pow((loudnessTargetLufs + 3.0) / 20.0).coerceIn(0.02, 0.7)
            val compThresh = 0.65 - (compressorAmount * 0.45)
            val compRatio = 1.0 + compressorAmount * 5.0
            val revFeedback = (0.35 + reverbMix * 0.42).coerceIn(0.0, 0.80)

            fun sanitizeOrReset(v: Double): Double {
                if (v.isFinite()) return v
                for (chIdx in z1.indices) {
                    z1[chIdx].fill(0.0)
                    z2[chIdx].fill(0.0)
                }
                bassZ1.fill(0.0)
                bassZ2.fill(0.0)
                compEnv = 0.0
                rmsSqAvg = 0.02
                autoGainSmoothed = 1.0
                return 0.0
            }

            fun applyTubeWarmth(x: Double, amount: Float): Double {
                val clamped = x.coerceIn(-1.5, 1.5)
                val drive = 1.0 + amount * 0.85
                val norm = tanh(drive)
                return if (norm > 1e-6) tanh(clamped * drive) / norm else clamped
            }

            if (channels == 2) {
                val stereoPairs = sampleCount / 2
                for (s in 0 until stereoPairs) {
                    var xL = inputCopy.short.toDouble() / 32768.0
                    var xR = inputCopy.short.toDouble() / 32768.0

                    // Optional positive audio delay ring-buffer for lip-sync
                    if (delaySamples > 0 && delayBufL.isNotEmpty()) {
                        val size = delayBufL.size
                        var readPos = delayWritePos - delaySamples
                        if (readPos < 0) readPos += size
                        val dL = delayBufL[readPos].toDouble()
                        val dR = delayBufR[readPos].toDouble()
                        delayBufL[delayWritePos] = xL.toFloat()
                        delayBufR[delayWritePos] = xR.toFloat()
                        delayWritePos++
                        if (delayWritePos >= size) delayWritePos = 0
                        xL = dL
                        xR = dR
                    }

                    xL *= preampLin
                    xR *= preampLin

                    if (enabled) {
                        // Low-shelf bass boost
                        if (bassBoost > 0.005f) {
                            val ybL = bassB0 * xL + bassZ1[0]
                            bassZ1[0] = bassB1 * xL - bassA1 * ybL + bassZ2[0]
                            bassZ2[0] = bassB2 * xL - bassA2 * ybL
                            xL = ybL

                            val ybR = bassB0 * xR + bassZ1[1]
                            bassZ1[1] = bassB1 * xR - bassA1 * ybR + bassZ2[1]
                            bassZ2[1] = bassB2 * xR - bassA2 * ybR
                            xR = ybR
                        }

                        // 10-band EQ
                        for (band in 0 until 10) {
                            if (bandGainsDb[band] == 0f) continue
                            val yL = b0[band] * xL + z1[0][band]
                            z1[0][band] = b1[band] * xL - a1[band] * yL + z2[0][band]
                            z2[0][band] = b2[band] * xL - a2[band] * yL
                            xL = yL

                            val yR = b0[band] * xR + z1[1][band]
                            z1[1][band] = b1[band] * xR - a1[band] * yR + z2[1][band]
                            z2[1][band] = b2[band] * xR - a2[band] * yR
                            xR = yR
                        }

                        // DC-free analog tube harmonic saturation
                        if (tubeHarmonics > 0f) {
                            xL = applyTubeWarmth(xL, tubeHarmonics)
                            xR = applyTubeWarmth(xR, tubeHarmonics)
                        }

                        // Binaural headphone crossfeed
                        if (crossfeedAmount > 0.005f) {
                            cfLpL += 0.12 * (xL - cfLpL)
                            cfLpR += 0.12 * (xR - cfLpR)
                            val mix = crossfeedAmount * 0.35
                            val nextL = xL * (1.0 - mix * 0.35) + cfLpR * mix
                            val nextR = xR * (1.0 - mix * 0.35) + cfLpL * mix
                            xL = nextL
                            xR = nextR
                        }

                        // 3D M/S Stereo Width
                        if (stereoWidth != 1.0f) {
                            val mid = (xL + xR) * 0.5
                            val side = (xL - xR) * 0.5 * stereoWidth
                            xL = mid + side
                            xR = mid - side
                        }

                        // Mono downmix
                        if (monoFold) {
                            val m = (xL + xR) * 0.5
                            xL = m
                            xR = m
                        }

                        // Stereo Room Reverb (feedback comb delay)
                        if (reverbMix > 0.005f) {
                            val wetL = revBufL[revIdxL].toDouble()
                            val wetR = revBufR[revIdxR].toDouble()
                            revBufL[revIdxL] = sanitizeOrReset(xL + wetR * revFeedback).toFloat().coerceIn(-2f, 2f)
                            revBufR[revIdxR] = sanitizeOrReset(xR + wetL * revFeedback).toFloat().coerceIn(-2f, 2f)
                            revIdxL++
                            if (revIdxL >= revBufL.size) revIdxL = 0
                            revIdxR++
                            if (revIdxR >= revBufR.size) revIdxR = 0
                            xL += wetL * reverbMix * 0.45
                            xR += wetR * reverbMix * 0.45
                        }

                        // Dynamic Range Compressor
                        if (compressorAmount > 0.005f) {
                            val peak = max(abs(xL), abs(xR))
                            val coeff = if (peak > compEnv) 0.015 else 0.0005
                            compEnv += coeff * (peak - compEnv)
                            if (compEnv > compThresh) {
                                val over = compEnv - compThresh
                                val target = compThresh + over / compRatio
                                val g = (target / compEnv).coerceIn(0.15, 1.0)
                                xL *= g
                                xR *= g
                            }
                            // Gentle makeup gain
                            val makeup = 1.0 + compressorAmount * 0.35
                            xL *= makeup
                            xR *= makeup
                        }
                    }

                    // Automatic RMS loudness normalisation
                    if (loudnessNormEnabled) {
                        val energy = 0.5 * (xL * xL + xR * xR)
                        rmsSqAvg = rmsSqAvg * 0.9992 + energy * 0.0008
                        val rms = sqrt(rmsSqAvg).coerceAtLeast(0.003)
                        val desired = (targetRms / rms).coerceIn(0.2, 8.0)
                        autoGainSmoothed = autoGainSmoothed * 0.998 + desired * 0.002
                        xL *= autoGainSmoothed
                        xR *= autoGainSmoothed
                    }

                    // ReplayGain amplifier (up to 400x / +52 dB)
                    if (rgGain != 1.0) {
                        xL *= rgGain
                        xR *= rgGain
                    }

                    xL = sanitizeOrReset(xL)
                    xR = sanitizeOrReset(xR)

                    // Protective soft-knee brickwall limiter
                    val outL = if (limiterEnabled || rgGain > 1.2 || abs(xL) > 0.98) tanh(xL) else xL.coerceIn(-1.0, 1.0)
                    val outR = if (limiterEnabled || rgGain > 1.2 || abs(xR) > 0.98) tanh(xR) else xR.coerceIn(-1.0, 1.0)
                    outputBuffer.putShort((outL * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                    outputBuffer.putShort((outR * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                }
                if (sampleCount % 2 != 0 && inputCopy.remaining() >= 2) {
                    outputBuffer.putShort(inputCopy.short)
                }
            } else {
                var ch = 0
                val monoDelaySamples = delaySamples
                for (s in 0 until sampleCount) {
                    var x = inputCopy.short.toDouble() / 32768.0
                    if (monoDelaySamples > 0 && delayBufL.isNotEmpty() && ch == 0) {
                        val size = delayBufL.size
                        var readPos = delayWritePos - monoDelaySamples
                        if (readPos < 0) readPos += size
                        val delayed = delayBufL[readPos].toDouble()
                        delayBufL[delayWritePos] = x.toFloat()
                        delayWritePos++
                        if (delayWritePos >= size) delayWritePos = 0
                        x = delayed
                    }
                    x *= preampLin
                    if (enabled) {
                        for (band in 0 until 10) {
                            if (bandGainsDb[band] == 0f) continue
                            val y = b0[band] * x + z1[ch][band]
                            z1[ch][band] = b1[band] * x - a1[band] * y + z2[ch][band]
                            z2[ch][band] = b2[band] * x - a2[band] * y
                            x = y
                        }
                        if (tubeHarmonics > 0f) {
                            x = applyTubeWarmth(x, tubeHarmonics)
                        }
                    }
                    if (loudnessNormEnabled) {
                        rmsSqAvg = rmsSqAvg * 0.9992 + (x * x) * 0.0008
                        val rms = sqrt(rmsSqAvg).coerceAtLeast(0.003)
                        val desired = (targetRms / rms).coerceIn(0.2, 8.0)
                        autoGainSmoothed = autoGainSmoothed * 0.998 + desired * 0.002
                        x *= autoGainSmoothed
                    }
                    x *= rgGain
                    x = sanitizeOrReset(x)
                    val limited = if (limiterEnabled || rgGain > 1.2 || abs(x) > 0.98) tanh(x) else x.coerceIn(-1.0, 1.0)
                    outputBuffer.putShort((limited * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                    ch++
                    if (ch >= channels) ch = 0
                }
            }
            if (trailingByte && inputCopy.hasRemaining()) {
                outputBuffer.put(inputCopy.get())
            }
        }

        outputBuffer.flip()
    }

    private fun recomputeCoefficients() {
        val fs = currentSampleRate.toDouble()
        val q = 1.414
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

        // Sub-bass low-shelf @ 90 Hz
        val bassDb = (bassBoost * 10.0).coerceIn(0.0, 12.0)
        if (bassDb < 0.05) {
            bassB0 = 1.0; bassB1 = 0.0; bassB2 = 0.0; bassA1 = 0.0; bassA2 = 0.0
        } else {
            val f0 = 90.0.coerceAtMost(fs * 0.3)
            val a = 10.0.pow(bassDb / 40.0)
            val w0 = 2.0 * PI * f0 / fs
            val cosW0 = cos(w0)
            val alpha = sin(w0) / 2.0 * sqrt(2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val b0r = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val b1r = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
            val b2r = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val a0r = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            val a1r = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
            val a2r = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
            bassB0 = b0r / a0r
            bassB1 = b1r / a0r
            bassB2 = b2r / a0r
            bassA1 = a1r / a0r
            bassA2 = a2r / a0r
        }
    }

    companion object {
        fun linearToDbLabel(linear: Float): String {
            if (linear <= 0f) return "-∞ dB"
            val db = 20.0 * log10(linear.toDouble())
            return String.format("%+.1f dB", db)
        }
    }
}
