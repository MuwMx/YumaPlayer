/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.audiodsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

@Suppress("DEPRECATION")
class CustomEqualizerAudioProcessorTest {

    private val stereoFormat = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)

    private fun pcm16Buffer(samples: ShortArray): ByteBuffer {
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

    private fun latencyFrames(format: AudioProcessor.AudioFormat): Int =
        PeakLimiter().apply { configure(format.sampleRate, format.channelCount) }.latencyFrames

    private fun trimLatency(combined: ShortArray, format: AudioProcessor.AudioFormat): ShortArray {
        val drop = latencyFrames(format) * format.channelCount
        return if (combined.size >= drop) combined.copyOfRange(drop, combined.size) else ShortArray(0)
    }

    private fun drainAndTrim(
        processor: CustomEqualizerAudioProcessor,
        first: ShortArray,
        format: AudioProcessor.AudioFormat,
    ): ShortArray {
        processor.queueEndOfStream()
        processor.queueInput(AudioProcessor.EMPTY_BUFFER)
        val tail = readShorts(processor.output)
        val combined = ShortArray(first.size + tail.size)
        System.arraycopy(first, 0, combined, 0, first.size)
        System.arraycopy(tail, 0, combined, first.size, tail.size)
        return trimLatency(combined, format)
    }

    private fun runProfile(
        profile: ParametricEQ,
        input: ShortArray,
        format: AudioProcessor.AudioFormat = stereoFormat,
    ): ShortArray {
        val processor = CustomEqualizerAudioProcessor()
        assertEquals(format, processor.configure(format))
        processor.applyProfile(profile)
        processor.flush()
        processor.queueInput(pcm16Buffer(input))
        val first = readShorts(processor.output)
        return drainAndTrim(processor, first, format)
    }

    private fun stereoSine(
        frames: Int,
        freqHz: Double,
        amplitude: Double,
        startFrame: Int = 0,
        sampleRate: Int = 48_000,
    ): ShortArray {
        val result = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val sample = (sin(2.0 * PI * freqHz * (startFrame + i) / sampleRate) * amplitude).toInt().toShort()
            result[i * 2] = sample
            result[i * 2 + 1] = sample
        }
        return result
    }

    private fun maxAbs(
        samples: ShortArray,
        channels: Int,
        channel: Int,
        fromFrame: Int = 0,
        toFrame: Int = samples.size / channels,
    ): Int {
        var peak = 0
        for (frame in fromFrame until toFrame) {
            val value = abs(samples[frame * channels + channel].toInt())
            if (value > peak) peak = value
        }
        return peak
    }

    @Test
    fun queueEndOfStream_isIdempotentAndTerminatesInFiniteSteps() {
        val processor = CustomEqualizerAudioProcessor()
        val format = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT)
        assertEquals(format, processor.configure(format))
        processor.flush()

        var steps = 0
        while (!processor.isEnded && steps < 10) {
            processor.queueEndOfStream()
            processor.queueInput(AudioProcessor.EMPTY_BUFFER)
            processor.output
            steps++
        }

        assertTrue(processor.isEnded)
        assertTrue(steps in 1..2)

        processor.flush()
        assertFalse(processor.isEnded)
    }

    @Test
    fun tenMillisecondCrossfadeTransitionsSmoothlyWithoutLargeJumps() {
        val processor = CustomEqualizerAudioProcessor()
        assertEquals(stereoFormat, processor.configure(stereoFormat))
        processor.flush()
        val frames = 4096
        val profileA = ParametricEQ(
            preamp = 0.0,
            bands = listOf(ParametricEQBand(1000.0, -6.0, 1.41, FilterType.PK, true)),
        )
        val profileB = ParametricEQ(
            preamp = 0.0,
            bands = listOf(ParametricEQBand(1000.0, 6.0, 1.41, FilterType.PK, true)),
        )

        processor.applyProfile(profileA)
        processor.queueInput(pcm16Buffer(stereoSine(frames, 1000.0, 4000.0, startFrame = 0)))
        processor.output

        processor.applyProfile(profileB)
        processor.queueInput(pcm16Buffer(stereoSine(frames, 1000.0, 4000.0, startFrame = frames)))
        val out2 = readShorts(processor.output)

        var maxDelta = 0
        for (i in 2 until out2.size step 2) {
            val delta = abs(out2[i].toInt() - out2[i - 2].toInt())
            if (delta > maxDelta) maxDelta = delta
        }
        assertTrue("Inter-sample jump too large during crossfade: $maxDelta", maxDelta < 2500)

        val earlyPeak = maxAbs(out2, 2, 0, 0, 100)
        val latePeak = maxAbs(out2, 2, 0, frames - 200, frames)
        assertTrue(
            "Expected transition from quiet to loud profile, early=$earlyPeak late=$latePeak",
            latePeak > earlyPeak * 2,
        )
    }

    @Test
    fun inactiveBandsAreBypassedExactly() {
        val frames = 2048
        val input = stereoSine(frames, 1000.0, 4000.0)
        val profiles = listOf(
            ParametricEQ(
                preamp = 0.0,
                bands = listOf(ParametricEQBand(1000.0, 0.04, 1.41, FilterType.PK, true)),
            ),
            ParametricEQ(
                preamp = 0.0,
                bands = listOf(ParametricEQBand(1000.0, 9.0, 1.41, FilterType.PK, false)),
            ),
        )
        for (profile in profiles) {
            val output = runProfile(profile, input)
            assertArrayEquals(input, output)
        }
    }

    @Test
    fun splitGainStagingAppliesPreampAndOutputGain() {
        val frames = 2048
        val input = ShortArray(frames * 2) { 10_000 }
        val profiles = listOf(
            Triple(ParametricEQ(preamp = -6.0, bands = emptyList()), -6.0, 0.0),
            Triple(ParametricEQ(preamp = 0.0, bands = emptyList(), outputGain = 3.0), 0.0, 3.0),
            Triple(ParametricEQ(preamp = -6.0, bands = emptyList(), outputGain = 3.0), -6.0, 3.0),
        )
        for ((profile, preampDb, outputDb) in profiles) {
            val output = runProfile(profile, input)
            val expected = 10_000.0 * 10.0.pow((preampDb + outputDb) / 20.0)
            assertEquals(expected, output[200].toDouble(), 2.0)
            assertEquals(expected, output[201].toDouble(), 2.0)
        }
    }

    @Test
    fun autoPreampReducesEffectivePreampByPeakBoost() {
        val frames = 8192
        val input = stereoSine(frames, 1000.0, 4000.0)
        val band = ParametricEQBand(1000.0, 6.0, 1.41, FilterType.PK, true)
        val boosted = runProfile(ParametricEQ(preamp = 0.0, bands = listOf(band)), input)
        val auto = runProfile(ParametricEQ(preamp = 0.0, bands = listOf(band), autoPreamp = true), input)
        val from = frames / 2
        val inputPeak = maxAbs(input, 2, 0, from)
        val boostedPeak = maxAbs(boosted, 2, 0, from)
        val autoPeak = maxAbs(auto, 2, 0, from)

        assertTrue("Boosted profile should be louder than input: $boostedPeak vs $inputPeak", boostedPeak > inputPeak * 1.5)
        assertTrue(
            "Auto preamp should keep peak near original: $autoPeak vs $inputPeak (boosted=$boostedPeak)",
            autoPeak in (inputPeak * 0.85).toInt()..(inputPeak * 1.2).toInt(),
        )
        assertTrue("Auto preamp should reduce output: $autoPeak vs $boostedPeak", autoPeak < boostedPeak * 0.7)
    }

    @Test
    fun autoPreampDoesNotCancelOutputGainDb() {
        val frames = 8192
        val input = stereoSine(frames, 1000.0, 4000.0)
        val band = ParametricEQBand(1000.0, 6.0, 1.41, FilterType.PK, true)
        val flatOutput = runProfile(
            ParametricEQ(preamp = 0.0, bands = listOf(band), outputGain = 0.0, autoPreamp = true),
            input,
        )
        val boostedOutput = runProfile(
            ParametricEQ(preamp = 0.0, bands = listOf(band), outputGain = 4.0, autoPreamp = true),
            input,
        )
        val from = frames / 2
        val flatPeak = maxAbs(flatOutput, 2, 0, from)
        val boostedPeak = maxAbs(boostedOutput, 2, 0, from)
        val ratio = boostedPeak.toDouble() / flatPeak.coerceAtLeast(1)
        assertTrue(
            "Expected +4 dB outputGain to remain intact, ratio=$ratio (flat=$flatPeak boosted=$boostedPeak)",
            ratio > 1.4,
        )

        val processor = CustomEqualizerAudioProcessor(useLegacyLimiter = false)
        assertEquals(stereoFormat, processor.configure(stereoFormat))
        processor.applyProfile(
            ParametricEQ(preamp = 0.0, bands = listOf(band), outputGain = 4.0, autoPreamp = true),
        )
        processor.flush()
        processor.queueInput(pcm16Buffer(input))
        processor.output
        val cutDb = processor.lastAutoPreampCutDb
        assertTrue("Expected auto preamp cut around EQ peak, got $cutDb", cutDb in 4.0..8.0)
    }

    @Test
    fun softClipToPcmIsBoundedAndSmoothAboveKnee() {
        assertEquals(toPcm(0.5), CustomEqualizerAudioProcessor.softClipToPcm(0.5))
        assertEquals((-toPcm(0.5)).toShort(), CustomEqualizerAudioProcessor.softClipToPcm(-0.5))
        val hardClipped = toPcm(1.05)
        val softClipped = CustomEqualizerAudioProcessor.softClipToPcm(1.05)
        assertTrue("Expected soft clip below hard clip: $softClipped vs $hardClipped", softClipped < hardClipped)
        assertTrue("Expected soft clip near ceiling: $softClipped", softClipped.toInt() > 32_000)
        val larger = CustomEqualizerAudioProcessor.softClipToPcm(2.0)
        assertTrue("Soft clip should stay monotonic: $larger vs $softClipped", larger >= softClipped)
        assertTrue("Soft clip must stay bounded: $larger", larger.toInt() in -32_768..32_767)
        val negativeLarger = CustomEqualizerAudioProcessor.softClipToPcm(-2.0)
        assertTrue(
            "Soft clip should be symmetric within one LSB: $negativeLarger vs -$larger",
            abs(-larger - negativeLarger.toInt()) <= 1,
        )
    }

    @Test
    fun pcm16FallbackSoftLimitsBoostedPeaksWithoutLegacyLimiter() {
        val processor = CustomEqualizerAudioProcessor(useLegacyLimiter = false)
        assertEquals(stereoFormat, processor.configure(stereoFormat))
        val profile = ParametricEQ(preamp = 3.0, bands = emptyList())
        processor.applyProfile(profile)
        processor.flush()
        val input = ShortArray(1024) { 26_000 }
        processor.queueInput(pcm16Buffer(input))
        val output = readShorts(processor.output)
        val peak = output.maxOf { abs(it.toInt()) }
        assertTrue("Expected soft-limited peak near ceiling, got $peak", peak in 31_000..32_766)
    }

    @Test
    fun floatOutputPreservesHeadroomAboveUnityWithoutLegacyLimiter() {
        val floatFormat = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
        val processor = CustomEqualizerAudioProcessor(useLegacyLimiter = false)
        assertEquals(floatFormat, processor.configure(floatFormat))
        processor.applyProfile(ParametricEQ(preamp = 6.0, bands = emptyList()))
        processor.flush()
        val input = FloatArray(512) { 0.8f }
        processor.queueInput(floatBuffer(input))
        val output = readFloats(processor.output)
        val peak = output.maxOf { abs(it) }
        val expected = 0.8f * 10.0.pow(6.0 / 20.0).toFloat()
        assertEquals(expected, peak, 1e-3f)
        assertTrue("Expected headroom above 1.0, got $peak", peak > 1.5f)
    }

    @Test
    fun channelRoutingOnlyModifiesSelectedChannel() {
        val frames = 8192
        val input = stereoSine(frames, 1000.0, 3000.0)
        val from = frames / 2
        val inputPeak = maxAbs(input, 2, 0, from)
        for (channel in listOf(EqChannel.LEFT, EqChannel.RIGHT)) {
            val band = ParametricEQBand(1000.0, 6.0, 1.41, FilterType.PK, true, channel = channel)
            val output = runProfile(ParametricEQ(preamp = 0.0, bands = listOf(band)), input)
            val leftPeak = maxAbs(output, 2, 0, from)
            val rightPeak = maxAbs(output, 2, 1, from)
            when (channel) {
                EqChannel.LEFT -> {
                    assertTrue("Left should be boosted: $leftPeak vs $inputPeak", leftPeak > inputPeak * 1.5)
                    assertTrue("Right should be unchanged: $rightPeak vs $inputPeak", abs(rightPeak - inputPeak) <= 1)
                }
                EqChannel.RIGHT -> {
                    assertTrue("Right should be boosted: $rightPeak vs $inputPeak", rightPeak > inputPeak * 1.5)
                    assertTrue("Left should be unchanged: $leftPeak vs $inputPeak", abs(leftPeak - inputPeak) <= 1)
                }
                EqChannel.STEREO -> Unit
            }
            val untouched = if (channel == EqChannel.LEFT) 1 else 0
            for (frame in 0 until frames) {
                val diff = abs(output[frame * 2 + untouched].toInt() - input[frame * 2 + untouched].toInt())
                assertTrue("Untouched channel changed by $diff at frame $frame", diff <= 1)
            }
        }
    }
}
