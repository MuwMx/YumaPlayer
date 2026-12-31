/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@Suppress("DEPRECATION")
class PcmFloatSupportTest {

    private class TestConfigProvider(
        override var spatial: SpatialParams = SpatialParams(),
        override var reverb: ReverbParams = ReverbParams(),
        override var loudness: LoudnessParams = LoudnessParams(),
        override var eightD: EightDParams = EightDParams(),
        override var stage: StageParams = StageParams.Off,
        override var stageLevels: FloatArray = FloatArray(StageNativeConstants.Kinds),
        override var loudnessReductionDb: Float = 0f,
    ) : AudioFxConfigProvider

    private val floatStereoFormat = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
    private val pcmStereoFormat = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)

    private fun floatSamples(frames: Int, channels: Int, amplitude: Float = 0.25f): FloatArray =
        FloatArray(frames * channels) { i ->
            amplitude * sin(2.0 * PI * 440.0 * (i / channels) / 48_000.0).toFloat()
        }

    private fun shortSamples(count: Int): ShortArray = ShortArray(count) { 4_000 }

    private fun floatBuffer(samples: FloatArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.nativeOrder())
        for (sample in samples) buffer.putFloat(sample)
        buffer.flip()
        return buffer
    }

    private fun pcmBuffer(samples: ShortArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        for (sample in samples) buffer.putShort(sample)
        buffer.flip()
        return buffer
    }

    private fun assertFiniteFloatOutput(buffer: ByteBuffer, expectedBytes: Int) {
        assertEquals(expectedBytes, buffer.remaining())
        val duplicate = buffer.duplicate().order(ByteOrder.nativeOrder())
        while (duplicate.hasRemaining()) {
            val sample = duplicate.float
            assertTrue("non-finite float sample: $sample", sample.isFinite())
        }
    }

    private fun assertPcmOutput(buffer: ByteBuffer, expectedBytes: Int) {
        assertEquals(expectedBytes, buffer.remaining())
        assertEquals(0, buffer.remaining() % 2)
    }

    @Test
    fun customEqualizer_acceptsFloatAndPcm16() {
        val frames = 512
        val floatProcessor = CustomEqualizerAudioProcessor()
        assertEquals(floatStereoFormat, floatProcessor.configure(floatStereoFormat))
        floatProcessor.applyProfile(
            ParametricEQ(
                preamp = 0.0,
                bands = listOf(ParametricEQBand(1_000.0, 6.0, 1.41, FilterType.PK, true)),
            ),
        )
        floatProcessor.flush()
        floatProcessor.queueInput(floatBuffer(floatSamples(frames, 2)))
        assertFiniteFloatOutput(floatProcessor.output, frames * 2 * 4)

        val idleProcessor = CustomEqualizerAudioProcessor()
        assertEquals(floatStereoFormat, idleProcessor.configure(floatStereoFormat))
        idleProcessor.flush()
        idleProcessor.queueInput(floatBuffer(floatSamples(frames, 2)))
        assertFiniteFloatOutput(idleProcessor.output, frames * 2 * 4)

        val pcmProcessor = CustomEqualizerAudioProcessor()
        assertEquals(pcmStereoFormat, pcmProcessor.configure(pcmStereoFormat))
        pcmProcessor.flush()
        pcmProcessor.queueInput(pcmBuffer(shortSamples(frames * 2)))
        assertPcmOutput(pcmProcessor.output, frames * 2 * 2)
    }

    @Test
    fun stage_acceptsFloatAndPcm16() {
        val frames = 256
        val config = TestConfigProvider(
            stage = StageSettings(enabled = true).toParams(speaker = false),
        )

        val floatProcessor = StageAudioProcessor(config)
        assertEquals(floatStereoFormat, floatProcessor.configure(floatStereoFormat))
        floatProcessor.flush()
        floatProcessor.queueInput(floatBuffer(floatSamples(frames, 2, 0.2f)))
        assertFiniteFloatOutput(floatProcessor.output, frames * 2 * 4)

        val pcmProcessor = StageAudioProcessor(config)
        assertEquals(pcmStereoFormat, pcmProcessor.configure(pcmStereoFormat))
        pcmProcessor.flush()
        pcmProcessor.queueInput(pcmBuffer(shortSamples(frames * 2)))
        assertPcmOutput(pcmProcessor.output, frames * 2 * 2)
    }

    @Test
    fun spatial_acceptsFloatAndPcm16() {
        val frames = 256

        val floatConfig = TestConfigProvider(
            spatial = SpatialParams(
                enabled = true,
                mode = SpatialMode.Crossfeed,
                cutoffHz = 700f,
                feedDb = 4.5f,
                amount = 1f,
            ),
        )
        val floatProcessor = SpatialAudioProcessor(floatConfig)
        assertEquals(floatStereoFormat, floatProcessor.configure(floatStereoFormat))
        floatProcessor.flush()
        floatProcessor.queueInput(floatBuffer(floatSamples(frames, 2)))
        assertFiniteFloatOutput(floatProcessor.output, frames * 2 * 4)

        val pcmProcessor = SpatialAudioProcessor(floatConfig)
        assertEquals(pcmStereoFormat, pcmProcessor.configure(pcmStereoFormat))
        pcmProcessor.flush()
        pcmProcessor.queueInput(pcmBuffer(shortSamples(frames * 2)))
        assertPcmOutput(pcmProcessor.output, frames * 2 * 2)
    }

    @Test
    fun spatialSurround_downmixesFloatToStereoFloat() {
        val frames = 128
        val surroundFormat = AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_PCM_FLOAT)
        val processor = SpatialAudioProcessor(TestConfigProvider(spatial = SpatialParams(surround = true)))
        assertEquals(
            AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT),
            processor.configure(surroundFormat),
        )
        processor.flush()
        processor.queueInput(floatBuffer(floatSamples(frames, 6)))
        assertFiniteFloatOutput(processor.output, frames * 2 * 4)
    }

    @Test
    fun reverb_acceptsFloatAndPcm16() {
        val frames = 512
        val config = TestConfigProvider(
            reverb = ReverbParams(enabled = true, mix = 0.5f, wet = 0.6f, dry = 1f),
        )

        val floatProcessor = ReverbAudioProcessor(config)
        assertEquals(floatStereoFormat, floatProcessor.configure(floatStereoFormat))
        floatProcessor.flush()
        floatProcessor.queueInput(floatBuffer(floatSamples(frames, 2)))
        assertFiniteFloatOutput(floatProcessor.output, frames * 2 * 4)

        val pcmProcessor = ReverbAudioProcessor(config)
        assertEquals(pcmStereoFormat, pcmProcessor.configure(pcmStereoFormat))
        pcmProcessor.flush()
        pcmProcessor.queueInput(pcmBuffer(shortSamples(frames * 2)))
        assertPcmOutput(pcmProcessor.output, frames * 2 * 2)
    }

    @Test
    fun loudness_acceptsFloatAndPcm16() {
        val frames = 512
        val config = TestConfigProvider(loudness = LoudnessParams(enabled = true))

        val floatProcessor = LoudnessAudioProcessor(config)
        assertEquals(floatStereoFormat, floatProcessor.configure(floatStereoFormat))
        floatProcessor.flush()
        floatProcessor.queueInput(floatBuffer(floatSamples(frames, 2)))
        assertFiniteFloatOutput(floatProcessor.output, frames * 2 * 4)

        val pcmProcessor = LoudnessAudioProcessor(config)
        assertEquals(pcmStereoFormat, pcmProcessor.configure(pcmStereoFormat))
        pcmProcessor.flush()
        pcmProcessor.queueInput(pcmBuffer(shortSamples(frames * 2)))
        assertPcmOutput(pcmProcessor.output, frames * 2 * 2)
    }

    @Test
    fun eightD_acceptsFloatAndPcm16() {
        val frames = 512
        val config = TestConfigProvider(eightD = EightDParams(enabled = true, depth = 0.8f))

        val floatProcessor = EightDAudioProcessor(config)
        assertEquals(floatStereoFormat, floatProcessor.configure(floatStereoFormat))
        floatProcessor.flush()
        floatProcessor.queueInput(floatBuffer(floatSamples(frames, 2)))
        assertFiniteFloatOutput(floatProcessor.output, frames * 2 * 4)

        val pcmProcessor = EightDAudioProcessor(config)
        assertEquals(pcmStereoFormat, pcmProcessor.configure(pcmStereoFormat))
        pcmProcessor.flush()
        pcmProcessor.queueInput(pcmBuffer(shortSamples(frames * 2)))
        assertPcmOutput(pcmProcessor.output, frames * 2 * 2)
    }
}
