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

import re.muwmix.yuma.playback.engine.createMediaSourceFactory
import re.muwmix.yuma.playback.engine.shouldBypassPlayerCache

import re.muwmix.yuma.playback.PlaybackConstants

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import re.muwmix.yuma.audiodsp.CrossfadeTarget
import re.muwmix.yuma.audiodsp.CustomEqualizerAudioProcessor
import re.muwmix.yuma.audiodsp.DjFilterAudioProcessor
import re.muwmix.yuma.audiodsp.VarispeedEffectsAudioProcessor
import re.muwmix.yuma.extensions.setOffloadEnabled
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.audio.applyEffectiveVolumeImmediately
import re.muwmix.yuma.playback.bumpCrossfadePlanGeneration
import re.muwmix.yuma.playback.engine.ExoDeckController
import re.muwmix.yuma.playback.engine.SafeTrackSelectionFactory
import re.muwmix.yuma.playback.engine.prepareNext
import re.muwmix.yuma.playback.audio.isPlayerInitialized
import re.muwmix.yuma.playback.audio.playbackAudioAttributes
import re.muwmix.yuma.playback.crossmix.CrossmixTransitionAudioProcessor
import re.muwmix.yuma.playback.smart.TrackAnalyzer

internal fun MusicService.prepareSecondaryCrossfadePlayer(
    target: CrossfadeTarget,
    startPositionMs: Long = 0L,
): ExoPlayer? {
    if (crossfadeState.secondaryPreparationFailedMediaId == target.mediaId) return null
    val incomingAnalysis = if (crossfadeState.automixEnabled) TrackAnalyzer.getCached(target.mediaId) else null
    val cueInMs = resolveIncomingCueInMs(crossfadeState.activeAutomixPlan, incomingAnalysis, startPositionMs)
    val player = prepareNext(target)
    if (player != null && cueInMs > 0L && player.currentPosition != cueInMs) {
        player.seekTo(target.index, cueInMs)
    }
    return player
}

internal fun MusicService.createSecondaryCrossfadePlayer(): ExoPlayer {
    val djFilter = DjFilterAudioProcessor()
    val crossmixProcessor = CrossmixTransitionAudioProcessor()
    val varispeed = VarispeedEffectsAudioProcessor(bypassLimiter = true)
    val inspector = createDeckStreamInspector()
    var equalizer: CustomEqualizerAudioProcessor? = null
    val activeSessionId = if (isPlayerInitialized()) localPlayer.audioSessionId else C.AUDIO_SESSION_ID_UNSET
    return ExoPlayer
        .Builder(applicationContext)
        .setMediaSourceFactory(createMediaSourceFactory())
        .setRenderersFactory(
            createRenderersFactory(
                djFilter,
                streamInspector = inspector,
                crossmixProcessor = crossmixProcessor,
                varispeed = varispeed,
                onEqualizerCreated = { equalizer = it },
            ),
        )
        .setLoadControl(createCrossfadeLoadControl())
        .setTrackSelector(DefaultTrackSelector(this, SafeTrackSelectionFactory()))
        .setHandleAudioBecomingNoisy(false)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setAudioAttributes(playbackAudioAttributes(), false)
        .setSeekBackIncrementMs(5000)
        .setSeekForwardIncrementMs(5000)
        .build()
        .apply {
            if (activeSessionId != C.AUDIO_SESSION_ID_UNSET && activeSessionId != 0) {
                setAudioSessionId(activeSessionId)
            }
            registerStreamInspector(this, inspector)
            playerEngineHolder.djFilterByPlayer[this] = djFilter
            crossmixProcessorByPlayer[this] = crossmixProcessor
            playerEngineHolder.varispeedByPlayer[this] = varispeed
            equalizer?.let { playerEngineHolder.eqByPlayer[this] = it }
            addListener(secondaryCrossfadeListener)
            setOffloadEnabled(false)
            skipSilenceEnabled = localPlayer.skipSilenceEnabled
        }
}

