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
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

@Suppress("DEPRECATION")
class UnifiedTruePeakLimiterTest {

    private class TestConfigProvider : AudioFxConfigProvider {
        override var reverb: ReverbParams = ReverbParams()
        override var loudness: LoudnessParams = LoudnessParams()
        override var spatial: SpatialParams = SpatialParams()
        override var eightD: EightDParams = EightDParams()
        override var stage: StageParams = StageParams.Off
        override val stageLevels: FloatArray = FloatArray(StageNativeConstants.Kinds)
        override var loudnessReductionDb: Float = 0f
        override var limiter: LimiterParams = LimiterParams()
        override var limiterReductionDb: Float = 0f
    }

    private val floatStereo = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
    private val pcm16Stereo = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
    private val ceiling = UnifiedTruePeakLimiter.ceilingFromDb(-0.2f).toFloat()

    private fun floatBuffer(samples: FloatArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.nativeOrder())
        for (sample in samples) buffer.putFloat(sample)
        buffer.flip()
        return buffer
    }

    private fun pcm16Buffer(samples: ShortArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        for (sample in samples) buffer.putShort(sample)
        buffer.flip()
        return buffer
    }

    private fun readFloats(buffer: ByteBuffer): FloatArray {
        val duplicate = buffer.duplicate().order(ByteOrder.nativeOrder())
        val result = FloatArray(duplicate.remaining() / 4)
        for (i in result.indices) result[i] = duplicate.float
        return result
    }

    private fun readShorts(buffer: ByteBuffer): ShortArray {
        val duplicate = buffer.duplicate().order(ByteOrder.nativeOrder())
        val result = ShortArray(duplicate.remaining() / 2)
        for (i in result.indices) result[i] = duplicate.short
        return result
    }

    private fun maxAbsFloat(samples: FloatArray): Float {
        var peak = 0f
        for (sample in samples) peak = max(peak, abs(sample))
        return peak
    }

    private fun maxAbsShort(samples: ShortArray): Float {
        var peak = 0f
        for (sample in samples) peak = max(peak, abs(sample.toInt()) / 32768f)
        return peak
    }

    private fun sine(frames: Int, channels: Int, amplitude: Float, frequency: Double = 997.0): FloatArray =
        FloatArray(frames * channels) { i ->
            (sin(2.0 * PI * frequency * (i / channels) / 48_000.0) * amplitude).toFloat()
        }

    private fun processFloat(
        config: TestConfigProvider,
        samples: FloatArray,
        channels: Int = 2,
        blockFrames: Int = 512,
        drain: Boolean = true,
    ): FloatArray {
        val format = AudioProcessor.AudioFormat(48_000, channels, C.ENCODING_PCM_FLOAT)
        val processor = MasterLimiterAudioProcessor(config)
        assertEquals(format, processor.configure(format))
        processor.flush()
        val output = ArrayList<Float>(samples.size + 512)
        val totalFrames = samples.size / channels
        var frame = 0
        while (frame < totalFrames) {
            val frames = minOf(blockFrames, totalFrames - frame)
            val chunk = samples.copyOfRange(frame * channels, (frame + frames) * channels)
            processor.queueInput(floatBuffer(chunk))
            val produced = processor.getOutput()
            if (produced.hasRemaining()) {
                for (value in readFloats(produced)) output.add(value)
            }
            frame += frames
        }
        if (drain) {
            processor.queueEndOfStream()
            processor.queueInput(AudioProcessor.EMPTY_BUFFER)
            var guard = 0
            while (!processor.isEnded && guard < 8) {
                val produced = processor.getOutput()
                if (produced.hasRemaining()) {
                    for (value in readFloats(produced)) output.add(value)
                }
                guard++
                if (!processor.isEnded) processor.queueInput(AudioProcessor.EMPTY_BUFFER)
            }
            assertTrue(processor.isEnded)
        }
        val result = FloatArray(output.size)
        for (i in result.indices) result[i] = output[i]
        return result
    }

    private fun processPcm16(
        config: TestConfigProvider,
        samples: ShortArray,
        channels: Int = 2,
        blockFrames: Int = 512,
        drain: Boolean = true,
    ): ShortArray {
        val format = AudioProcessor.AudioFormat(48_000, channels, C.ENCODING_PCM_16BIT)
        val processor = MasterLimiterAudioProcessor(config)
        assertEquals(format, processor.configure(format))
        processor.flush()
        val output = ShortArray(samples.size + 2048)
        var written = 0
        val totalFrames = samples.size / channels
        var frame = 0
        while (frame < totalFrames) {
            val frames = minOf(blockFrames, totalFrames - frame)
            val chunk = samples.copyOfRange(frame * channels, (frame + frames) * channels)
            processor.queueInput(pcm16Buffer(chunk))
            val produced = processor.getOutput()
            if (produced.hasRemaining()) {
                val values = readShorts(produced)
                System.arraycopy(values, 0, output, written, values.size)
                written += values.size
            }
            frame += frames
        }
        if (drain) {
            processor.queueEndOfStream()
            processor.queueInput(AudioProcessor.EMPTY_BUFFER)
            var guard = 0
            while (!processor.isEnded && guard < 8) {
                val produced = processor.getOutput()
                if (produced.hasRemaining()) {
                    val values = readShorts(produced)
                    System.arraycopy(values, 0, output, written, values.size)
                    written += values.size
                }
                guard++
                if (!processor.isEnded) processor.queueInput(AudioProcessor.EMPTY_BUFFER)
            }
            assertTrue(processor.isEnded)
        }
        return output.copyOfRange(0, written)
    }

    private fun assertFloatPeakWithinCeiling(samples: FloatArray, tolerance: Float = 0.002f) {
        for (sample in samples) {
            assertTrue("non-finite sample: $sample", sample.isFinite())
        }
        val peak = maxAbsFloat(samples)
        assertTrue("peak=$peak ceiling=$ceiling", peak <= ceiling + tolerance)
    }

    private fun assertPcmPeakWithinCeiling(samples: ShortArray) {
        val peak = maxAbsShort(samples)
        assertTrue("pcm peak=$peak ceiling=$ceiling", peak <= ceiling + 0.002f)
    }

    @Test
    fun peakStaysBelowCeiling_onHighAmplitudeSineAndImpulse_float() {
        val config = TestConfigProvider()
        config.limiter = LimiterParams(enabled = true, ceilingDb = -0.2f)

        val sineOut = processFloat(config, sine(frames = 2048, channels = 2, amplitude = 1.6f))
        assertFloatPeakWithinCeiling(sineOut)

        val impulse = FloatArray(1024)
        impulse[0] = 2.0f
        impulse[1] = 2.0f
        val impulseOut = processFloat(config, impulse)
        assertFloatPeakWithinCeiling(impulseOut)
        assertTrue(maxAbsFloat(impulseOut) > 0.01f)
    }

    @Test
    fun peakStaysBelowCeiling_onHighAmplitudeSineAndImpulse_pcm16() {
        val config = TestConfigProvider()
        config.limiter = LimiterParams(enabled = true, ceilingDb = -0.2f)

        val frames = 2048
        val sinePcm = ShortArray(frames * 2) { i ->
            (sin(2.0 * PI * 997.0 * (i / 2) / 48_000.0) * 32767.0).toInt().toShort()
        }
        val sineOut = processPcm16(config, sinePcm)
        assertPcmPeakWithinCeiling(sineOut)

        val impulse = ShortArray(1024)
        impulse[0] = Short.MAX_VALUE
        impulse[1] = Short.MAX_VALUE
        val impulseOut = processPcm16(config, impulse)
        assertPcmPeakWithinCeiling(impulseOut)
    }

    @Test
    fun peakStaysBelowCeiling_onInterSamplePeakSignal() {
        val config = TestConfigProvider()
        config.limiter = LimiterParams(enabled = true, ceilingDb = -0.2f)
        val frames = 1024
        val alternating = FloatArray(frames * 2) { i ->
            val frame = i / 2
            val sign = if ((frame % 2) == 0) 1.0f else -1.0f
            sign * 1.25f
        }
        val out = processFloat(config, alternating)
        assertFloatPeakWithinCeiling(out)
    }

    @Test
    fun noDoubleCompression_legacyLimitersBypassed_chainRespectsSingleCeiling() {
        val config = TestConfigProvider()
        config.loudness = LoudnessParams(enabled = true, boostDb = 0f, compression = 0f)
        config.limiter = LimiterParams(enabled = true, ceilingDb = -0.2f)
        val frames = 2048
        val input = sine(frames = frames, channels = 2, amplitude = 0.8f, frequency = 997.0)

        val eq = CustomEqualizerAudioProcessor(useLegacyLimiter = false)
        assertEquals(floatStereo, eq.configure(floatStereo))
        eq.applyProfile(ParametricEQ(preamp = 6.0, bands = emptyList()))
        eq.flush()
        eq.queueInput(floatBuffer(input))
        val eqOut = readFloats(eq.getOutput())
        val eqPeak = maxAbsFloat(eqOut)
        assertTrue("customEq should preserve float headroom, peak=$eqPeak", eqPeak > 1.0f)

        val loudness = LoudnessAudioProcessor(config, useLegacyLimiter = false)
        assertEquals(floatStereo, loudness.configure(floatStereo))
        loudness.flush()
        loudness.queueInput(floatBuffer(eqOut))
        val loudnessOut = readFloats(loudness.getOutput())
        val loudnessPeak = maxAbsFloat(loudnessOut)
        assertTrue("loudness should not apply legacy 0.944 limiter, peak=$loudnessPeak", loudnessPeak > 1.0f)

        val master = MasterLimiterAudioProcessor(config)
        assertEquals(floatStereo, master.configure(floatStereo))
        master.flush()
        master.queueInput(floatBuffer(loudnessOut))
        val chunks = ArrayList<Float>()
        val first = master.getOutput()
        if (first.hasRemaining()) for (value in readFloats(first)) chunks.add(value)
        master.queueEndOfStream()
        master.queueInput(AudioProcessor.EMPTY_BUFFER)
        val tail = master.getOutput()
        if (tail.hasRemaining()) for (value in readFloats(tail)) chunks.add(value)
        val masterOut = FloatArray(chunks.size)
        for (i in masterOut.indices) masterOut[i] = chunks[i]

        assertFloatPeakWithinCeiling(masterOut)
        val masterPeak = maxAbsFloat(masterOut)
        assertTrue("master limiter should not double-squash, peak=$masterPeak", masterPeak >= ceiling - 0.05f)
    }

    @Test
    fun enableDisableWetTransition_isSmoothWithoutLargeJumps() {
        val limiter = UnifiedTruePeakLimiter()
        limiter.configure(48_000, 1, releaseMs = 115.0, enabled = true)
        val blockFrames = 256
        val blocks = 18
        var sampleIndex = 0
        var previous = Float.NaN
        var maxJump = 0f
        for (block in 0 until blocks) {
            val enabled = when {
                block < 5 -> true
                block < 11 -> false
                else -> true
            }
            val buffer = FloatArray(blockFrames) { i ->
                (sin(2.0 * PI * 400.0 * (sampleIndex + i) / 48_000.0) * 0.8).toFloat()
            }
            limiter.process(
                buffer = buffer,
                frames = blockFrames,
                ceilingLinear = ceiling.toDouble(),
                releaseMs = 115.0,
                enabled = enabled,
            )
            for (value in buffer) {
                assertTrue("non-finite sample: $value", value.isFinite())
                if (!previous.isNaN()) maxJump = max(maxJump, abs(value - previous))
                previous = value
            }
            sampleIndex += blockFrames
        }
        assertTrue("max sample jump=$maxJump", maxJump < 0.1f)
    }

    @Test
    fun twelveThousandSamples_crossesBoxcarSumRecompute_withoutDriftOrNonFinite() {
        val config = TestConfigProvider()
        config.limiter = LimiterParams(enabled = true, ceilingDb = -0.2f)
        val frames = 12_000
        val input = sine(frames = frames, channels = 2, amplitude = 1.25f, frequency = 997.0)
        val out = processFloat(config, input, blockFrames = 4096)
        for (sample in out) {
            assertTrue("non-finite sample: $sample", sample.isFinite())
        }
        val peak = maxAbsFloat(out)
        assertTrue("peak=$peak ceiling=$ceiling", peak <= ceiling + 0.002f)
        assertTrue("limiter should still produce signal, peak=$peak", peak > 0.1f)
    }

    @Test
    fun customEqualizerWithoutLegacyLimiter_preservesFloatHeadroomAndZeroLatency() {
        val processor = CustomEqualizerAudioProcessor(useLegacyLimiter = false)
        assertEquals(floatStereo, processor.configure(floatStereo))
        processor.applyProfile(ParametricEQ(preamp = 6.0, bands = emptyList()))
        processor.flush()

        val input = FloatArray(8)
        input[0] = 0.8f
        input[1] = 0.8f
        processor.queueInput(floatBuffer(input))
        val out = readFloats(processor.getOutput())
        assertEquals(input.size, out.size)
        val expected = (10.0.pow(6.0 / 20.0) * 0.8).toFloat()
        assertEquals(expected, out[0], 0.01f)
        assertEquals(expected, out[1], 0.01f)
        assertTrue("headroom should be preserved, sample=${out[0]}", out[0] > 1.0f)

        processor.queueEndOfStream()
        assertTrue(processor.isEnded)
    }
}
