/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.crossmix

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Drives the renderer through its post-transition finish: the beat-lock delay has to reach exact
 * zero before going idle, and a loud incoming track must not get stuck on its limiter.
 */
class CrossmixAutoCompleteTest {
    private val sampleRate = 48_000
    private val framesPerBlock = 5_760
    private val bufferTimestampUs = framesPerBlock * 1_000_000L / sampleRate
    private val mediaPerBeatMs = 60_000.0
    private val startTimestampUs = 180_000_000L

    @Test
    fun incomingDelaySettlesToExactZeroBeforeIdle() {
        val processor = armedProcessor(CrossmixRole.Incoming)
        processor.setBeatLockDelay(5.0)
        var timestampUs = startTimestampUs

        var guard = 0
        while (processor.currentDelayMs < 4.9 && guard < 50) {
            pumpBuffer(processor, sample = 8_192, timestampUs = timestampUs)
            timestampUs += bufferTimestampUs
            guard++
        }
        assertTrue("delay should build up: ${processor.currentDelayMs}", processor.currentDelayMs >= 4.9)
        assertFalse("processor should still be active before finish", processor.idle)

        processor.finish()
        var idle = false
        for (i in 0 until 50) {
            pumpBuffer(processor, sample = 8_192, timestampUs = timestampUs)
            timestampUs += bufferTimestampUs
            if (processor.currentDelayMs > 0.0) {
                assertFalse(
                    "processor went idle with delay ${processor.currentDelayMs}",
                    processor.idle,
                )
            }
            if (processor.idle) {
                idle = true
                break
            }
        }
        assertTrue("processor should become idle within the buffer cap", idle)
        assertEquals(0.0, processor.currentDelayMs, 0.0)
    }

    @Test
    fun loudIncomingTrackFinishesWithoutHangingAndStaysWithinLimiter() {
        val rawInput = (0.98f * 32_767f).roundToInt().toShort()
        val processor = armedProcessor(CrossmixRole.Incoming)
        processor.setBeatLockDelay(5.0)
        var timestampUs = startTimestampUs

        var guard = 0
        while (processor.currentDelayMs < 4.9 && guard < 50) {
            pumpBuffer(processor, sample = rawInput, timestampUs = timestampUs)
            timestampUs += bufferTimestampUs
            guard++
        }
        assertTrue("delay should build up: ${processor.currentDelayMs}", processor.currentDelayMs >= 4.9)

        processor.finish()
        var idle = false
        var lastOutput: ByteBuffer? = null
        for (i in 0 until 100) {
            lastOutput = pumpBuffer(processor, sample = rawInput, timestampUs = timestampUs)
            timestampUs += bufferTimestampUs
            if (processor.idle) {
                idle = true
                break
            }
        }
        assertTrue("loud incoming track should still finish within the buffer cap", idle)
        assertEquals(0.0, processor.currentDelayMs, 0.0)
        val output = requireNotNull(lastOutput)
        val last = output.getShort(output.limit() - 2)
        val level = abs(last / 32_767f)
        assertTrue("last sample should still be audible: $last", last.toInt() != 0)
        assertEquals("last sample should keep the raw input's sign", rawInput > 0, last > 0)
        assertTrue("last sample must not hard-clip: $last", abs(last.toInt()) < Short.MAX_VALUE)
        assertTrue("last sample should be finite", level.isFinite())
        assertTrue(
            "limiter should hold the last sample under its knee: $level ($last)",
            level <= 0.89f,
        )
    }

    @Test
    fun varispeedSpeedScalesBeatAdvancement() {
        val unity = armedProcessor(CrossmixRole.Incoming).apply { varispeedSpeedProvider = { 1.0f } }
        val faster = armedProcessor(CrossmixRole.Incoming).apply { varispeedSpeedProvider = { 1.25f } }

        pumpBuffer(unity, sample = 0, timestampUs = startTimestampUs)
        pumpBuffer(faster, sample = 0, timestampUs = startTimestampUs)
        val unityStartBeat = unity.currentBeat
        val fasterStartBeat = faster.currentBeat

        pumpBuffer(unity, sample = 0)
        pumpBuffer(faster, sample = 0)
        val unityAdvance = unity.currentBeat - unityStartBeat
        val fasterAdvance = faster.currentBeat - fasterStartBeat

        assertTrue("unity beat should advance: $unityAdvance", unityAdvance > 0f)
        assertTrue("faster beat should advance: $fasterAdvance", fasterAdvance > unityAdvance)
        assertEquals(1.25f, fasterAdvance / unityAdvance, 1e-3f)
    }

    @Suppress("DEPRECATION")
    private fun armedProcessor(role: CrossmixRole): CrossmixTransitionAudioProcessor {
        val processor = CrossmixTransitionAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(sampleRate, 1, C.ENCODING_PCM_16BIT))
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
                calibrationMs = 180_000.0,
                calibrationNanos = 0L,
                swapBeat = 4f,
            ),
        )
        return processor
    }

    private fun pumpBuffer(
        processor: CrossmixTransitionAudioProcessor,
        sample: Short,
        timestampUs: Long? = null,
    ): ByteBuffer {
        timestampUs?.let { processor.onInputTimestamp(it) }
        val input = ByteBuffer.allocateDirect(framesPerBlock * 2).order(ByteOrder.nativeOrder())
        for (frame in 0 until framesPerBlock) input.putShort(sample)
        input.flip()
        processor.queueInput(input)
        return processor.output
    }
}
