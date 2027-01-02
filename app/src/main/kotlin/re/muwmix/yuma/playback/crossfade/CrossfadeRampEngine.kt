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

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.EOFException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import re.muwmix.yuma.audiodsp.AutomixPlan
import re.muwmix.yuma.audiodsp.CrossfadeConstants
import re.muwmix.yuma.audiodsp.CrossfadeTarget
import re.muwmix.yuma.audiodsp.boundedFoldMs
import re.muwmix.yuma.audiodsp.fadeProgress
import re.muwmix.yuma.constants.TransitionMode
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.engine.ExoDeckController
import re.muwmix.yuma.playback.bumpCrossfadePlanGeneration
import re.muwmix.yuma.playback.audio.currentEffectivePlayerVolume
import re.muwmix.yuma.playback.audio.currentEffectivePlayerVolumeForMediaId
import re.muwmix.yuma.playback.crossfade.requiredCrossfadeStartBufferMs
import re.muwmix.yuma.playback.isCastConnected
import re.muwmix.yuma.playback.smart.TrackAnalyzer
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

private const val SYNC_LOG_PERIOD_MS = 400L

internal fun MusicService.startCrossfade(
    target: CrossfadeTarget,
    durationMs: Long,
    incomingStartMs: Long = 0L,
    plan: AutomixPlan? = crossfadeState.activeAutomixPlan,
    triggerAtMs: Long? = null,
) {
    if (crossfadeState.isCrossfading || !crossfadeState.crossfadeEnabled) return
    if (isCastConnected()) {
        cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
        return
    }
    if (crossfadeState.secondaryPreparationFailedMediaId == target.mediaId) return

    val incomingAnalysis = if (crossfadeState.automixEnabled) TrackAnalyzer.getCached(target.mediaId) else null
    val cueInMs = resolveIncomingCueInMs(plan ?: crossfadeState.activeAutomixPlan, incomingAnalysis, incomingStartMs)

    val incomingPlayer = prepareSecondaryCrossfadePlayer(target, cueInMs) ?: return
    val outgoingMediaId = player.currentMediaItem?.mediaId ?: return

    crossfadeState.crossfadeTriggerJob?.cancel()
    crossfadeState.crossfadeTriggerJob = null
    crossfadeState.activeCrossfadeScheduledKey = null
    crossfadeState.crossfadeJob?.cancel()
    crossfadeState.crossfadeJob =
        scope.launch {
            crossfadeState.isCrossfading = true
            crossfadeState.crossfadeProgress = 0f
            crossfadeState.crossfadeBaseVolume = currentEffectivePlayerVolume()
            crossfadeState.crossfadeIncomingBaseVolume = currentEffectivePlayerVolumeForMediaId(target.mediaId)
            crossfadeState.crossfadePlaybackRequested = player.playWhenReady

            try {
                if (cueInMs > 0L && kotlin.math.abs(incomingPlayer.currentPosition - cueInMs) > CrossfadeConstants.PRIME_MAX_DRIFT_MS) {
                    incomingPlayer.seekTo(target.index, cueInMs)
                }
                val requiredBufferedMs = requiredCrossfadeStartBufferMs(durationMs)
                if (!awaitCrossfadePlayerReady(incomingPlayer, PlaybackConstants.CROSSFADE_READY_TIMEOUT_MS, requiredBufferedMs)) {
                    cancelCrossfade(resetVolume = true, resetPauseAtEnd = false)
                    return@launch
                }

                val effectivePlan = plan ?: AutomixPlan(
                    triggerOffsetMs = 0L,
                    durationMs = durationMs,
                    incomingStartMs = cueInMs,
                    enableBassSwap = false,
                )
                playerEngineHolder.controller.startCrossfade(effectivePlan)
                val standbyPlayer = incomingPlayer

                val nowMs = android.os.SystemClock.elapsedRealtime()
                val latenessMs = triggerAtMs?.takeIf { it > 0L }
                    ?.let { player.currentPosition - it } ?: 0L
                val elapsedBeforeStartMs = boundedFoldMs(latenessMs, durationMs)

                val effectiveCueMs = cueInMs
                val targetPosition = if (cueInMs > 0L) cueInMs else 0L
                val driftMs = kotlin.math.abs(standbyPlayer.currentPosition - targetPosition)
                if (driftMs > CrossfadeConstants.PRIME_MAX_DRIFT_MS) {
                    Timber.tag("MusicServiceCrossfade").d("Incoming cue drift ${driftMs}ms over tolerance, seeking to $targetPosition")
                    standbyPlayer.seekTo(target.index, targetPosition)
                }
                val outDurationMs = runCatching { player.duration }.getOrDefault(-1L)
                val outPositionMs = runCatching { player.currentPosition }.getOrDefault(-1L)
                val outRemainingMs = if (outDurationMs > 0L && outPositionMs >= 0L) {
                    outDurationMs - outPositionMs
                } else {
                    -1L
                }
                Timber.tag("MusicServiceCrossfade").d(
                    "Fade start: foldMs=$elapsedBeforeStartMs cueMs=$effectiveCueMs" +
                        " outPos=$outPositionMs outDuration=$outDurationMs outRemaining=$outRemainingMs" +
                        " pauseAtEnd=${localPlayer.pauseAtEndOfMediaItems} plannedMs=$durationMs" +
                        " outgoing=${player.audioTrackDescription()} incoming=${standbyPlayer.audioTrackDescription()}",
                )
                if (crossfadeState.crossfadePlaybackRequested) {
                    standbyPlayer.play()
                }

                var elapsedMs = elapsedBeforeStartMs
                var lastTickMs = nowMs
                var bufferingStartMs: Long? = null
                var stallWarnedForEpisode = false
                var stallEpisodes = 0
                var stalledTotalMs = 0L
                var maxTickGapMs = 0L
                var lastSyncLogMs = 0L
                var outgoingEndedLogged = false
                val fadeStartedMs = nowMs
                while (isActive && elapsedMs < durationMs) {
                    if (!outgoingEndedLogged && player.playbackState == Player.STATE_ENDED) {
                        outgoingEndedLogged = true
                        Timber.tag("MusicServiceCrossfade").w(
                            "Outgoing reached STATE_ENDED mid-fade at p=${"%.2f".format(crossfadeState.crossfadeProgress)} " +
                                "elapsedMs=$elapsedMs of $durationMs volume=${player.volume}",
                        )
                    }
                    if (player.currentMediaItem?.mediaId != outgoingMediaId) {
                        cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
                        return@launch
                    }

                    val nowMs = android.os.SystemClock.elapsedRealtime()
                    maxTickGapMs = maxOf(maxTickGapMs, nowMs - lastTickMs)
                    if (crossfadeState.crossfadePlaybackRequested) {
                        standbyPlayer.playWhenReady = true
                        if (standbyPlayer.playerError != null || standbyPlayer.playbackState == Player.STATE_ENDED) {
                            cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
                            return@launch
                        }
                        if (standbyPlayer.playbackState == Player.STATE_IDLE) {
                            standbyPlayer.prepare()
                        }
                        val incomingProducing = standbyPlayer.playbackState == Player.STATE_READY && standbyPlayer.isPlaying
                        if (incomingProducing) {
                            bufferingStartMs = null
                            stallWarnedForEpisode = false
                            val outgoingPlayer = activeDeck.player
                            val effectiveSpeed = effectiveDeckSpeed(
                                outgoingPlayer.playbackParameters.speed,
                                playerEngineHolder.varispeedFor(outgoingPlayer as? ExoPlayer)?.effectiveSpeed() ?: 1f,
                            )
                            val tickMediaMs = ((nowMs - lastTickMs) * effectiveSpeed).toLong()
                            elapsedMs = (elapsedMs + tickMediaMs).coerceAtMost(durationMs)
                            crossfadeState.crossfadeProgress = fadeProgress(elapsedMs, elapsedBeforeStartMs, durationMs)
                            activeDeck.applyAutomation(crossfadeState.crossfadeProgress, effectivePlan)
                            transitionDeck?.applyAutomation(crossfadeState.crossfadeProgress, effectivePlan)
                            if (nowMs - lastSyncLogMs >= SYNC_LOG_PERIOD_MS) {
                                lastSyncLogMs = nowMs
                                val outPos = runCatching { player.currentPosition }.getOrDefault(-1L)
                                val inPos = runCatching { standbyPlayer.currentPosition }.getOrDefault(-1L)
                                val outVol = activeDeck.player.volume
                                val inVol = transitionDeck?.player?.volume ?: 0f
                                val outDuck = activeDeck.djFilter.gain
                                val inDuck = transitionDeck?.djFilter?.gain ?: 1.0
                                val sum = outVol * outDuck + inVol * inDuck
                                Timber.tag("MusicServiceCrossfade").d(
                                    "Sync p=${"%.2f".format(crossfadeState.crossfadeProgress)} out=$outPos in=$inPos delta=${inPos - outPos}" +
                                        " outVol=${"%.3f".format(outVol)} inVol=${"%.3f".format(inVol)}" +
                                        " outDuck=${"%.3f".format(outDuck)} inDuck=${"%.3f".format(inDuck)}" +
                                        " sum=${"%.3f".format(sum)}",
                                )
                            }
                        } else {
                            val stallStart = bufferingStartMs ?: nowMs.also {
                                bufferingStartMs = it
                                stallEpisodes++
                            }
                            stalledTotalMs += nowMs - lastTickMs
                            if (!stallWarnedForEpisode) {
                                stallWarnedForEpisode = true
                                Timber.tag("MusicServiceCrossfade").w(
                                    "Incoming stalled mid-fade at p=%.2f state=%d error=%s; holding progress",
                                    crossfadeState.crossfadeProgress,
                                    standbyPlayer.playbackState,
                                    standbyPlayer.playerError?.errorCodeName,
                                )
                            }
                            if (nowMs - stallStart >= PlaybackConstants.CROSSFADE_BUFFERING_TIMEOUT_MS) {
                                Timber.tag("MusicServiceCrossfade").w("Incoming stalled for the whole timeout; cancelling crossfade")
                                cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
                                return@launch
                            }
                        }
                    } else {
                        standbyPlayer.pause()
                        bufferingStartMs = null
                    }
                    lastTickMs = nowMs
                    delay(PlaybackConstants.CROSSFADE_FRAME_MS.milliseconds)
                }
                Timber.tag("MusicServiceCrossfade").d(
                    "Crossfade closed: plannedMs=$durationMs wallMs=${android.os.SystemClock.elapsedRealtime() - fadeStartedMs}" +
                        " maxTickGapMs=$maxTickGapMs stallEpisodes=$stallEpisodes stalledMs=$stalledTotalMs",
                )

                finishCrossfade(target, incomingPlayer, plan)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.tag(PlaybackConstants.TAG).w(error, "Crossfade failed")
                cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
            } finally {
                if (crossfadeState.isCrossfading) {
                    cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
                }
            }
        }
}

