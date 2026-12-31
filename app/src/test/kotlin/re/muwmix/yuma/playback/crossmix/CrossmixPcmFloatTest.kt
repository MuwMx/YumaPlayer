/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.crossmix

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@Suppress("DEPRECATION")
class CrossmixPcmFloatTest {
    private val sampleRate = 48_000
    private val framesPerBlock = 1_024
    private val mediaPerBeatMs = 60_000.0
    private val calibrationMs = 180_000.0

    @Test
    fun configure_acceptsPcmFloatAndPcm16() {
        val floatFormat = AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_FLOAT)
        val floatProcessor = CrossmixTransitionAudioProcessor()
        assertEquals(floatFormat, floatProcessor.configure(floatFormat))
        assertTrue(floatProcessor.isActive())
        assertTrue(!floatProcessor.unsupported)

        val pcmFormat = AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT)
        val pcmProcessor = CrossmixTransitionAudioProcessor()
        assertEquals(pcmFormat, pcmProcessor.configure(pcmFormat))
        assertTrue(pcmProcessor.isActive())
        assertTrue(!pcmProcessor.unsupported)
    }

    @Test
    fun idleFloatAudioPassesThroughUnchanged() {
        val processor = CrossmixTransitionAudioProcessor()
        assertEquals(
            AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_FLOAT),
            processor.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_FLOAT)),
        )
        processor.flush()

        val input = floatInput(framesPerBlock, 2)
        val expected = readFloats(input)
        processor.queueInput(input)
        val output = processor.output

        assertEquals(framesPerBlock * 2 * 4, output.remaining())
        assertFloatOutputFinite(output)
        val actual = readFloats(output.duplicate())
        for (i in expected.indices) assertEquals(expected[i], actual[i], 0f)
    }

    @Test
    fun armedTransitionProcessesFloatAudioWithoutNonFiniteSamples() {
        val processor = armedProcessor(CrossmixRole.Incoming)
        processor.onInputTimestamp(calibrationMs.toLong() * 1_000L)
        processor.queueInput(floatInput(framesPerBlock, 2))
        val output = processor.output

        assertEquals(framesPerBlock * 2 * 4, output.remaining())
        assertFloatOutputFinite(output)
    }

    @Test
    fun pcm16AudioStillProcesses() {
        val processor = armedProcessor(CrossmixRole.Incoming, C.ENCODING_PCM_16BIT)
        processor.onInputTimestamp(calibrationMs.toLong() * 1_000L)
        val input = ByteBuffer.allocateDirect(framesPerBlock * 2 * 2).order(ByteOrder.nativeOrder())
        repeat(framesPerBlock) {
            val value = 0.25 * sin(2.0 * PI * 440.0 * it / sampleRate)
            input.putShort((value * 32_767.0).toInt().toShort())
            input.putShort((value * 32_767.0).toInt().toShort())
        }
        input.flip()
        processor.queueInput(input)
        val output = processor.output

        assertEquals(framesPerBlock * 2 * 2, output.remaining())
        val duplicate = output.duplicate().order(ByteOrder.nativeOrder())
        while (duplicate.hasRemaining()) duplicate.short
    }

    private fun armedProcessor(
        role: CrossmixRole,
        encoding: Int = C.ENCODING_PCM_FLOAT,
    ): CrossmixTransitionAudioProcessor {
        val processor = CrossmixTransitionAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(sampleRate, 2, encoding))
        processor.flush()
        processor.arm(
            CrossmixTransitionAudioProcessor.Script(
                role = role,
                style = CrossmixStyle.BassSwap,
                variation = 0,
                lengthBeats = 8f,
                anchorMs = 0.0,
                mediaPerBeatMs = mediaPerBeatMs,
                musicalBeatMs = mediaPerBeatMs,
                endBeat = 10f,
                calibrationMs = calibrationMs,
                calibrationNanos = 0L,
                swapBeat = 4f,
            ),
        )
        return processor
    }

    private fun floatInput(frames: Int, channels: Int): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(frames * channels * 4).order(ByteOrder.nativeOrder())
        for (frame in 0 until frames) {
            val value = 0.25f * sin(2.0 * PI * 440.0 * frame / sampleRate).toFloat()
            for (c in 0 until channels) buffer.putFloat(value)
        }
        buffer.flip()
        return buffer
    }

    private fun readFloats(buffer: ByteBuffer): FloatArray {
        val duplicate = buffer.duplicate().order(ByteOrder.nativeOrder())
        val result = FloatArray(duplicate.remaining() / 4)
        for (i in result.indices) result[i] = duplicate.float
        return result
    }

    private fun assertFloatOutputFinite(buffer: ByteBuffer) {
        val duplicate = buffer.duplicate().order(ByteOrder.nativeOrder())
        while (duplicate.hasRemaining()) {
            val sample = duplicate.float
            assertTrue("non-finite float sample: $sample", sample.isFinite())
        }
    }
}
