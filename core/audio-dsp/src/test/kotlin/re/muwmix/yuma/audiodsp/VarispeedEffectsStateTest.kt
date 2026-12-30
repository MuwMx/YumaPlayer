// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.audiodsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class VarispeedEffectsStateTest {

    private val original = VarispeedEffect(1.0f, 0.0f)

    @Before
    fun setUp() {
        VarispeedEffectsState.reset()
    }

    @Test
    fun presetThenEnableTrackScopeResetsToOriginalOnNextTrack() {
        VarispeedEffectsState.applyPreset(VarispeedPresets.SlowedReverb)
        VarispeedEffectsState.setTrackScope("track-a", enabled = true)

        VarispeedEffectsState.onTrackChanged("track-b")

        assertEquals(original, VarispeedEffectsState.current)
        assertEquals(original, VarispeedEffectsState.state.value)
        assertNull(VarispeedEffectsState.scopedMediaId.value)
    }

    @Test
    fun enableTrackScopeThenPresetResetsToOriginalOnNextTrack() {
        VarispeedEffectsState.setTrackScope("track-a", enabled = true)
        VarispeedEffectsState.applyPreset(VarispeedPresets.SlowedReverb)

        VarispeedEffectsState.onTrackChanged("track-b")

        assertEquals(original, VarispeedEffectsState.current)
        assertEquals(original, VarispeedEffectsState.state.value)
        assertNull(VarispeedEffectsState.scopedMediaId.value)
    }

    @Test
    fun disablingTrackScopeResetsToOriginal() {
        VarispeedEffectsState.applyPreset(VarispeedPresets.SlowedReverb)
        VarispeedEffectsState.setTrackScope("track-a", enabled = true)

        VarispeedEffectsState.setTrackScope("track-a", enabled = false)

        assertEquals(original, VarispeedEffectsState.current)
        assertEquals(original, VarispeedEffectsState.state.value)
        assertNull(VarispeedEffectsState.scopedMediaId.value)
    }

    @Test
    fun sameTrackKeepsScopedPreset() {
        VarispeedEffectsState.applyPreset(VarispeedPresets.SlowedReverb)
        VarispeedEffectsState.setTrackScope("track-a", enabled = true)

        VarispeedEffectsState.onTrackChanged("track-a")

        assertEquals(VarispeedPresets.SlowedReverb.effect, VarispeedEffectsState.current)
        assertEquals("track-a", VarispeedEffectsState.scopedMediaId.value)
    }

    @Test
    fun globalPresetPersistsAcrossTracksWhenScopeIsOff() {
        VarispeedEffectsState.applyPreset(VarispeedPresets.SpedUp)

        VarispeedEffectsState.onTrackChanged("track-b")

        assertEquals(VarispeedPresets.SpedUp.effect, VarispeedEffectsState.current)
        assertNull(VarispeedEffectsState.scopedMediaId.value)
    }

    @Test
    fun nullTrackChangeKeepsActiveScope() {
        VarispeedEffectsState.applyPreset(VarispeedPresets.SlowedReverb)
        VarispeedEffectsState.setTrackScope("track-a", enabled = true)

        VarispeedEffectsState.onTrackChanged(null)

        assertEquals(VarispeedPresets.SlowedReverb.effect, VarispeedEffectsState.current)
        assertEquals("track-a", VarispeedEffectsState.scopedMediaId.value)
    }
}
