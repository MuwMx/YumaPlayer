/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Suppress("DEPRECATION")
class ToneStereoAudioProcessorTest {

    private class TestConfigProvider(
        override var tone: ToneParams = ToneParams(),
        override var balance: Float = 0f,
        override var stereoWidth: StereoWidthParams = StereoWidthParams(),
        override var eqFilterMode: EqFilterMode = EqFilterMode.RBJ,
        override var spatial: SpatialParams = SpatialParams(),
        override var reverb: ReverbParams = ReverbParams(),
        override var loudness: LoudnessParams = LoudnessParams(),
        override var eightD: EightDParams = EightDParams(),
        override var stage: StageParams = StageParams.Off,
        override var stageLevels: FloatArray = FloatArray(StageNativeConstants.Kinds),
        override var loudnessReductionDb: Float = 0f,
    ) : AudioFxConfigProvider

    private val floatStereo = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
    private val pcmStereo = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)

    private fun floatBuffer(samples: FloatArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.nativeOrder())
        for (sample in samples) buffer.putFloat(sample)
        buffer.flip()
        return buffer
    }

    private fun readFloats(buffer: ByteBuffer): FloatArray {
        val duplicate = buffer.duplicate().order(ByteOrder.nativeOrder())
        val result = FloatArray(duplicate.remaining() / 4)
        for (i in result.indices) result[i] = duplicate.float
        return result
    }

    private fun pcmBuffer(samples: ShortArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        for (sample in samples) buffer.putShort(sample)
        buffer.flip()
        return buffer
    }

    private fun readShorts(buffer: ByteBuffer): ShortArray {
        val duplicate = buffer.duplicate().order(ByteOrder.nativeOrder())
        val result = ShortArray(duplicate.remaining() / 2)
        for (i in result.indices) result[i] = duplicate.short
        return result
    }

    private fun runFloat(
        config: TestConfigProvider,
        input: FloatArray,
        format: AudioProcessor.AudioFormat = floatStereo,
    ): FloatArray {
        val processor = ToneStereoAudioProcessor(config)
        assertEquals(format, processor.configure(format))
        processor.flush()
        processor.queueInput(floatBuffer(input))
        return readFloats(processor.output)
    }

    private fun stereoSine(
        frames: Int,
        freqHz: Double,
        amplitude: Double,
        antiPhase: Boolean = false,
    ): FloatArray {
        val result = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val value = (sin(2.0 * PI * freqHz * i / 48_000.0) * amplitude).toFloat()
            result[i * 2] = value
            result[i * 2 + 1] = if (antiPhase) -value else value
        }
        return result
    }

    private fun peak(samples: FloatArray, fromFrame: Int, channel: Int = 0): Float {
        var maxValue = 0f
        for (frame in fromFrame until samples.size / 2) {
            val value = abs(samples[frame * 2 + channel])
            if (value > maxValue) maxValue = value
        }
        return maxValue
    }

    private fun runChunk(processor: ToneStereoAudioProcessor, samples: FloatArray): FloatArray {
        processor.queueInput(floatBuffer(samples))
        return readFloats(processor.output)
    }

    private fun maxSampleStep(samples: FloatArray, fromFrame: Int, toFrame: Int): Float {
        var maxStep = 0f
        for (frame in fromFrame.coerceAtLeast(1) until toFrame.coerceAtMost(samples.size / 2)) {
            val step = abs(samples[frame * 2] - samples[(frame - 1) * 2])
            if (step > maxStep) maxStep = step
        }
        return maxStep
    }

    @Test
    fun neutralControlsAreExactPassThrough() {
        val frames = 256
        val input = FloatArray(frames * 2) { i -> ((i % 17) - 8) / 16f }
        val output = runFloat(TestConfigProvider(), input)
        assertArrayEquals(input, output, 0f)

        val processor = ToneStereoAudioProcessor(TestConfigProvider())
        assertEquals(pcmStereo, processor.configure(pcmStereo))
        processor.flush()
        val pcmInput = ShortArray(frames * 2) { i -> (i * 13 % 30000 - 15000).toShort() }
        processor.queueInput(pcmBuffer(pcmInput))
        assertArrayEquals(pcmInput, readShorts(processor.output))
    }

    @Test
    fun externalDspActiveDoesNotForceProcessingOrDcBlocker() {
        val frames = 256
        val input = FloatArray(frames * 2) { i -> ((i % 17) - 8) / 16f }
        val config = TestConfigProvider()
        val processor = ToneStereoAudioProcessor(config, externalDspActive = { true })
        assertEquals(floatStereo, processor.configure(floatStereo))
        processor.flush()
        val output = runChunk(processor, input)
        assertArrayEquals(input, output, 0f)

        val pcmInput = ShortArray(frames * 2) { i -> (i * 13 % 30000 - 15000).toShort() }
        val pcmProcessor = ToneStereoAudioProcessor(config, externalDspActive = { true })
        assertEquals(pcmStereo, pcmProcessor.configure(pcmStereo))
        pcmProcessor.flush()
        pcmProcessor.queueInput(pcmBuffer(pcmInput))
        assertArrayEquals(pcmInput, readShorts(pcmProcessor.output))
    }

    @Test
    fun bassGainChangeMidStreamIsCrossfadedWithoutLargeJumps() {
        val config = TestConfigProvider(tone = ToneParams(enabled = true, bassDb = 0f, trebleDb = 0f))
        val processor = ToneStereoAudioProcessor(config)
        assertEquals(floatStereo, processor.configure(floatStereo))
        processor.flush()

        val totalFrames = 14_400
        val splitFrame = 4_800
        val input = stereoSine(totalFrames, 100.0, 0.2)
        val first = runChunk(processor, input.copyOfRange(0, splitFrame * 2))

        config.tone = ToneParams(enabled = true, bassDb = 12f, trebleDb = 0f)
        val second = runChunk(processor, input.copyOfRange(splitFrame * 2, totalFrames * 2))
        val output = FloatArray(first.size + second.size)
        first.copyInto(output, 0)
        second.copyInto(output, first.size)

        val maxStep = maxSampleStep(output, 0, output.size / 2)
        assertTrue("Unexpected discontinuity at bass change: $maxStep", maxStep < 0.05f)
        val latePeak = peak(output, 11_520)
        assertTrue("Expected +12 dB bass boost to take effect, peak=$latePeak", latePeak > 0.3f)
    }

    @Test
    fun filterModeSwitchMidStreamIsCrossfadedWithoutLargeJumps() {
        val config = TestConfigProvider(
            tone = ToneParams(enabled = true, bassDb = 0f, trebleDb = 12f, trebleHz = 1_000f),
            eqFilterMode = EqFilterMode.RBJ,
        )
        val processor = ToneStereoAudioProcessor(config)
        assertEquals(floatStereo, processor.configure(floatStereo))
        processor.flush()

        val totalFrames = 14_400
        val splitFrame = 7_200
        val input = stereoSine(totalFrames, 1_000.0, 0.1)
        val first = runChunk(processor, input.copyOfRange(0, splitFrame * 2))

        config.eqFilterMode = EqFilterMode.MATCHED_VICANEK
        val second = runChunk(processor, input.copyOfRange(splitFrame * 2, totalFrames * 2))
        val output = FloatArray(first.size + second.size)
        first.copyInto(output, 0)
        second.copyInto(output, first.size)

        val transitionStep = maxSampleStep(output, splitFrame - 1, splitFrame + 1_200)
        val steadyStep = maxSampleStep(output, totalFrames - 2_400, totalFrames)
        val limit = maxOf(0.01f, steadyStep * 2f)
        assertTrue(
            "Unexpected discontinuity at filterMode switch: $transitionStep (steady=$steadyStep)",
            transitionStep <= limit,
        )
    }

    @Test
    fun bassAndTrebleShelvesBoostTheirRespectiveBands() {
        val frames = 9_600
        val from = 4_800

        val bassInput = stereoSine(frames, 60.0, 0.2)
        val bassNeutral = runFloat(TestConfigProvider(), bassInput)
        val bassBoosted = runFloat(
            TestConfigProvider(tone = ToneParams(enabled = true, bassDb = 6f, trebleDb = 0f)),
            bassInput,
        )
        val bassRatio = peak(bassBoosted, from) / peak(bassNeutral, from)
        assertTrue("Expected bass boost around +6 dB, ratio=$bassRatio", bassRatio in 1.5f..2.4f)

        val highInput = stereoSine(frames, 8_000.0, 0.1)
        val trebleNeutral = runFloat(TestConfigProvider(), highInput)
        val trebleBoosted = runFloat(
            TestConfigProvider(tone = ToneParams(enabled = true, bassDb = 0f, trebleDb = 6f)),
            highInput,
        )
        val trebleRatio = peak(trebleBoosted, from) / peak(trebleNeutral, from)
        assertTrue("Expected treble boost around +6 dB, ratio=$trebleRatio", trebleRatio in 1.5f..2.4f)
    }

    @Test
    fun balanceScalesOppositeChannelOnly() {
        val frames = 9_600
        val from = 4_800
        val input = stereoSine(frames, 1_000.0, 0.4)

        val rightBiased = runFloat(TestConfigProvider(balance = 0.5f), input)
        val neutral = runFloat(TestConfigProvider(), input)
        val rightPeak = peak(rightBiased, from, 0) / peak(neutral, from, 0)
        val leftPeak = peak(rightBiased, from, 1) / peak(neutral, from, 1)
        assertEquals(0.5f, rightPeak, 0.05f)
        assertEquals(1.0f, leftPeak, 0.05f)

        val leftBiased = runFloat(TestConfigProvider(balance = -0.5f), input)
        val left = peak(leftBiased, from, 0) / peak(neutral, from, 0)
        val right = peak(leftBiased, from, 1) / peak(neutral, from, 1)
        assertEquals(1.0f, left, 0.05f)
        assertEquals(0.5f, right, 0.05f)
    }

    @Test
    fun stereoWidthKeepsLowBassUnwidenedAndExpandsHighs() {
        val frames = 14_400
        val from = 7_200
        val wide = TestConfigProvider(
            stereoWidth = StereoWidthParams(enabled = true, width = 1.5f, crossoverHz = 150f),
        )

        val highInput = stereoSine(frames, 2_000.0, 0.15, antiPhase = true)
        val highNeutral = runFloat(TestConfigProvider(), highInput)
        val highWide = runFloat(wide, highInput)
        val highRatio = peak(highWide, from) / peak(highNeutral, from)
        assertTrue("Expected high-side widening to 1.5x, ratio=$highRatio", highRatio in 1.35f..1.6f)

        val lowInput = stereoSine(frames, 50.0, 0.15, antiPhase = true)
        val lowNeutral = runFloat(TestConfigProvider(), lowInput)
        val lowWide = runFloat(wide, lowInput)
        val lowRatio = peak(lowWide, from) / peak(lowNeutral, from)
        assertTrue("Expected low bass side to stay un-widened, ratio=$lowRatio", lowRatio in 0.9f..1.15f)

        val narrow = runFloat(
            TestConfigProvider(stereoWidth = StereoWidthParams(enabled = true, width = 0.5f)),
            highInput,
        )
        val narrowRatio = peak(narrow, from) / peak(highNeutral, from)
        assertTrue("Expected width 0.5 to halve side, ratio=$narrowRatio", narrowRatio in 0.45f..0.55f)
    }

    @Test
    fun dcBlockerRemovesDcOffsetWhenEnabled() {
        val frames = 48_000
        val input = FloatArray(frames * 2) { 0.4f }
        val config = TestConfigProvider()
        val processor = ToneStereoAudioProcessor(config)
        processor.dcBlockerEnabled = true
        assertEquals(floatStereo, processor.configure(floatStereo))
        processor.flush()
        processor.queueInput(floatBuffer(input))
        val output = readFloats(processor.output)
        assertTrue("Expected DC to decay after one second, got ${output[output.lastIndex]}", abs(output[output.lastIndex]) < 0.01f)
        assertTrue("Expected first channel to decay, got ${output[output.lastIndex - 1]}", abs(output[output.lastIndex - 1]) < 0.01f)
    }

    @Test
    fun floatAndPcm16OutputsStayFiniteWithActiveControls() {
        val config = TestConfigProvider(
            tone = ToneParams(enabled = true, bassDb = 6f, trebleDb = -3f),
            balance = -0.25f,
            stereoWidth = StereoWidthParams(enabled = true, width = 1.4f),
        )
        val frames = 512
        val input = stereoSine(frames, 440.0, 0.6, antiPhase = true)
        val floatOutput = runFloat(config, input)
        assertTrue(floatOutput.all { it.isFinite() })

        val pcmProcessor = ToneStereoAudioProcessor(config)
        assertEquals(pcmStereo, pcmProcessor.configure(pcmStereo))
        pcmProcessor.flush()
        val pcmInput = ShortArray(frames * 2) { i -> (i % 16000 - 8000).toShort() }
        pcmProcessor.queueInput(pcmBuffer(pcmInput))
        val pcmOut = pcmProcessor.output
        assertEquals(frames * 2 * 2, pcmOut.remaining())
        val pcmSamples = readShorts(pcmOut)
        assertTrue(pcmSamples.isNotEmpty())

        val nanConfig = TestConfigProvider(
            tone = ToneParams(enabled = true, bassDb = Float.NaN, bassHz = Float.NaN),
            balance = Float.NaN,
            stereoWidth = StereoWidthParams(enabled = true, width = Float.NaN, crossoverHz = Float.NaN),
        )
        val nanOutput = runFloat(nanConfig, input)
        assertTrue(nanOutput.all { it.isFinite() })
    }
}
