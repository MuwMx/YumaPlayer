/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.audiodsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomEqualizerAudioProcessorTest {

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
}
