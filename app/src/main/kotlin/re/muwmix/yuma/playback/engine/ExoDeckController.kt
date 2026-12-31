/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

/*
 * Copyright (C) 2026 MuwMix <https://github.com/MuwMx> (YumaPlayer)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package re.muwmix.yuma.playback.engine

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import re.muwmix.yuma.audiodsp.AutomixPlan
import re.muwmix.yuma.audiodsp.CrossfadeConstants
import re.muwmix.yuma.audiodsp.CrossfadeTarget
import re.muwmix.yuma.audiodsp.DeckController
import re.muwmix.yuma.audiodsp.DjFilterAudioProcessor
import re.muwmix.yuma.audiodsp.DualForwardingPlayer
import re.muwmix.yuma.audiodsp.DualPlayerRoleHolder
import re.muwmix.yuma.audiodsp.TransitionTier
import re.muwmix.yuma.extensions.setOffloadEnabled
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.PlaybackConstants
import re.muwmix.yuma.playback.audio.applyEffectiveVolumeImmediately
import re.muwmix.yuma.playback.audio.isPlayerInitialized
import re.muwmix.yuma.playback.audio.reconcileAudioEffectSession
import re.muwmix.yuma.playback.createSecondaryCrossfadePlayer
import re.muwmix.yuma.playback.crossfade.beatmatchPlaybackParameters
import timber.log.Timber
import java.util.Locale

class ExoDeckController(
    private val service: MusicService,
    initialDeck: ExoDeck,
    val dualForwardingPlayer: DualForwardingPlayer,
) : DeckController {

    override var activeDeck: ExoDeck = initialDeck
        internal set

    override var transitionDeck: ExoDeck? = null
        private set

    var reserveDeck: ExoDeck? = null
        private set

    val dualPlayerRoleHolder: DualPlayerRoleHolder = DualPlayerRoleHolder()

    var secondaryCrossfadeTarget: CrossfadeTarget? = null

    val secondaryCrossfadePlayer: ExoPlayer?
        get() = transitionDeck?.player

    val reserveCrossfadePlayer: ExoPlayer?
        get() = reserveDeck?.player

    override fun prepareNext(target: CrossfadeTarget): Boolean {
        Timber.tag("ShuffleDiag").d(
            "prepareNext: targetIndex=%d, shuffleMode=%b, mediaItemCount=%d, currentIndex=%d, nextIndex=%d",
            target.index,
            activeDeck.player.shuffleModeEnabled,
            activeDeck.player.mediaItemCount,
            activeDeck.player.currentMediaItemIndex,
            activeDeck.player.nextMediaItemIndex,
        )
        val existingDeck = transitionDeck
        if (existingDeck != null && secondaryCrossfadeTarget == target) {
            existingDeck.player.playWhenReady = false
            val currentPos = existingDeck.player.currentPosition
            val currentIndex = existingDeck.player.currentMediaItemIndex
            if (currentIndex != target.index || currentPos > CrossfadeConstants.PRIME_MAX_DRIFT_MS) {
                existingDeck.player.seekTo(target.index, 0L)
            }
            return true
        }

        releaseTransitionDeck()

        val targetItem =
            runCatching { service.player.getMediaItemAt(target.index) }
                .getOrNull()
                ?.takeIf { it.mediaId == target.mediaId }
                ?: return false

        return runCatching {
            val (secondaryPlayer, secondaryFilter) =
                reserveDeck?.let {
                    val p = it.player
                    p.addListener(service.secondaryCrossfadeListener)
                    p.setOffloadEnabled(false)
                    p.skipSilenceEnabled = activeDeck.player.skipSilenceEnabled
                    p.pauseAtEndOfMediaItems = true
                    runCatching { service.playerEngineHolder.varispeedFor(p)?.pinnedEffect = null }
                    reserveDeck = null
                    p to it.djFilter
                } ?: run {
                    val p = service.createSecondaryCrossfadePlayer()
                    val f = service.djFilterFor(p) ?: DjFilterAudioProcessor().also { filter -> service.playerEngineHolder.djFilterByPlayer[p] = filter }
                    p to f
                }

            secondaryCrossfadeTarget = target
            val newTransitionDeck = ExoDeck(secondaryPlayer, secondaryFilter, isIncoming = true)
            transitionDeck = newTransitionDeck

            val queueItems =
                (0 until service.player.mediaItemCount).mapNotNull { index ->
                    runCatching { service.player.getMediaItemAt(index) }.getOrNull()
                }
            secondaryPlayer.setMediaItems(queueItems, target.index.coerceIn(0, (queueItems.size - 1).coerceAtLeast(0)), 0L)
            secondaryPlayer.playbackParameters = service.player.playbackParameters
            secondaryPlayer.volume = 0f
            secondaryPlayer.playWhenReady = false
            secondaryPlayer.pauseAtEndOfMediaItems = true
            val activeSessionId = activeDeck.player.audioSessionId
            val previousSessionId = secondaryPlayer.audioSessionId
            if (activeSessionId != C.AUDIO_SESSION_ID_UNSET && activeSessionId != 0 && previousSessionId != activeSessionId) {
                secondaryPlayer.setAudioSessionId(activeSessionId)
            }
            Timber.tag(PlaybackConstants.TAG).i(
                "Crossfade prepareNext audioSessionId: %d -> %d (result=%d)",
                previousSessionId,
                activeSessionId,
                secondaryPlayer.audioSessionId,
            )
            secondaryPlayer.prepare()
            true
        }.onFailure { error ->
            Timber.tag(PlaybackConstants.TAG).w(error, "Failed to prepare crossfade player")
            releaseTransitionDeck()
        }.getOrDefault(false)
    }

    override fun primeIncoming(cueMs: Long) {
        val incomingPlayer = transitionDeck?.player ?: return
        if (cueMs > 0L && kotlin.math.abs(incomingPlayer.currentPosition - cueMs) > CrossfadeConstants.PRIME_MAX_DRIFT_MS) {
            incomingPlayer.seekTo(secondaryCrossfadeTarget?.index ?: 0, cueMs)
        }
        incomingPlayer.playWhenReady = false
    }

    override fun stopIncoming() {
        transitionDeck?.player?.playWhenReady = false
    }

    override fun startCrossfade(plan: AutomixPlan) {
        val incoming = transitionDeck ?: return
        val outgoing = activeDeck

        // Unity is the ceiling during a crossfade, not the normalisation bound: two decks sound at
        // once, so anything above unity on a single deck already overflows the pair. The reference
        // clamps to 1f here and keeps its normalisation off by default.
        outgoing.isIncoming = false
        outgoing.baseVolume = service.crossfadeState.crossfadeBaseVolume
        outgoing.maxGainFactor = 1f

        incoming.isIncoming = true
        incoming.baseVolume = service.crossfadeState.crossfadeIncomingBaseVolume
        incoming.maxGainFactor = 1f

        outgoing.partner = incoming
        incoming.partner = outgoing

        outgoing.player.pauseAtEndOfMediaItems = true

        outgoing.applyAutomation(0f, plan)
        incoming.applyAutomation(0f, plan)

        if (plan.tier == TransitionTier.SMART_BEATMATCH) {
            incoming.player.playbackParameters =
                beatmatchPlaybackParameters(service.player.playbackParameters, plan.incomingTempoRatio)
        } else {
            incoming.player.playbackParameters = service.player.playbackParameters
        }
        incoming.player.playWhenReady = service.crossfadeState.crossfadePlaybackRequested
    }

    override fun completeHandoff() {
        val incomingDeck = transitionDeck ?: return
        val outgoingDeck = activeDeck
        val incomingPlayer = incomingDeck.player
        val outgoingPlayer = outgoingDeck.player
        val outgoingSessionId = outgoingPlayer.audioSessionId
        val incomingSessionBefore = incomingPlayer.audioSessionId
        val activeVolBefore = incomingPlayer.volume
        val activeSpeedBefore = incomingPlayer.playbackParameters.speed

        outgoingPlayer.pauseAtEndOfMediaItems = false

        incomingPlayer.playWhenReady = true
        incomingPlayer.pauseAtEndOfMediaItems = false

        runCatching { incomingPlayer.removeListener(service.secondaryCrossfadeListener) }
        service.transferAudioEffects(incomingPlayer)

        // Read the current modes at handoff which prevents overwriting user choice
        // Preserves user's latest repeat and shuffle settings 
        incomingPlayer.repeatMode = outgoingPlayer.repeatMode
        incomingPlayer.shuffleModeEnabled = outgoingPlayer.shuffleModeEnabled
        Timber.tag("ShuffleDiag").d(
            "completeHandoff: outgoingCount=%d, incomingCount=%d, shuffleMode=%b, shuffleOrderLength=%d",
            outgoingPlayer.mediaItemCount,
            incomingPlayer.mediaItemCount,
            outgoingPlayer.shuffleModeEnabled,
            outgoingPlayer.shuffleOrder.length,
        )
        runCatching {
            incomingPlayer.setShuffleOrder(outgoingPlayer.shuffleOrder)
        }.onFailure { error ->
            Timber.tag("ShuffleDiag").e(error, "completeHandoff: failed to set shuffle order on incoming player")
        }

        activeDeck = incomingDeck
        transitionDeck = null
        secondaryCrossfadeTarget = null
        dualPlayerRoleHolder.reset()

        service.localPlayer = incomingPlayer
        service.reconcileAudioEffectSession()
        service.publishStreamTelemetry(incomingPlayer)

        dualForwardingPlayer.attachPlayer(incomingPlayer)

        outgoingPlayer.playWhenReady = false
        outgoingPlayer.volume = 0f
        val stopStart = System.nanoTime()
        outgoingPlayer.stop()
        val stopMs = (System.nanoTime() - stopStart) / 1_000_000.0
        outgoingPlayer.clearMediaItems()
        var reconcileMs = 0.0
        if (outgoingSessionId != C.AUDIO_SESSION_ID_UNSET && outgoingSessionId == incomingPlayer.audioSessionId) {
            val reconcileStart = System.nanoTime()
            service.reconcileAudioEffectSession(forceReopen = true)
            reconcileMs = (System.nanoTime() - reconcileStart) / 1_000_000.0
        }
        reserveDeck = outgoingDeck

        outgoingDeck.clearAutomation()
        incomingDeck.clearAutomation()
        val incomingSessionAfter = incomingPlayer.audioSessionId
        val activeVolAfter = incomingPlayer.volume
        val activeSpeedAfter = incomingPlayer.playbackParameters.speed
        Timber.tag("GlitchDiag").d(
            "completeHandoff outgoingSession=%d activeSession=%d->%d activeVol=%s->%s activeSpeed=%s->%s stopMs=%s reconcileMs=%s t=%d",
            outgoingSessionId,
            incomingSessionBefore,
            incomingSessionAfter,
            "%.3f".format(Locale.US, activeVolBefore),
            "%.3f".format(Locale.US, activeVolAfter),
            "%.3f".format(Locale.US, activeSpeedBefore),
            "%.3f".format(Locale.US, activeSpeedAfter),
            "%.2f".format(Locale.US, stopMs),
            "%.2f".format(Locale.US, reconcileMs),
            SystemClock.elapsedRealtime(),
        )
    }

    override fun cancel() {
        cancel(resetVolume = true, resetPauseAtEnd = true)
    }

    fun cancel(resetVolume: Boolean = true, resetPauseAtEnd: Boolean = true) {
        val secondary = transitionDeck
        secondary?.player?.apply {
            playWhenReady = false
            volume = 0f
            stop()
            clearMediaItems()
        }
        if (service.isPlayerInitialized()) {
            dualForwardingPlayer.attachPlayer(activeDeck.player)
        }
        activeDeck.clearAutomation()
        secondary?.clearAutomation()
        reserveDeck?.clearAutomation()
        dualPlayerRoleHolder.reset()
        if (service.isPlayerInitialized() && resetPauseAtEnd) {
            activeDeck.player.pauseAtEndOfMediaItems = false
        }
        releaseTransitionDeck()
        if (resetVolume && service.isPlayerInitialized()) {
            service.applyEffectiveVolumeImmediately()
        }
    }

    fun promoteDeck(incoming: ExoPlayer, filter: DjFilterAudioProcessor) {
        activeDeck = ExoDeck(incoming, filter, isIncoming = false)
        transitionDeck = null
        secondaryCrossfadeTarget = null
        dualPlayerRoleHolder.reset()
    }

    fun releaseTransitionDeck() {
        val deckToRelease = transitionDeck ?: return
        val activeSessionBefore = activeDeck.player.audioSessionId
        val activeVolBefore = activeDeck.player.volume
        val activeSpeedBefore = activeDeck.player.playbackParameters.speed
        transitionDeck = null
        secondaryCrossfadeTarget = null
        deckToRelease.clearAutomation()
        val playerToRelease = deckToRelease.player
        val releasedSessionId = playerToRelease.audioSessionId
        runCatching { playerToRelease.removeListener(service.secondaryCrossfadeListener) }
        runCatching { playerToRelease.playWhenReady = false }
        runCatching { playerToRelease.volume = 0f }
        var stopMs = 0.0
        runCatching {
            val stopStart = System.nanoTime()
            playerToRelease.stop()
            stopMs = (System.nanoTime() - stopStart) / 1_000_000.0
        }
        runCatching { playerToRelease.clearMediaItems() }
        var releaseMs = 0.0
        runCatching {
            val releaseStart = System.nanoTime()
            playerToRelease.release()
            releaseMs = (System.nanoTime() - releaseStart) / 1_000_000.0
        }
        var reconcileMs = 0.0
        if (releasedSessionId != C.AUDIO_SESSION_ID_UNSET && releasedSessionId == activeDeck.player.audioSessionId) {
            val reconcileStart = System.nanoTime()
            service.reconcileAudioEffectSession(forceReopen = true)
            reconcileMs = (System.nanoTime() - reconcileStart) / 1_000_000.0
        }
        service.unregisterStreamInspector(playerToRelease)
        service.playerEngineHolder.djFilterByPlayer.remove(playerToRelease)
        service.crossmixProcessorByPlayer.remove(playerToRelease)
        service.playerEngineHolder.varispeedFor(playerToRelease)?.pinnedEffect = null
        service.playerEngineHolder.varispeedByPlayer.remove(playerToRelease)
        val activeSessionAfter = activeDeck.player.audioSessionId
        val activeVolAfter = activeDeck.player.volume
        val activeSpeedAfter = activeDeck.player.playbackParameters.speed
        Timber.tag("GlitchDiag").d(
            "releaseTransitionDeck releasedSession=%d activeSession=%d->%d activeVol=%s->%s activeSpeed=%s->%s stopMs=%s releaseMs=%s reconcileMs=%s t=%d",
            releasedSessionId,
            activeSessionBefore,
            activeSessionAfter,
            "%.3f".format(Locale.US, activeVolBefore),
            "%.3f".format(Locale.US, activeVolAfter),
            "%.3f".format(Locale.US, activeSpeedBefore),
            "%.3f".format(Locale.US, activeSpeedAfter),
            "%.2f".format(Locale.US, stopMs),
            "%.2f".format(Locale.US, releaseMs),
            "%.2f".format(Locale.US, reconcileMs),
            SystemClock.elapsedRealtime(),
        )
    }

    fun releaseReserveDeck() {
        val deck = reserveDeck ?: return
        val activeSessionBefore = activeDeck.player.audioSessionId
        val activeVolBefore = activeDeck.player.volume
        val activeSpeedBefore = activeDeck.player.playbackParameters.speed
        reserveDeck = null
        deck.clearAutomation()
        val player = deck.player
        val releasedSessionId = player.audioSessionId
        runCatching { service.unregisterStreamInspector(player) }
        runCatching { service.playerEngineHolder.djFilterByPlayer.remove(player) }
        runCatching { service.crossmixProcessorByPlayer.remove(player) }
        runCatching { service.playerEngineHolder.varispeedFor(player)?.pinnedEffect = null }
        runCatching { service.playerEngineHolder.varispeedByPlayer.remove(player) }
        var releaseMs = 0.0
        runCatching {
            val releaseStart = System.nanoTime()
            player.release()
            releaseMs = (System.nanoTime() - releaseStart) / 1_000_000.0
        }
        var reconcileMs = 0.0
        if (releasedSessionId != C.AUDIO_SESSION_ID_UNSET && releasedSessionId == activeDeck.player.audioSessionId) {
            val reconcileStart = System.nanoTime()
            service.reconcileAudioEffectSession(forceReopen = true)
            reconcileMs = (System.nanoTime() - reconcileStart) / 1_000_000.0
        }
        val activeSessionAfter = activeDeck.player.audioSessionId
        val activeVolAfter = activeDeck.player.volume
        val activeSpeedAfter = activeDeck.player.playbackParameters.speed
        Timber.tag("GlitchDiag").d(
            "releaseReserveDeck releasedSession=%d activeSession=%d->%d activeVol=%s->%s activeSpeed=%s->%s releaseMs=%s reconcileMs=%s t=%d",
            releasedSessionId,
            activeSessionBefore,
            activeSessionAfter,
            "%.3f".format(Locale.US, activeVolBefore),
            "%.3f".format(Locale.US, activeVolAfter),
            "%.3f".format(Locale.US, activeSpeedBefore),
            "%.3f".format(Locale.US, activeSpeedAfter),
            "%.2f".format(Locale.US, releaseMs),
            "%.2f".format(Locale.US, reconcileMs),
            SystemClock.elapsedRealtime(),
        )
    }
}
