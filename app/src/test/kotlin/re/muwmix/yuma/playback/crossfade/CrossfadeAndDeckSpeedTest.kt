/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.crossfade

import androidx.media3.common.PlaybackParameters
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import re.muwmix.yuma.audiodsp.VarispeedEffect
import re.muwmix.yuma.audiodsp.VarispeedEffectsAudioProcessor
import re.muwmix.yuma.audiodsp.VarispeedEffectsState
import re.muwmix.yuma.audiodsp.VarispeedPresets

class CrossfadeAndDeckSpeedTest {

    @Before
    fun setUp() {
        VarispeedEffectsState.reset()
    }

    @After
    fun tearDown() {
        VarispeedEffectsState.reset()
    }

    @Test
    fun beatmatchPlaybackParameters_preservesPitchAndUserSpeed() {
        val pitch = 1.12f
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val ratios = listOf(0.9f, 1.0f, 1.08f, 1.2f)

        for (speed in speeds) {
            for (ratio in ratios) {
                val result = beatmatchPlaybackParameters(PlaybackParameters(speed, pitch), ratio)
                val expectedSpeed = (speed * ratio).coerceIn(0.25f, 4f)
                assertEquals(expectedSpeed, result.speed, 1e-4f)
                assertEquals(pitch, result.pitch, 0f)
            }
        }
    }

    @Test
    fun beatmatchPlaybackParameters_guardsInvalidTempoRatiosAndClamps() {
        val pitch = 0.94f
        val userParams = PlaybackParameters(1.25f, pitch)

        val negativeRatio = beatmatchPlaybackParameters(userParams, -1f)
        assertEquals(1.25f, negativeRatio.speed, 1e-4f)
        assertEquals(pitch, negativeRatio.pitch, 0f)

        val zeroRatio = beatmatchPlaybackParameters(userParams, 0f)
        assertEquals(1.25f, zeroRatio.speed, 1e-4f)
        assertEquals(pitch, zeroRatio.pitch, 0f)

        val nanRatio = beatmatchPlaybackParameters(userParams, Float.NaN)
        assertEquals(1.25f, nanRatio.speed, 1e-4f)
        assertEquals(pitch, nanRatio.pitch, 0f)

        val infiniteRatio = beatmatchPlaybackParameters(userParams, Float.POSITIVE_INFINITY)
        assertEquals(1.25f, infiniteRatio.speed, 1e-4f)
        assertEquals(pitch, infiniteRatio.pitch, 0f)

        assertEquals(4f, beatmatchPlaybackParameters(PlaybackParameters(3f, pitch), 2f).speed, 0f)
        assertEquals(0.25f, beatmatchPlaybackParameters(PlaybackParameters(0.5f, pitch), 0.1f).speed, 0f)
    }

    @Test
    fun pinOutgoingVarispeedForTrackChange_pinsOutgoingAndClearsIncoming() {
        val outgoing = VarispeedEffectsAudioProcessor()
        val incoming = VarispeedEffectsAudioProcessor()
        val current = VarispeedEffect(1.2f, 0.35f)
        incoming.pinnedEffect = VarispeedEffect(0.8f, 0f)

        pinOutgoingVarispeedForTrackChange(
            outgoing = outgoing,
            incoming = incoming,
            currentEffect = current,
            nextMediaId = "track-a",
        )

        assertEquals(current, outgoing.pinnedEffect)
        assertNull(incoming.pinnedEffect)
    }

    @Test
    fun pinOutgoingVarispeedForTrackChange_resetsTrackOnlyScopeOnTrackChange() {
        VarispeedEffectsState.applyPreset(VarispeedPresets.SpedUpReverb)
        VarispeedEffectsState.setTrackScope("track-a", enabled = true)
        val scopedEffect = VarispeedEffectsState.current
        val outgoing = VarispeedEffectsAudioProcessor()
        val incoming = VarispeedEffectsAudioProcessor()

        pinOutgoingVarispeedForTrackChange(
            outgoing = outgoing,
            incoming = incoming,
            currentEffect = scopedEffect,
            nextMediaId = "track-b",
        )

        assertEquals(scopedEffect, outgoing.pinnedEffect)
        assertNull(incoming.pinnedEffect)
        assertNull(VarispeedEffectsState.scopedMediaId.value)
        assertEquals(VarispeedEffect(), VarispeedEffectsState.current)
    }

    @Test
    fun mediaToWallClockMs_andRequiredBufferedMediaMs_scaleWithSpeed() {
        val speeds = listOf(0.75f, 1.25f, 1.5f, 2.0f)
        val mediaMs = 1_500L
        val wallBufferMs = 1_000L

        for (speed in speeds) {
            val effective = effectiveDeckSpeed(speed, 1f)
            assertEquals(speed, effective, 1e-4f)
            assertEquals((mediaMs / effective).toLong(), mediaToWallClockMs(mediaMs, effective))
            assertEquals((wallBufferMs * effective).toLong(), requiredBufferedMediaMs(wallBufferMs, effective))
        }
    }

    @Test
    fun mediaClockHelpers_useCombinedPlayerAndVarispeedSpeed() {
        val fast = effectiveDeckSpeed(1.5f, 2f)
        assertEquals(3f, fast, 0f)
        assertEquals(500L, mediaToWallClockMs(1_500L, fast))
        assertEquals(3_000L, requiredBufferedMediaMs(1_000L, fast))

        val slowed = effectiveDeckSpeed(0.75f, 2f)
        assertEquals(1.5f, slowed, 0f)
        assertEquals(1_000L, mediaToWallClockMs(1_500L, slowed))
        assertEquals(1_500L, requiredBufferedMediaMs(1_000L, slowed))
    }
}
