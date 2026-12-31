/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.desktop.data.EqualizerSettings

class AudioFiltersTest {
    @Test
    fun `disabled equalizer produces no filter`() {
        val eq = EqualizerSettings(enabled = false, bands = List(10) { 4f }, bassBoost = 5f, preamp = 2f)
        assertEquals("", buildAudioFilter(eq))
    }

    @Test
    fun `enabled flat equalizer produces no filter`() {
        assertEquals("", buildAudioFilter(EqualizerSettings(enabled = true)))
    }

    @Test
    fun `builds mpv lavfi chain for preamp bass and non-flat bands`() {
        val bands = MutableList(10) { 0f }.apply {
            this[0] = 6f
            this[5] = -3.25f
            this[9] = 0.01f // below threshold, ignored
        }
        val filter = buildAudioFilter(
            EqualizerSettings(
                enabled = true,
                bands = bands,
                bassBoost = 3f,
                preamp = -2.5f,
                limiter = true,
            ),
        )
        assertEquals(
            "lavfi=[volume=-2.50dB,bass=g=3.00:f=100:t=q:w=0.7," +
                "equalizer=f=32:t=q:w=1.41:g=6.00," +
                "equalizer=f=1000:t=q:w=1.41:g=-3.25," +
                "alimiter=limit=0.95]",
            filter,
        )
    }

    @Test
    fun `limiter can be disabled and negative bands are preserved`() {
        val bands = MutableList(10) { 0f }.apply { this[2] = -4.5f }
        val filter = buildAudioFilter(
            EqualizerSettings(enabled = true, bands = bands, limiter = false),
        )
        assertFalse(filter.contains("alimiter"))
        assertTrue(filter.startsWith("lavfi=[equalizer=f=125:t=q:w=1.41:g=-4.50]"))
    }
}
