/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test
import re.muwmix.yuma.ui.player.player_0.effectivePlaybackSpeed
import re.muwmix.yuma.ui.player.player_0.interpolateLyricsProgressMs

class LyricsInlineProgressTest {

    private val anchorMs = 10_000L
    private val msNanos = 1_000_000L

    @Test
    fun interpolationScalesWithPlaybackSpeedOver400ms() {
        assertEquals(anchorMs + 300L, interpolateLyricsProgressMs(anchorMs, 400L * msNanos, 0.75f))
        assertEquals(anchorMs + 400L, interpolateLyricsProgressMs(anchorMs, 400L * msNanos, 1.0f))
        assertEquals(anchorMs + 500L, interpolateLyricsProgressMs(anchorMs, 400L * msNanos, 1.25f))
        assertEquals(anchorMs + 600L, interpolateLyricsProgressMs(anchorMs, 400L * msNanos, 1.5f))
        assertEquals(anchorMs + 800L, interpolateLyricsProgressMs(anchorMs, 400L * msNanos, 2.0f))
    }

    @Test
    fun interpolationScalesWithPlaybackSpeedOver800ms() {
        assertEquals(anchorMs + 600L, interpolateLyricsProgressMs(anchorMs, 800L * msNanos, 0.75f))
        assertEquals(anchorMs + 800L, interpolateLyricsProgressMs(anchorMs, 800L * msNanos, 1.0f))
        assertEquals(anchorMs + 1000L, interpolateLyricsProgressMs(anchorMs, 800L * msNanos, 1.25f))
        assertEquals(anchorMs + 1200L, interpolateLyricsProgressMs(anchorMs, 800L * msNanos, 1.5f))
        assertEquals(anchorMs + 1600L, interpolateLyricsProgressMs(anchorMs, 800L * msNanos, 2.0f))
    }

    @Test
    fun negativeElapsedTimeReturnsAnchor() {
        assertEquals(anchorMs, interpolateLyricsProgressMs(anchorMs, -1L, 1.0f))
        assertEquals(anchorMs, interpolateLyricsProgressMs(anchorMs, -500L * msNanos, 2.0f))
    }

    @Test
    fun elapsedTimeBeyondWallClockWindowReturnsAnchor() {
        assertEquals(anchorMs, interpolateLyricsProgressMs(anchorMs, 1_000_000_001L, 1.0f))
        assertEquals(anchorMs, interpolateLyricsProgressMs(anchorMs, 1_500L * msNanos, 2.0f))
    }

    @Test
    fun windowBoundariesAreInclusive() {
        assertEquals(anchorMs, interpolateLyricsProgressMs(anchorMs, 0L, 2.0f))
        assertEquals(anchorMs + 2000L, interpolateLyricsProgressMs(anchorMs, 1_000_000_000L, 2.0f))
    }

    @Test
    fun effectivePlaybackSpeedMultipliesValidSpeeds() {
        assertEquals(1.0f, effectivePlaybackSpeed(1.0f, 1.0f), 0f)
        assertEquals(1.25f, effectivePlaybackSpeed(1.25f, 1.0f), 1e-6f)
        assertEquals(1.25f, effectivePlaybackSpeed(1.0f, 1.25f), 1e-6f)
        assertEquals(1.5625f, effectivePlaybackSpeed(1.25f, 1.25f), 1e-6f)
        assertEquals(1.2f, effectivePlaybackSpeed(1.5f, 0.8f), 1e-6f)
    }

    @Test
    fun effectivePlaybackSpeedFallsBackForInvalidValues() {
        assertEquals(1.5f, effectivePlaybackSpeed(0f, 1.5f), 0f)
        assertEquals(1.5f, effectivePlaybackSpeed(1.5f, 0f), 0f)
        assertEquals(1.2f, effectivePlaybackSpeed(-1.5f, 1.2f), 0f)
        assertEquals(1.2f, effectivePlaybackSpeed(1.2f, -1.5f), 0f)
        assertEquals(1.5f, effectivePlaybackSpeed(Float.NaN, 1.5f), 0f)
        assertEquals(1.5f, effectivePlaybackSpeed(1.5f, Float.NaN), 0f)
        assertEquals(1.5f, effectivePlaybackSpeed(Float.POSITIVE_INFINITY, 1.5f), 0f)
        assertEquals(1.2f, effectivePlaybackSpeed(1.2f, Float.NEGATIVE_INFINITY), 0f)
        assertEquals(1.0f, effectivePlaybackSpeed(Float.NaN, Float.NaN), 0f)
    }
}
