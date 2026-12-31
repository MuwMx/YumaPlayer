/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import kotlin.math.abs
import kotlin.math.roundToLong

@UnstableApi
class VarispeedAudioProcessorChain(
    audioProcessors: Array<AudioProcessor>,
    private val varispeedSpeedProvider: () -> Float,
    silenceSkippingAudioProcessor: SilenceSkippingAudioProcessor = SilenceSkippingAudioProcessor(),
    sonicAudioProcessor: SonicAudioProcessor = SonicAudioProcessor(),
) : AudioProcessorChain {

    private val delegate = DefaultAudioSink.DefaultAudioProcessorChain(
        audioProcessors,
        silenceSkippingAudioProcessor,
        sonicAudioProcessor,
    )

    override fun getAudioProcessors(): Array<AudioProcessor> = delegate.getAudioProcessors()

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters =
        delegate.applyPlaybackParameters(playbackParameters)

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean =
        delegate.applySkipSilenceEnabled(skipSilenceEnabled)

    override fun getSkippedOutputFrameCount(): Long = delegate.getSkippedOutputFrameCount()

    override fun getMediaDuration(playoutDuration: Long): Long {
        val sonicMediaDuration = delegate.getMediaDuration(playoutDuration)
        if (playoutDuration <= 0L) return sonicMediaDuration
        val speed = varispeedSpeedProvider().toDouble()
        if (!speed.isFinite() || speed <= 0.0 || abs(speed - 1.0) <= 1e-4) {
            return sonicMediaDuration
        }
        return (sonicMediaDuration.toDouble() * speed).roundToLong()
    }
}
