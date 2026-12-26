package com.example.data.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DspPreset(
    val id: String,
    val name: String,
    val description: String,
    val preampDb: Float,
    val bandsDb: List<Float>,
    val spatialStereoWidth: Float = 1.0f,
    val tubeHarmonics: Float = 0.0f,
    val bassBoost: Float = 0.0f,
    val reverbMix: Float = 0.0f,
    val compressorAmount: Float = 0.0f,
    val crossfeedAmount: Float = 0.0f
)

data class AdvancedDspState(
    val replayGainLinear: Float = 1.0f, // 1.0x up to 400.0x (+52 dB)
    val loudnessNormEnabled: Boolean = false,
    val loudnessTargetLufs: Float = -14.0f, // -24 to -6 LUFS
    val bassBoost: Float = 0.0f, // 0..1
    val reverbMix: Float = 0.0f, // 0..1
    val compressorAmount: Float = 0.0f, // 0..1
    val crossfeedAmount: Float = 0.0f, // 0..1
    val stereoWidth: Float = 1.0f, // 0.5..2.0
    val tubeHarmonics: Float = 0.0f, // 0..1
    val monoFold: Boolean = false,
    val limiterEnabled: Boolean = true
)

object AudioDspManager {
    val PRESETS = listOf(
        DspPreset(
            id = "flat",
            name = "Studio Clean (Flat)",
            description = "Neutral audiophile curve with zero coloration.",
            preampDb = 0f,
            bandsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        ),
        DspPreset(
            id = "tube_warmth",
            name = "Tube Amp Warmth",
            description = "Vintage vacuum tube harmonics and analog saturation.",
            preampDb = -1.0f,
            bandsDb = listOf(3.5f, 3.0f, 2.0f, 1.0f, 0.0f, -0.5f, -1.0f, -1.5f, -2.5f, -3.5f),
            tubeHarmonics = 0.35f,
            compressorAmount = 0.18f
        ),
        DspPreset(
            id = "spatial_3d",
            name = "3D Spatial Concert Hall",
            description = "Expansive binaural soundstage with lush room ambience.",
            preampDb = -0.5f,
            bandsDb = listOf(1.5f, 1.0f, 0.0f, -1.0f, 1.5f, 2.0f, 2.5f, 4.0f, 5.0f, 5.5f),
            spatialStereoWidth = 1.5f,
            reverbMix = 0.28f,
            crossfeedAmount = 0.15f
        ),
        DspPreset(
            id = "bass_impact",
            name = "BASS+ Sub-Woofer Impact",
            description = "Deep low-end punch and sub-bass shelf for hip-hop and EDM.",
            preampDb = -2.0f,
            bandsDb = listOf(8.0f, 7.0f, 5.5f, 3.0f, 1.0f, -0.5f, -1.0f, 0.5f, 2.0f, 2.5f),
            bassBoost = 0.65f,
            compressorAmount = 0.25f
        ),
        DspPreset(
            id = "crystal_vocal",
            name = "Crystal Vocal Clarity",
            description = "High-mid air boost and gentle compression for lyrics & dialogue.",
            preampDb = 0.5f,
            bandsDb = listOf(-3.0f, -2.0f, -0.5f, 1.5f, 3.5f, 4.5f, 3.5f, 2.0f, 1.0f, -0.5f),
            compressorAmount = 0.35f
        ),
        DspPreset(
            id = "cinema_surround",
            name = "Cinema Surround Immersion",
            description = "Explosive sub-bass, room reverb, and crisp dialogue intelligibility.",
            preampDb = -1.5f,
            bandsDb = listOf(6.0f, 5.0f, 2.5f, 0.0f, 2.5f, 3.5f, 2.0f, 3.0f, 4.5f, 5.0f),
            spatialStereoWidth = 1.4f,
            bassBoost = 0.45f,
            reverbMix = 0.20f,
            compressorAmount = 0.30f
        ),
        DspPreset(
            id = "headphone_master",
            name = "Binaural Headphone Stage",
            description = "Natural speaker-like crossfeed reduces ear fatigue on headphones.",
            preampDb = -0.5f,
            bandsDb = listOf(2.0f, 1.5f, 0.5f, 0.0f, 0.5f, 1.0f, 1.5f, 2.5f, 2.0f, 1.5f),
            crossfeedAmount = 0.55f,
            spatialStereoWidth = 1.2f,
            tubeHarmonics = 0.15f
        ),
        DspPreset(
            id = "vinyl_lofi",
            name = "Vinyl Lo-Fi Nostalgia",
            description = "Warm analog roll-off with cozy vintage turntable character.",
            preampDb = -0.5f,
            bandsDb = listOf(4.0f, 3.5f, 2.0f, 1.0f, 0.0f, -1.0f, -2.0f, -3.5f, -5.0f, -6.5f),
            tubeHarmonics = 0.45f,
            reverbMix = 0.14f
        )
    )

    private val _activePreset = MutableStateFlow(PRESETS[0])
    val activePreset: StateFlow<DspPreset> = _activePreset.asStateFlow()

    private val _dspEnabled = MutableStateFlow(true)
    val dspEnabled: StateFlow<Boolean> = _dspEnabled.asStateFlow()

    private val _advanced = MutableStateFlow(AdvancedDspState())
    val advanced: StateFlow<AdvancedDspState> = _advanced.asStateFlow()

    fun selectPreset(preset: DspPreset) {
        _activePreset.value = preset
        _advanced.update {
            it.copy(
                stereoWidth = preset.spatialStereoWidth,
                tubeHarmonics = preset.tubeHarmonics,
                bassBoost = preset.bassBoost,
                reverbMix = preset.reverbMix,
                compressorAmount = preset.compressorAmount,
                crossfeedAmount = preset.crossfeedAmount
            )
        }
    }

    fun selectPresetById(id: String) {
        PRESETS.firstOrNull { it.id == id }?.let { selectPreset(it) }
    }

    fun toggleDsp(enabled: Boolean) {
        _dspEnabled.value = enabled
    }

    fun updateAdvanced(transform: (AdvancedDspState) -> AdvancedDspState) {
        _advanced.update { next ->
            val updated = transform(next)
            updated.copy(
                replayGainLinear = updated.replayGainLinear.coerceIn(0.25f, 400f),
                loudnessTargetLufs = updated.loudnessTargetLufs.coerceIn(-24f, -6f),
                bassBoost = updated.bassBoost.coerceIn(0f, 1f),
                reverbMix = updated.reverbMix.coerceIn(0f, 1f),
                compressorAmount = updated.compressorAmount.coerceIn(0f, 1f),
                crossfeedAmount = updated.crossfeedAmount.coerceIn(0f, 1f),
                stereoWidth = updated.stereoWidth.coerceIn(0.5f, 2.0f),
                tubeHarmonics = updated.tubeHarmonics.coerceIn(0f, 1f)
            )
        }
    }

    fun setReplayGainMultiplier(multiplier: Float) {
        updateAdvanced { it.copy(replayGainLinear = multiplier) }
    }

    fun resetAdvancedEffects() {
        _advanced.value = AdvancedDspState()
    }
}
