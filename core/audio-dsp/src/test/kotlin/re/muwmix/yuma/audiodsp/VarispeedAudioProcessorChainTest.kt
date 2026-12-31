/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Test

class VarispeedAudioProcessorChainTest {

    private fun createChain(speedProvider: () -> Float): VarispeedAudioProcessorChain =
        VarispeedAudioProcessorChain(
            audioProcessors = emptyArray(),
            varispeedSpeedProvider = speedProvider,
        )

    @Test
    fun getMediaDuration_scalesByVarispeedSpeed() {
        val cases = listOf(
            0.75f to 750L,
            1.0f to 1000L,
            1.25f to 1250L,
            1.5f to 1500L,
        )
        for ((speed, expected) in cases) {
            val chain = createChain { speed }
            assertEquals("speed=$speed", expected, chain.getMediaDuration(1000L))
        }
    }

    @Test
    fun getMediaDuration_appliesSonicPlaybackParameters() {
        val chain = createChain { 1.0f }
        val sonic = chain.audioProcessors.last() as SonicAudioProcessor
        sonic.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        chain.applyPlaybackParameters(PlaybackParameters(2.0f))
        assertEquals(2000L, chain.getMediaDuration(1000L))
    }

    @Test
    fun getMediaDuration_composesSonicAndVarispeedWithoutDoubleScaling() {
        val chain = createChain { 1.5f }
        val sonic = chain.audioProcessors.last() as SonicAudioProcessor
        sonic.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        chain.applyPlaybackParameters(PlaybackParameters(2.0f))
        assertEquals(3000L, chain.getMediaDuration(1000L))
    }

    @Test
    fun getMediaDuration_zeroPlayoutDurationReturnsZero() {
        val chain = createChain { 0.75f }
        assertEquals(0L, chain.getMediaDuration(0L))
    }
}
