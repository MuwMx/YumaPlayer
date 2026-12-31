/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.audiodsp.CustomEqualizerAudioProcessor
import re.muwmix.yuma.audiodsp.ParametricEQ

class EqualizerServiceProcessorLifecycleTest {

    @Test
    fun addAudioProcessorDeduplicatesSameInstance() {
        val service = EqualizerService()
        val processor = CustomEqualizerAudioProcessor()
        service.addAudioProcessor(processor)
        service.addAudioProcessor(processor)
        service.apply(ParametricEQ(preamp = -3.0, bands = emptyList()))

        service.removeAudioProcessor(processor)
        service.apply(null)

        assertTrue("processor must be removed only once", processor.isEnabled())
    }

    @Test
    fun removeAudioProcessorStopsSubsequentApply() {
        val service = EqualizerService()
        val processor = CustomEqualizerAudioProcessor()
        service.addAudioProcessor(processor)
        service.apply(ParametricEQ(preamp = -3.0, bands = emptyList()))
        assertTrue(processor.isEnabled())

        service.removeAudioProcessor(processor)
        service.apply(null)
        assertTrue(processor.isEnabled())

        service.apply(ParametricEQ(preamp = -6.0, bands = emptyList()))
        assertTrue(processor.isEnabled())
    }

    @Test
    fun addingProcessorWhileInactiveDisablesIt() {
        val service = EqualizerService()
        val processor = CustomEqualizerAudioProcessor()
        service.addAudioProcessor(processor)

        assertFalse(processor.isEnabled())
    }
}