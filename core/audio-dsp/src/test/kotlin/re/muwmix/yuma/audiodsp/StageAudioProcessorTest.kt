/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StageAudioProcessorTest {

    @Test
    fun envelopeAlternatingLoudAndQuietBlocksStaysBoundedAndSmooth() {
        val fs = 48_000
        val blockFrames = 1_024
        val envelope = StageFloatGainEnvelope()
        val alternation = List(20) { i -> if (i % 2 == 0) 1.8f else 0.15f }
        var previousGain = envelope.gain
        var sawAttack = false

        for (peak in alternation) {
            envelope.update(peak, blockFrames, fs)
            val gain = envelope.gain
            val restore = envelope.restoreGain()
            assertTrue("gain must stay finite and positive: $gain", gain.isFinite() && gain > 0f)
            assertTrue("restore must stay finite and positive: $restore", restore.isFinite() && restore > 0f)
            val preScaled = peak * gain
            assertTrue("pre-scaled peak must stay within PCM range: $preScaled", preScaled <= 1.0001f)
            if (gain < previousGain - 1e-6f) sawAttack = true
            if (peak > 1f) {
                val restored = preScaled * restore
                assertTrue(
                    "dry headroom must be preserved: expected ~$peak, got $restored",
                    restored in peak * 0.99f..peak * 1.01f,
                )
            }
            previousGain = gain
        }
        assertTrue("expected attack on first loud block", sawAttack)
        assertEquals(
            "quiet blocks shorter than hold must not move the gain",
            1f / 1.8f,
            envelope.gain,
            1e-4f,
        )
    }

    @Test
    fun envelopeHoldsThenReleasesSlowlyWithoutJumps() {
        val fs = 48_000
        val blockFrames = 1_024
        val envelope = StageFloatGainEnvelope()
        envelope.update(2.0f, blockFrames, fs)
        assertEquals(0.5f, envelope.gain, 1e-6f)
        assertEquals(2.0f, envelope.restoreGain(), 1e-4f)

        var previousGain = envelope.gain
        var released = false
        var maxBlockStep = 0f
        // 0.2 s hold + 0.75 s release rounded up to whole blocks.
        repeat(50) {
            envelope.update(0.05f, blockFrames, fs)
            val gain = envelope.gain
            val step = gain - previousGain
            assertTrue("gain must not drop on quiet blocks: $gain < $previousGain", step >= -1e-6f)
            if (step > 1e-5f) released = true
            if (step > maxBlockStep) maxBlockStep = step
            val restore = envelope.restoreGain()
            if (gain < 1f) {
                assertEquals(1f / gain, restore, 1e-4f)
            }
            previousGain = gain
        }
        assertTrue("expected release after hold", released)
        assertTrue("release step per block too large: $maxBlockStep", maxBlockStep <= 0.02f)
        assertEquals("expected full release after hold+release", 1f, envelope.gain, 1e-6f)

        envelope.reset()
        assertEquals(1f, envelope.gain, 0f)
        assertEquals(1f, envelope.restoreGain(), 0f)
    }
}