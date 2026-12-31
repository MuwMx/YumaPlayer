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
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import re.muwmix.yuma.audiodsp.AutomixPlan
import re.muwmix.yuma.audiodsp.CrossfadeTarget
import re.muwmix.yuma.audiodsp.TransitionTier
import re.muwmix.yuma.audiodsp.VarispeedEffectsState
import re.muwmix.yuma.extensions.currentMetadata
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.engine.ExoDeckController
import re.muwmix.yuma.playback.audio.applyEffectiveVolumeImmediately
import re.muwmix.yuma.playback.audio.currentEffectivePlayerVolumeForMediaId
import re.muwmix.yuma.playback.audio.updateAudiblePlaybackRecovery

internal suspend fun MusicService.finishCrossfade(
    target: CrossfadeTarget,
    incomingPlayer: ExoPlayer,
    plan: AutomixPlan? = crossfadeState.activeAutomixPlan,
) {
    val targetIndex = resolveCrossfadeTargetIndex(target)
    if (targetIndex == C.INDEX_UNSET) {
        cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
        return
    }

    var handoffCompleted = false
    try {
        crossfadeState.crossfadeHandoffInProgress = true
        incomingPlayer.volume = currentEffectivePlayerVolumeForMediaId(target.mediaId).coerceIn(0f, maxSafeGainFactor)
        val userPlaybackSpeed = localPlayer.playbackParameters.takeIf { it != PlaybackParameters.DEFAULT }

        val outgoingPlayer = (playerEngineHolder.controller as? ExoDeckController)?.activeDeck?.player
        playerEngineHolder.controller.completeHandoff()
        pinOutgoingVarispeedForTrackChange(
            outgoing = playerEngineHolder.varispeedFor(outgoingPlayer),
            incoming = playerEngineHolder.varispeedFor(incomingPlayer),
            currentEffect = VarispeedEffectsState.current,
            nextMediaId = incomingPlayer.currentMediaItem?.mediaId ?: incomingPlayer.currentMetadata?.id,
        )

        if (plan?.tier == TransitionTier.SMART_BEATMATCH) {
            localPlayer.playbackParameters = userPlaybackSpeed ?: PlaybackParameters.DEFAULT
        }

        val targetMetadata = incomingPlayer.currentMediaItem?.metadata
            ?: runCatching { player.getMediaItemAt(targetIndex).metadata }.getOrNull()
        if (targetMetadata != null) {
            currentMediaMetadata.value = targetMetadata
        }

        refreshPlaybackNotification()
        handoffCompleted = true
    } finally {
        if (!handoffCompleted) {
            crossfadeState.crossfadeHandoffInProgress = false
            crossfadeState.isCrossfading = false
            crossfadeState.crossfadeProgress = 0f
            crossfadeState.crossfadePlaybackRequested = false
            if (isControllerInitialized) {
                (playerEngineHolder.controller as? ExoDeckController)?.cancel(resetVolume = true, resetPauseAtEnd = true)
            }
        }
    }

    crossfadeState.isCrossfading = false
    crossfadeState.crossfadeHandoffInProgress = false
    crossfadeState.crossfadeProgress = 0f
    crossfadeState.crossfadeIncomingBaseVolume = 1f
    crossfadeState.crossfadePlaybackRequested = false
    crossfadeState.activeAutomixPlan = null
    applyEffectiveVolumeImmediately()
    updateAudiblePlaybackRecovery()
    scheduleCrossfade()
}

internal suspend fun MusicService.awaitPrimaryCrossfadeHandoffReady(incomingPlayer: ExoPlayer): Boolean {
    val deadlineMs = android.os.SystemClock.elapsedRealtime() + PlaybackConstants.CROSSFADE_HANDOFF_READY_TIMEOUT_MS
    while (currentCoroutineContext().isActive && android.os.SystemClock.elapsedRealtime() < deadlineMs) {
        if (player.playbackState == Player.STATE_READY && canHandoffWithoutRebuffer(incomingPlayer)) {
            return true
        }
        if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
            return false
        }
        delay(25L)
    }
    return player.playbackState == Player.STATE_READY && canHandoffWithoutRebuffer(incomingPlayer)
}