internal fun MusicService.cancelCrossfade(
    resetVolume: Boolean,
    resetPauseAtEnd: Boolean,
) {
    bumpCrossfadePlanGeneration()
    crossfadeState.crossfadeTriggerJob?.cancel()
    crossfadeState.crossfadeTriggerJob = null
    crossfadeState.activeCrossfadeScheduledKey = null
    crossfadeState.crossfadeJob?.cancel()
    crossfadeState.crossfadeJob = null
    crossfadeState.isCrossfading = false
    if (transitionMode != TransitionMode.CROSSMIX) {
        updateTransitionMarker(null)
    }
    crossfadeState.crossfadeHandoffInProgress = false
    crossfadeState.activeAutomixPlan = null
    crossfadeState.crossfadeProgress = 0f
    crossfadeState.crossfadeIncomingBaseVolume = 1f
    crossfadeState.crossfadePlaybackRequested = false
    crossfadeState.hasPreparedSecondaryPlayer = false
    if (isControllerInitialized) {
        (playerEngineHolder.controller as? ExoDeckController)?.cancel(resetVolume = resetVolume, resetPauseAtEnd = resetPauseAtEnd)
    }
}

internal fun isSourceOrEofError(error: PlaybackException): Boolean {
    if (error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE) return true
    var throwable: Throwable? = error.cause ?: error
    while (throwable != null) {
        if (throwable is EOFException) return true
        if (throwable is IOException &&
            throwable.message?.contains("unexpected end of stream", ignoreCase = true) == true
        ) return true
        throwable = throwable.cause
    }
    return false
}