internal suspend fun MusicService.awaitCrossfadePlayerReady(
    crossfadePlayer: ExoPlayer,
    timeoutMs: Long,
    minimumBufferedMs: Long,
): Boolean {
    val deadlineMs = android.os.SystemClock.elapsedRealtime() + timeoutMs
    while (currentCoroutineContext().isActive && android.os.SystemClock.elapsedRealtime() < deadlineMs) {
        when (crossfadePlayer.playbackState) {
            Player.STATE_READY -> {
                if (hasBufferedForSmoothStart(crossfadePlayer, minimumBufferedMs)) {
                    return true
                }
            }

            Player.STATE_IDLE -> {
                crossfadePlayer.prepare()
            }

            Player.STATE_ENDED -> {
                return false
            }
        }
        delay(50L)
    }
    return crossfadePlayer.playbackState == Player.STATE_READY &&
        hasBufferedForSmoothStart(crossfadePlayer, minimumBufferedMs)
}

internal fun MusicService.canHandoffWithoutRebuffer(incomingPlayer: ExoPlayer): Boolean {
    if (player.currentMediaItem
            ?.localConfiguration
            ?.uri
            ?.shouldBypassPlayerCache() == true
    ) {
        return true
    }
    if (hasBufferedForSmoothStart(localPlayer, PlaybackConstants.CROSSFADE_HANDOFF_BUFFER_MS)) {
        val bufferedPosition = localPlayer.bufferedPosition
        val incomingPosition = incomingPlayer.currentPosition.coerceAtLeast(0L)
        return bufferedPosition == C.TIME_UNSET ||
            incomingPosition + PlaybackConstants.CROSSFADE_HANDOFF_SEEK_GUARD_MS <= bufferedPosition
    }
    return false
}

internal fun MusicService.hasBufferedForSmoothStart(
    targetPlayer: ExoPlayer,
    minimumBufferedMs: Long,
): Boolean {
    if (minimumBufferedMs <= 0L) return true
    if (targetPlayer.currentMediaItem
            ?.localConfiguration
            ?.uri
            ?.shouldBypassPlayerCache() == true
    ) {
        return true
    }

    val duration = targetPlayer.duration
    val currentPosition = targetPlayer.currentPosition.coerceAtLeast(0L)
    val remainingDuration =
        if (duration != C.TIME_UNSET && duration > currentPosition) {
            duration - currentPosition
        } else {
            Long.MAX_VALUE
        }
    val effectiveSpeed = effectiveDeckSpeed(
        targetPlayer.playbackParameters.speed,
        playerEngineHolder.varispeedFor(targetPlayer)?.effectiveSpeed() ?: 1f,
    )
    val requiredBufferedMs = requiredBufferedMediaMs(minimumBufferedMs, effectiveSpeed)
        .coerceAtMost(remainingDuration)
    if (requiredBufferedMs <= 0L) return true

    val bufferedDuration = targetPlayer.totalBufferedDuration.coerceAtLeast(0L)
    if (bufferedDuration >= requiredBufferedMs) return true

    return duration != C.TIME_UNSET &&
        targetPlayer.bufferedPosition >= duration - PlaybackConstants.CROSSFADE_END_GUARD_MS
}

internal fun MusicService.cancelSecondaryCrossfadePreparation() {
    bumpCrossfadePlanGeneration()
    crossfadeState.secondaryPreparationFailedMediaId = playerEngineHolder.secondaryCrossfadeTarget?.mediaId
    crossfadeState.hasPreparedSecondaryPlayer = false
    if (crossfadeState.isCrossfading) {
        crossfadeState.crossfadeJob?.cancel()
        crossfadeState.crossfadeJob = null
        crossfadeState.isCrossfading = false
        crossfadeState.crossfadeHandoffInProgress = false
        crossfadeState.activeAutomixPlan = null
        crossfadeState.crossfadeProgress = 0f
        crossfadeState.crossfadeIncomingBaseVolume = 1f
        crossfadeState.crossfadePlaybackRequested = false
        if (isPlayerInitialized()) {
            applyEffectiveVolumeImmediately()
        }
    }
    if (isControllerInitialized) {
        (playerEngineHolder.controller as? ExoDeckController)?.cancel(resetVolume = false, resetPauseAtEnd = true)
    }
}

internal fun MusicService.releaseSecondaryCrossfadePlayer() {
    if (isControllerInitialized) {
        (playerEngineHolder.controller as? ExoDeckController)?.releaseTransitionDeck()
    }
}
