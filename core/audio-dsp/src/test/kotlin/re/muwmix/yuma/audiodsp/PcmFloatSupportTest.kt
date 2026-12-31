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
import kotlin.math.abs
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
    fun loudnessFloatPreservesHeadroomAndPcm16SoftClipsWithoutLegacyLimiter() {
        val floatConfig = TestConfigProvider(
            loudness = LoudnessParams(enabled = true, boostDb = 12f, compression = 0f),
        )
        val floatProcessor = LoudnessAudioProcessor(floatConfig, useLegacyLimiter = false)
        assertEquals(floatStereoFormat, floatProcessor.configure(floatStereoFormat))
        floatProcessor.flush()
        val frames = 256
        floatProcessor.queueInput(floatBuffer(FloatArray(frames * 2) { 0.8f }))
        val floatOut = floatProcessor.output
        assertEquals(frames * 2 * 4, floatOut.remaining())
        val duplicate = floatOut.duplicate().order(ByteOrder.nativeOrder())
        var floatPeak = 0f
        while (duplicate.hasRemaining()) {
            val sample = duplicate.float
            if (sample > floatPeak) floatPeak = sample
        }
        assertTrue("Expected float headroom above 1.0, got $floatPeak", floatPeak > 3.0f)

        val pcmConfig = TestConfigProvider(
            loudness = LoudnessParams(enabled = true, boostDb = 4f, compression = 0f),
        )
        val pcmProcessor = LoudnessAudioProcessor(pcmConfig, useLegacyLimiter = false)
        assertEquals(pcmStereoFormat, pcmProcessor.configure(pcmStereoFormat))
        pcmProcessor.flush()
        pcmProcessor.queueInput(pcmBuffer(ShortArray(frames * 2) { 24_000 }))
        val pcmOut = pcmProcessor.output
        assertEquals(frames * 2 * 2, pcmOut.remaining())
        val pcmDuplicate = pcmOut.duplicate().order(ByteOrder.nativeOrder())
        var pcmPeak = 0
        var hardClamped = 0
        while (pcmDuplicate.hasRemaining()) {
            val sample = pcmDuplicate.short.toInt()
            val magnitude = kotlin.math.abs(sample)
            if (magnitude > pcmPeak) pcmPeak = magnitude
            if (magnitude >= 32_767) hardClamped++
        }
        assertTrue("Expected soft-clipped peak near ceiling, got $pcmPeak", pcmPeak in 31_000..32_766)
        assertEquals(0, hardClamped)
    }

    @Test
    fun loudnessExtendedCompressor_producesGainReductionAndFiniteFloat() {
        val config = TestConfigProvider(
            loudness = LoudnessParams(
                enabled = true,
                boostDb = 0f,
                compression = 1f,
                thresholdDb = -30f,
                ratio = 4f,
                attackMs = 5f,
                releaseMs = 50f,
                kneeDb = 4f,
                makeupDb = 0f,
                sidechainHz = 24_000f,
            ),
        )
        val processor = LoudnessAudioProcessor(config, useLegacyLimiter = false)
        assertEquals(floatStereoFormat, processor.configure(floatStereoFormat))
        processor.flush()
        val frames = 4_096
        processor.queueInput(floatBuffer(FloatArray(frames * 2) { 0.8f }))
        val out = processor.output
        assertFiniteFloatOutput(out, frames * 2 * 4)
        assertTrue(
            "Expected extended compressor gain reduction > 0, got ${config.loudnessReductionDb}",
            config.loudnessReductionDb > 0f,
        )
        assertTrue("Gain reduction telemetry must be finite", config.loudnessReductionDb.isFinite())
    }

    @Test
    fun loudnessCompressionWithoutMakeupDoesNotBoostAboveInput() {
        val inputPeak = 0.8f
        val config = TestConfigProvider(
            loudness = LoudnessParams(
                enabled = true,
                boostDb = 0f,
                compression = 0.8f,
                thresholdDb = -40f,
                ratio = 8f,
                attackMs = 5f,
                releaseMs = 50f,
                kneeDb = 2f,
                makeupDb = 0f,
                sidechainHz = 24_000f,
            ),
        )
        val processor = LoudnessAudioProcessor(config, useLegacyLimiter = false)
        assertEquals(floatStereoFormat, processor.configure(floatStereoFormat))
        processor.flush()
        val frames = 4_096
        processor.queueInput(floatBuffer(FloatArray(frames * 2) { inputPeak }))
        val out = processor.output
        assertEquals(frames * 2 * 4, out.remaining())
        val duplicate = out.duplicate().order(ByteOrder.nativeOrder())
        var outPeak = 0f
        while (duplicate.hasRemaining()) {
            val sample = duplicate.float
            assertTrue("non-finite float sample: $sample", sample.isFinite())
            val magnitude = abs(sample)
            if (magnitude > outPeak) outPeak = magnitude
        }
        assertTrue(
            "Expected no hidden makeup boost above $inputPeak, got $outPeak",
            outPeak <= inputPeak + 1e-4f,
        )
        assertTrue(
            "Expected compression gain reduction > 0, got ${config.loudnessReductionDb}",
            config.loudnessReductionDb > 0f,
        )
    }

    @Test
    fun stageFloatPreScaleGainPreservesHeadroomWithoutClipping() {
        assertEquals(1f, StageAudioProcessor.floatPreScaleGain(1f), 0f)
        assertEquals(1f, StageAudioProcessor.floatPreScaleGain(0.5f), 0f)
        assertEquals(1f, StageAudioProcessor.floatPreScaleGain(Float.NaN), 0f)
        assertEquals(1f, StageAudioProcessor.floatPreScaleGain(Float.POSITIVE_INFINITY), 0f)
        val peak = 2.5f
        val gain = StageAudioProcessor.floatPreScaleGain(peak)
        assertEquals(0.4f, gain, 1e-6f)
        val pcm = toPcm(peak * gain)
        assertTrue("Expected pre-scaled PCM inside range: $pcm", pcm.toInt() in -32_768..32_767)
        val restored = pcm / 32768f * peak
        assertTrue("Expected restored headroom above 1.0 without clipping: $restored", restored > 2.4f)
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
