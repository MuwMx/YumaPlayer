/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

/*
 * Copyright (C) 2026 MuwMix <https://github.com/MuwMix> (YumaPlayer)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package re.muwmix.yuma.playback.crossfade

import re.muwmix.yuma.playback.PlaybackConstants

import androidx.media3.common.C
import androidx.media3.common.Player
import kotlin.math.roundToLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import re.muwmix.yuma.audiodsp.CrossfadeConstants
import re.muwmix.yuma.audiodsp.TransitionPlanner
import re.muwmix.yuma.constants.TransitionMode
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.TransitionMarker
import re.muwmix.yuma.playback.bumpCrossfadePlanGeneration
import re.muwmix.yuma.playback.crossfadePlanGeneration
import re.muwmix.yuma.playback.crossfade.effectiveCrossfadeDuration
import re.muwmix.yuma.playback.audio.isPlayerInitialized
import re.muwmix.yuma.playback.isCastConnected
import re.muwmix.yuma.playback.smart.TrackAnalyzer
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

private const val FAST_ANALYSIS_TIMEOUT_MS = 500L

internal fun MusicService.scheduleCrossfade() {
    if (!isPlayerInitialized()) return
    if (transitionMode == TransitionMode.CROSSMIX) {
        if (isCrossmixDirectorInitialized && !crossfadeState.isCrossfading) {
            crossmixDirector.schedule()
        }
        return
    }
    if (isCastConnected()) {
        cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
        return
    }
    if (!crossfadeState.crossfadeEnabled) {
        crossfadeState.crossfadeTriggerJob?.cancel()
        crossfadeState.crossfadeTriggerJob = null
        crossfadeState.activeCrossfadeScheduledKey = null
        releaseSecondaryCrossfadePlayer()
        updateTransitionMarker(null)
        return
    }
    if (crossfadeState.isCrossfading) {
        Timber.tag("MusicServiceCrossfade").d("scheduleCrossfade bail: already crossfading")
        return
    }
    if (!player.playWhenReady) {
        Timber.tag("MusicServiceCrossfade").d("scheduleCrossfade bail: not playWhenReady")
        localPlayer.pauseAtEndOfMediaItems = false
        releaseSecondaryCrossfadePlayer()
        return
    }

    val earlyTarget = resolveCrossfadeTarget()
    val earlyMediaId = player.currentMediaItem?.mediaId
    if (earlyTarget != null && earlyMediaId != null &&
        crossfadeState.crossfadeTriggerJob?.isActive == true &&
        crossfadeState.activeCrossfadeScheduledKey == (earlyMediaId to earlyTarget)
    ) {
        return
    }

    val currentGeneration = bumpCrossfadePlanGeneration()
    crossfadeState.crossfadeTriggerJob?.cancel()
    crossfadeState.crossfadeTriggerJob = null
    crossfadeState.activeCrossfadeScheduledKey = if (earlyTarget != null && earlyMediaId != null) {
        earlyMediaId to earlyTarget
    } else {
        null
    }

    val target = resolveCrossfadeTarget()
    val duration = player.duration
    val effectiveDuration = re.muwmix.yuma.audiodsp.effectiveCrossfadeDuration(
        duration,
        crossfadeState.crossfadeDurationMs,
    )
    if (target == null || effectiveDuration == null) {
        Timber.tag("MusicServiceCrossfade").d("scheduleCrossfade bail: target=${target?.mediaId} effectiveDuration=$effectiveDuration duration=$duration items=${player.mediaItemCount} state=${player.playbackState}")
        localPlayer.pauseAtEndOfMediaItems = false
        releaseSecondaryCrossfadePlayer()
        crossfadeState.activeAutomixPlan = null
        crossfadeState.activeCrossfadeScheduledKey = null
        updateTransitionMarker(null)
        return
    }
    val useAutomix = crossfadeState.automixEnabled
    Timber.tag("MusicServiceCrossfade").d("scheduleCrossfade: enabled=${crossfadeState.crossfadeEnabled}, durationMs=${crossfadeState.crossfadeDurationMs}, automix=$useAutomix")
    Timber.tag("MusicServiceCrossfade").d("scheduleCrossfade armed for target: ${target.mediaId} at index ${target.index}")

    val currentMediaId = player.currentMediaItem?.mediaId ?: return
    val currentIndex = player.currentMediaItemIndex

    if (useAutomix) {
        kickOffTrackAnalysis(player.currentMediaItem)
        kickOffTrackAnalysis(
            if (target.index in 0 until player.mediaItemCount) player.getMediaItemAt(target.index) else null,
        )
    }

    var outgoingAnalysis = if (useAutomix) TrackAnalyzer.getCached(currentMediaId) else null
    var incomingAnalysis = if (useAutomix) TrackAnalyzer.getCached(target.mediaId) else null
    val automixAggr = CrossfadeConstants.Aggressiveness.STANDARD.name.lowercase()
    val resolvedPreferred = TransitionPlanner.resolvePreferredDurationMs(crossfadeState.automixTransitionPreset, effectiveDuration)

    var automixPlan = if (useAutomix && outgoingAnalysis != null) {
        TransitionPlanner.planSmartTransition(
            outgoingAnalysis = outgoingAnalysis,
            incomingAnalysis = incomingAnalysis,
            currentDurationMs = duration,
            preferredDurationMs = resolvedPreferred,
            aggressiveness = automixAggr,
            currentPositionMs = player.currentPosition,
        ).also { crossfadeState.activeAutomixPlan = it }
    } else if (useAutomix) {
        TransitionPlanner.planTransition(
            currentDurationMs = duration,
            preferredDurationMs = resolvedPreferred,
            aggressiveness = automixAggr,
        ).also { crossfadeState.activeAutomixPlan = it }
    } else {
        crossfadeState.activeAutomixPlan = null
        null
    }

    var plannedDuration = automixPlan?.durationMs ?: effectiveDuration
    var triggerOffset = automixPlan?.triggerOffsetMs ?: effectiveDuration
    var triggerAt = computeCrossfadeTriggerAt(
        outgoingAnalysis = outgoingAnalysis,
        duration = duration,
        triggerOffset = triggerOffset,
        automixPlanTriggerAtMs = automixPlan?.triggerAtMs,
    )
    updateTransitionMarker(TransitionMarker(currentMediaId, triggerAt))
    var prepareAhead = automixPlan?.prepareAheadMs ?: PlaybackConstants.CROSSFADE_PREPARE_AHEAD_MS

    crossfadeState.activeCrossfadeScheduledKey = currentMediaId to target
    crossfadeState.crossfadeTriggerJob =
        scope.launch {
            crossfadeState.hasPreparedSecondaryPlayer = false
            var hasPrimedIncomingPlayer = false
            var isPlanFrozen = false
            var handedOffToCrossfade = false
            try {
                while (isActive) {
                    if (!crossfadeState.crossfadeEnabled || crossfadeState.isCrossfading) return@launch
                    if (crossfadePlanGeneration.get() != currentGeneration) return@launch
                    if (player.currentMediaItem?.mediaId != currentMediaId || player.currentMediaItemIndex != currentIndex) {
                        return@launch
                    }
                    if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                        return@launch
                    }
                    if (!player.playWhenReady) {
                        return@launch
                    }

                    if (useAutomix && !isPlanFrozen && (outgoingAnalysis == null || (incomingAnalysis == null && (automixPlan?.incomingStartMs ?: 0L) == 0L))) {
                        val recomputeStartGeneration = crossfadePlanGeneration.get()
                        val recomputeStartPosition = player.currentPosition
                        val latestOutgoing = TrackAnalyzer.getCached(currentMediaId)
                        val latestIncoming = TrackAnalyzer.getCached(target.mediaId)
                        if (latestOutgoing != null && latestOutgoing != outgoingAnalysis) {
                            val newPlan = TransitionPlanner.planSmartTransition(
                                outgoingAnalysis = latestOutgoing,
                                incomingAnalysis = latestIncoming,
                                currentDurationMs = duration,
                                preferredDurationMs = TransitionPlanner.resolvePreferredDurationMs(crossfadeState.automixTransitionPreset, effectiveDuration),
                                aggressiveness = automixAggr,
                                currentPositionMs = recomputeStartPosition,
                            )
                            if (!isPlanFrozen && isPlanGenerationCurrent(recomputeStartGeneration, currentMediaId, target.mediaId, recomputeStartPosition)) {
                                outgoingAnalysis = latestOutgoing
                                incomingAnalysis = latestIncoming
                                automixPlan = newPlan
                                crossfadeState.activeAutomixPlan = newPlan
                                plannedDuration = newPlan.durationMs
                                triggerOffset = newPlan.triggerOffsetMs
                                triggerAt = computeCrossfadeTriggerAt(
                                    outgoingAnalysis = latestOutgoing,
                                    duration = duration,
                                    triggerOffset = triggerOffset,
                                    automixPlanTriggerAtMs = newPlan.triggerAtMs,
                                )
                                updateTransitionMarker(TransitionMarker(currentMediaId, triggerAt))
                                prepareAhead = newPlan.prepareAheadMs ?: PlaybackConstants.CROSSFADE_PREPARE_AHEAD_MS
                            }
                        } else {
                            val currentOutgoing = outgoingAnalysis
                            if (latestIncoming != null && latestIncoming != incomingAnalysis && currentOutgoing != null) {
                                val newPlan = TransitionPlanner.planSmartTransition(
                                    outgoingAnalysis = currentOutgoing,
                                    incomingAnalysis = latestIncoming,
                                    currentDurationMs = duration,
                                    preferredDurationMs = TransitionPlanner.resolvePreferredDurationMs(crossfadeState.automixTransitionPreset, effectiveDuration),
                                    aggressiveness = automixAggr,
                                    currentPositionMs = recomputeStartPosition,
                                )
                                if (!isPlanFrozen && isPlanGenerationCurrent(recomputeStartGeneration, currentMediaId, target.mediaId, recomputeStartPosition)) {
                                    incomingAnalysis = latestIncoming
                                    automixPlan = newPlan
                                    crossfadeState.activeAutomixPlan = newPlan
                                    plannedDuration = newPlan.durationMs
                                    triggerOffset = newPlan.triggerOffsetMs
                                    triggerAt = computeCrossfadeTriggerAt(
                                        outgoingAnalysis = currentOutgoing,
                                        duration = duration,
                                        triggerOffset = triggerOffset,
                                        automixPlanTriggerAtMs = newPlan.triggerAtMs,
                                    )
                                    updateTransitionMarker(TransitionMarker(currentMediaId, triggerAt))
                                    prepareAhead = newPlan.prepareAheadMs ?: PlaybackConstants.CROSSFADE_PREPARE_AHEAD_MS
                                }
                            }
                        }
                    }

                    val remainingToTrigger = triggerAt - player.currentPosition
                    val incomingStartMs = resolveIncomingCueInMs(automixPlan, incomingAnalysis)
                    val secondaryFailedForThisCycle = crossfadeState.secondaryPreparationFailedMediaId == target.mediaId
                    if (!crossfadeState.hasPreparedSecondaryPlayer && !secondaryFailedForThisCycle && remainingToTrigger <= prepareAhead) {
                        prepareSecondaryCrossfadePlayer(target, incomingStartMs)
                        crossfadeState.hasPreparedSecondaryPlayer = true
                        isPlanFrozen = true
                    }
                    if (crossfadeState.hasPreparedSecondaryPlayer && !hasPrimedIncomingPlayer && player.playWhenReady &&
                        remainingToTrigger <= CrossfadeConstants.PRIME_LEAD_MS
                    ) {
                        playerEngineHolder.controller.primeIncoming(incomingStartMs)
                        hasPrimedIncomingPlayer = true
                    }
                    if (remainingToTrigger <= prepareAhead) {
                        isPlanFrozen = true
                    }

                    if (remainingToTrigger <= 0L) {
                        if (crossfadeState.secondaryPreparationFailedMediaId == target.mediaId) {
                            return@launch
                        }
                        if (useAutomix && outgoingAnalysis == null && isTrackFullyCached(currentMediaId)) {
                            val currentDurationSec = if (duration > 0L && duration != C.TIME_UNSET) duration.toDouble() / 1000.0 else null
                            val recomputeStartGeneration = crossfadePlanGeneration.get()
                            val recomputeStartPosition = player.currentPosition
                            val fastAnalysis = runCatching {
                                withTimeoutOrNull(FAST_ANALYSIS_TIMEOUT_MS) {
                                    analyzeCachedTrack(currentMediaId, durationSeconds = currentDurationSec)
                                }
                            }.getOrNull()

                            if (player.currentMediaItem?.mediaId != currentMediaId || player.currentMediaItemIndex != currentIndex) {
                                return@launch
                            }
                            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                                return@launch
                            }
                            if (!player.playWhenReady || crossfadePlanGeneration.get() != currentGeneration) {
                                return@launch
                            }

                            if (fastAnalysis != null) {
                                if (isPlanGenerationCurrent(recomputeStartGeneration, currentMediaId, target.mediaId, recomputeStartPosition)) {
                                    outgoingAnalysis = fastAnalysis
                                    incomingAnalysis = TrackAnalyzer.getCached(target.mediaId)
                                    val newPlan = TransitionPlanner.planSmartTransition(
                                        outgoingAnalysis = fastAnalysis,
                                        incomingAnalysis = incomingAnalysis,
                                        currentDurationMs = duration,
                                        preferredDurationMs = TransitionPlanner.resolvePreferredDurationMs(crossfadeState.automixTransitionPreset, effectiveDuration),
                                        aggressiveness = automixAggr,
                                        currentPositionMs = recomputeStartPosition,
                                    )
                                    automixPlan = newPlan
                                    crossfadeState.activeAutomixPlan = newPlan
                                    plannedDuration = newPlan.durationMs
                                    triggerOffset = newPlan.triggerOffsetMs
                                    triggerAt = computeCrossfadeTriggerAt(
                                        outgoingAnalysis = fastAnalysis,
                                        duration = duration,
                                        triggerOffset = triggerOffset,
                                        automixPlanTriggerAtMs = newPlan.triggerAtMs,
                                    )
                                    updateTransitionMarker(TransitionMarker(currentMediaId, triggerAt))
                                    prepareAhead = newPlan.prepareAheadMs ?: PlaybackConstants.CROSSFADE_PREPARE_AHEAD_MS
                                }
                            }
                        }

                        val currentOutgoing = outgoingAnalysis
                        val endLimit = if (currentOutgoing != null && currentOutgoing.contentEndTime > 0.0) {
                            (currentOutgoing.contentEndTime * 1000.0).roundToLong()
                        } else {
                            duration
                        }
                        val adjustedDuration =
                            (endLimit - player.currentPosition - PlaybackConstants.CROSSFADE_END_GUARD_MS)
                                .coerceAtMost(plannedDuration)
                        val finalIncomingStartMs = resolveIncomingCueInMs(automixPlan, incomingAnalysis, incomingStartMs)
                        localPlayer.pauseAtEndOfMediaItems = false
                        handedOffToCrossfade = true
                        val fadeDuration = adjustedDuration.coerceAtLeast(PlaybackConstants.MIN_CROSSFADE_DURATION_MS)
                        startCrossfade(target, fadeDuration, finalIncomingStartMs, automixPlan, triggerAt)
                        return@launch
                    }

                    val sleepMs =
                        when {
                            remainingToTrigger > 5_000L -> 1_000L
                            remainingToTrigger > 1_000L -> 250L
                            else -> 50L
                        }.coerceAtMost(remainingToTrigger).coerceAtLeast(1L)
                    delay(sleepMs.milliseconds)
                }
            } finally {
                if (hasPrimedIncomingPlayer && !handedOffToCrossfade) {
                    playerEngineHolder.controller.stopIncoming()
                }
                if (!handedOffToCrossfade && crossfadePlanGeneration.get() == currentGeneration) {
                    updateTransitionMarker(null)
                }
            }
        }
}
