/*
 * Copyright (C) 2026 MuwMix <https://github.com/MuwMix> (YumaPlayer)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package moe.rukamori.archivetune.ui.player.player_0

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import moe.rukamori.archivetune.audiodsp.CrossfadeConstants
import moe.rukamori.archivetune.audiodsp.TrackAnalysisResult
import moe.rukamori.archivetune.audiodsp.TransitionPlanner
import moe.rukamori.archivetune.playback.TransitionMarker
import moe.rukamori.archivetune.playback.crossfade.resolveCrossfadeTriggerAt

class TransitionMarkerTest {

    private val aggressiveness = CrossfadeConstants.Aggressiveness.STANDARD.name.lowercase()

    private fun clampMarker(
        markerMs: Long?,
        durationMs: Long,
        markerMediaId: String = "track-1",
        currentTrackId: String = "track-1",
    ): Long? = resolveTransitionMarkerMs(
        marker = markerMs?.let { TransitionMarker(markerMediaId, it) },
        currentTrackId = currentTrackId,
        durationMs = durationMs,
    )

    @Test
    fun theMarkerLandsExactlyOnTheTriggerTheServiceWillUse() {
        val analysis = TrackAnalysisResult(bpm = 129.8, mixOutTime = 84.0, contentEndTime = 95.0)
        val durationMs = 95_481L
        val positionMs = 12_000L

        val plan = TransitionPlanner.planSmartTransition(
            outgoingAnalysis = analysis,
            incomingAnalysis = null,
            currentDurationMs = durationMs,
            aggressiveness = aggressiveness,
            currentPositionMs = positionMs,
        )
        val triggerAt = resolveCrossfadeTriggerAt(
            automixEnabled = true,
            outgoingAnalysis = analysis,
            durationMs = durationMs,
            triggerOffsetMs = plan.triggerOffsetMs,
            planTriggerAtMs = plan.triggerAtMs,
        )
        val marker = clampMarker(triggerAt, durationMs)

        assertEquals(
            "marker drifted away from the audible start of the effect",
            plan.triggerAtMs,
            marker,
        )
    }

    @Test
    fun theMarkerNeverLandsOnAnExitPointTheServiceRejected() {
        val analysis = TrackAnalysisResult(bpm = 129.8, mixOutTime = 18.4, contentEndTime = 95.4)
        val durationMs = 95_481L
        val positionMs = 5_000L

        val plan = TransitionPlanner.planSmartTransition(
            outgoingAnalysis = analysis,
            incomingAnalysis = null,
            currentDurationMs = durationMs,
            aggressiveness = aggressiveness,
            currentPositionMs = positionMs,
        )
        val marker = clampMarker(plan.triggerAtMs, durationMs) ?: error("marker missing")

        assertEquals(plan.triggerAtMs, marker)
        assertEquals("marker must not sit on the discarded 18s point", marker >= 62_000L, true)
    }

    @Test
    fun theMarkerIsAbsentWhenNullOrOutsideTrackBounds() {
        assertNull(clampMarker(null, 95_481L))
        assertNull(clampMarker(0L, 95_481L))
        assertNull(clampMarker(95_481L, 95_481L))
        assertNull(clampMarker(100_000L, 95_481L))
        assertNull(clampMarker(50_000L, 0L))
    }

    @Test
    fun theMarkerStaysInsideTheTrack() {
        val durationMs = 180_000L
        val marker = clampMarker(170_000L, durationMs) ?: error("marker missing")

        assertEquals(true, marker > 0L)
        assertEquals(true, marker < durationMs)
    }

    @Test
    fun theMarkerIsRejectedWhenMediaIdDoesNotMatchCurrentTrack() {
        val marker = clampMarker(
            markerMs = 170_000L,
            durationMs = 180_000L,
            markerMediaId = "track-old",
            currentTrackId = "track-new",
        )

        assertNull(marker)
    }
}
