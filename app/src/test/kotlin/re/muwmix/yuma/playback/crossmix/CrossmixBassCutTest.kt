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
import kotlin.math.sqrt
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Drives the renderer directly to make sure the bass cut actually engages when a style asks for
 * it, and lets the low end back through once the hand-over is done.
 */
class CrossmixBassCutTest {
    private val sampleRate = 48_000
    private val toneHz = 50.0
    private val toneAmplitude = 0.25
    private val toneRms = toneAmplitude / sqrt(2.0)
    private val framesPerBlock = 5_760
    private val measureFrames = 2_880
    private val mediaPerBeatMs = 60_000.0

    @Test
    fun bassCutEngagesWhenStyleAsksForIt() {
        val processor = armedProcessor(CrossmixRole.Outgoing, calibrationMs = 180_000.0)

        val dry = renderRms(processor, beat = 3f)
        val cut = renderRms(processor, beat = 4f)

        assertTrue("dry signal should pass near full level: $dry vs $toneRms", dry > toneRms * 0.5)
        assertTrue("bass cut should remove the low tone: $cut vs $dry", cut < dry * 0.05)
    }

    @Test
    fun bassCutReleasesLowEndAfterHandover() {
        val processor = armedProcessor(CrossmixRole.Incoming, calibrationMs = 180_000.0)

        val cut = renderRms(processor, beat = 3f)
        val released = renderRms(processor, beat = 5f)

        assertTrue("low tone should be cut before the hand-over: $cut vs $toneRms", cut < toneRms * 0.1)
        assertTrue(
            "low tone should return after the hand-over: $released vs $cut/$toneRms",
            released > cut * 10 && released > toneRms * 0.6 && released < toneRms * 1.1,
        )
    }

    @Suppress("DEPRECATION")
    private fun armedProcessor(role: CrossmixRole, calibrationMs: Double): CrossmixTransitionAudioProcessor {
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
                calibrationMs = calibrationMs,
                calibrationNanos = 0L,
                swapBeat = 4f,
            ),
        )
        return processor
    }

    private fun renderRms(processor: CrossmixTransitionAudioProcessor, beat: Float): Double {
        processor.onInputTimestamp((beat * mediaPerBeatMs * 1_000.0).toLong())
        val input = ByteBuffer.allocateDirect(framesPerBlock * 2).order(ByteOrder.nativeOrder())
        for (frame in 0 until framesPerBlock) {
            val value = toneAmplitude * sin(2.0 * PI * toneHz * frame / sampleRate)
            input.putShort((value * 32_767.0).toInt().coerceIn(-32_768, 32_767).toShort())
        }
        input.flip()
        processor.queueInput(input)
        val output = processor.output
        val frames = output.remaining() / 2
        val start = frames - measureFrames
        var energy = 0.0
        for (frame in start until frames) {
            val value = output.getShort(frame * 2) / 32_768.0
            energy += value * value
        }
        return sqrt(energy / measureFrames)
    }
}
