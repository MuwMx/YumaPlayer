/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.audio

import androidx.compose.runtime.Immutable
import moe.rukamori.archivetune.playback.audio.pass.AudioPass

@Immutable
data class AudioSignalPathState(
    val source: SourceStage = SourceStage(),
    val decoder: DecoderStage = DecoderStage(),
    val resampler: ResamplerStage = ResamplerStage(),
    val dsp: DspStage = DspStage(),
    val output: OutputDeviceStage = OutputDeviceStage(),
) {
    @Immutable
    data class SourceStage(
        val codec: String = "",
        val mimeType: String = "",
        val bitrateBps: Int = 0,
        val sampleRateHz: Int = 0,
        val bitsPerSample: Int = 0,
        val channels: Int = 0,
        val isLossless: Boolean = false,
    )

    @Immutable
    data class DecoderStage(
        val sampleRateHz: Int = 0,
        val bitDepth: Int = 0,
        val isFloat: Boolean = false,
        val channels: Int = 0,
    )

    enum class ResamplerType {
        NONE,
        SINC,
        ANDROID_MIXER,
    }

    @Immutable
    data class ResamplerStage(
        val isActive: Boolean = false,
        val inputSampleRateHz: Int = 0,
        val outputSampleRateHz: Int = 0,
        val resamplerType: ResamplerType = ResamplerType.NONE,
        val isDithered: Boolean = false,
        val isFloatOutput: Boolean = false,
    )

    enum class DspProcessor {
        CUSTOM_EQ,
        STAGE,
        SPATIAL,
        REVERB,
        LOUDNESS,
        EIGHT_D,
        CROSSMIX,
        NORMALIZATION,
    }

    @Immutable
    data class DspStage(
        val activeProcessors: List<DspProcessor> = emptyList(),
        val isBitPerfect: Boolean = true,
    )

    enum class OutputDeviceKind {
        USB_DAC,
        WIRED,
        BLUETOOTH,
        SPEAKER,
        HDMI,
    }

    @Immutable
    data class OutputDeviceStage(
        val deviceName: String = "",
        val deviceKind: OutputDeviceKind = OutputDeviceKind.SPEAKER,
        val passStatus: AudioPass.Status = AudioPass.Status.Off,
        val sampleRateHz: Int = 0,
        val bitDepth: Int = 0,
        val isFloat: Boolean = false,
        val isBitPerfect: Boolean = false,
    )
}
