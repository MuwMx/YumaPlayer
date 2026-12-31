// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.playback.crossmix

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import kotlinx.coroutines.Dispatchers
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import re.muwmix.yuma.audiodsp.DjFilterAudioProcessor
import re.muwmix.yuma.audiodsp.VarispeedEffectsAudioProcessor
import re.muwmix.yuma.audiodsp.VarispeedEffectsState
import re.muwmix.yuma.cast.CastScreenState
import re.muwmix.yuma.constants.AudioOffload
import re.muwmix.yuma.constants.CrossmixAlwaysMixKey
import re.muwmix.yuma.constants.CrossmixLength
import re.muwmix.yuma.constants.CrossmixLengthKey
import re.muwmix.yuma.constants.CrossmixStuntsKey
import re.muwmix.yuma.constants.CrossmixStyleAuto
import re.muwmix.yuma.constants.CrossmixStyleKey
import re.muwmix.yuma.constants.CrossmixTempoKey
import re.muwmix.yuma.constants.CrossmixTempoMatch
import re.muwmix.yuma.constants.TransitionMode
import re.muwmix.yuma.constants.TransitionModeKey
import re.muwmix.yuma.db.entities.LyricsEntity
import re.muwmix.yuma.extensions.collect
import re.muwmix.yuma.extensions.currentMetadata
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.extensions.setOffloadEnabled
import re.muwmix.yuma.playback.cancelCrossfade
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.PlaybackConstants
import re.muwmix.yuma.playback.TransitionMarker
import re.muwmix.yuma.playback.audio.applyEffectiveVolumeImmediately
import re.muwmix.yuma.playback.audio.isPlayerInitialized
import re.muwmix.yuma.playback.audio.playbackAudioAttributes
import re.muwmix.yuma.playback.audio.reconcileAudioEffectSession
import re.muwmix.yuma.playback.crossfade.kickOffTrackAnalysis
import re.muwmix.yuma.playback.crossfade.kickOffUpcomingTrackAnalysis
import re.muwmix.yuma.playback.crossfade.pinOutgoingVarispeedForTrackChange
import re.muwmix.yuma.playback.crossfade.scheduleCrossfade
import re.muwmix.yuma.playback.engine.ExoDeckController
import re.muwmix.yuma.playback.engine.SafeTrackSelectionFactory
import re.muwmix.yuma.playback.engine.createMediaSourceFactory
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import timber.log.Timber

@OptIn(UnstableApi::class)
internal class MusicServiceCrossmixHost(
    private val service: MusicService,
) : CrossmixDirector.Host {
    override val currentPlayer: ExoPlayer get() = service.localPlayer

    override fun varispeedSpeed(player: ExoPlayer): Float =
        service.playerEngineHolder.varispeedFor(player)?.effectiveSpeed() ?: 1f

    internal fun updateTransitionMarker(marker: TransitionMarker?) {
        val blocked = when (service.transitionMode) {
            TransitionMode.OFF -> true
            TransitionMode.CROSSMIX -> isCrossmixLogicallyBlocked() || service.crossfadeState.isCrossfading
            TransitionMode.CROSSFADE, TransitionMode.AUTOMIX -> !service.crossfadeState.crossfadeEnabled
        }
        service._transitionMarker.value = if (blocked) null else marker?.takeIf { it.mediaId.isNotBlank() && it.positionMs > 0L }
    }

    internal fun isCrossmixLogicallyBlocked(): Boolean =
        !service.isPlayerInitialized() ||
            service.player.repeatMode == Player.REPEAT_MODE_ONE ||
            (service.castPlaybackRepository.screenState.value as? CastScreenState.Success)?.uiState?.isConnected == true ||
            service.sleepTimer.pauseWhenSongEnd.value

    internal fun createPlayerListener(
        onActiveMediaIdChanged: (String?) -> Unit = {},
    ): Player.Listener =
        object : Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    if (service.isCrossmixDirectorInitialized && service.transitionMode == TransitionMode.CROSSMIX) {
                        service.crossmixDirector.onUserSeek()
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                onActiveMediaIdChanged(mediaItem?.mediaId)
                if (service.isCrossmixDirectorInitialized && service.transitionMode == TransitionMode.CROSSMIX) {
                    service.crossmixDirector.onItemChanged()
                    service.crossmixDirector.schedule()
                }
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                if (service.isCrossmixDirectorInitialized && service.transitionMode == TransitionMode.CROSSMIX) {
                    service.crossmixDirector.onPlaybackParametersChanged()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (service.isCrossmixDirectorInitialized && service.transitionMode == TransitionMode.CROSSMIX) {
                    service.crossmixDirector.schedule()
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (service.isCrossmixDirectorInitialized && service.transitionMode == TransitionMode.CROSSMIX) {
                    service.crossmixDirector.schedule()
                }
            }
        }

    internal fun observeTransitionSettings() {
        service.dataStore.data.map { prefs ->
            val mode = prefs[TransitionModeKey]?.let { runCatching { TransitionMode.valueOf(it) }.getOrNull() } ?: TransitionMode.OFF
            val length = prefs[CrossmixLengthKey]?.let { runCatching { CrossmixLength.valueOf(it) }.getOrNull() } ?: CrossmixLength.MEDIUM
            val tempo = prefs[CrossmixTempoKey]?.let { runCatching { CrossmixTempoMatch.valueOf(it) }.getOrNull() } ?: CrossmixTempoMatch.FULL
            val styleRaw = prefs[CrossmixStyleKey]
            val style = if (styleRaw == null || styleRaw == CrossmixStyleAuto) null else runCatching { CrossmixStyle.valueOf(styleRaw) }.getOrNull()
            val stunts = prefs[CrossmixStuntsKey] ?: true
            val alwaysMix = prefs[CrossmixAlwaysMixKey] ?: true
            mode to CrossmixSettings(length, tempo, style, stunts, alwaysMix)
        }.distinctUntilChanged()
            .collect(service.scope) { (mode, settings) ->
                service.transitionMode = mode
                service.crossmixSettings = settings
                updateTransitionMarker(null)
                when (mode) {
                    TransitionMode.CROSSMIX -> {
                        service.crossfadeState.crossfadeEnabled = false
                        service.crossfadeState.automixEnabled = false
                        service.cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
                        service.crossmixDirector.onSettingsChanged()
                    }
                    TransitionMode.CROSSFADE, TransitionMode.AUTOMIX -> {
                        service.crossmixDirector.release()
                        service._crossmixStatus.value = null
                        service.crossfadeState.crossfadeEnabled = true
                        service.crossfadeState.automixEnabled = (mode == TransitionMode.AUTOMIX)
                        service.scheduleCrossfade()
                    }
                    TransitionMode.OFF -> {
                        service.crossmixDirector.release()
                        service._crossmixStatus.value = null
                        service.crossfadeState.crossfadeEnabled = false
                        service.crossfadeState.automixEnabled = false
                        service.cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
                    }
                }
                service.updateAudioOffload(service.dataStore.get(AudioOffload, false))
            }
    }

    override fun processorFor(player: Player): CrossmixTransitionAudioProcessor? =
        service.playerEngineHolder.crossmixProcessorFor(player)

    override fun createIncoming(index: Int, positionMs: Long, parameters: PlaybackParameters): ExoPlayer {
        val incomingDjFilter = DjFilterAudioProcessor()
        val incomingCrossmixProcessor = CrossmixTransitionAudioProcessor()
        val incomingVarispeed = VarispeedEffectsAudioProcessor()
        val incomingInspector = service.createDeckStreamInspector()
        val incoming = ExoPlayer
            .Builder(service.applicationContext)
            .setMediaSourceFactory(service.createMediaSourceFactory())
            .setRenderersFactory(service.createRenderersFactory(incomingDjFilter, incomingCrossmixProcessor, incomingInspector, incomingVarispeed))
            .setLoadControl(service.createPrimaryLoadControl())
            .setTrackSelector(DefaultTrackSelector(service, SafeTrackSelectionFactory()))
            .setHandleAudioBecomingNoisy(false)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(playbackAudioAttributes(), false)
            .setSeekBackIncrementMs(5000)
            .setSeekForwardIncrementMs(5000)
            .build()
            .apply {
                setOffloadEnabled(false)
            }
        service.registerStreamInspector(incoming, incomingInspector)
        service.playerEngineHolder.djFilterByPlayer[incoming] = incomingDjFilter
        service.crossmixProcessorByPlayer[incoming] = incomingCrossmixProcessor
        service.playerEngineHolder.varispeedByPlayer[incoming] = incomingVarispeed

        val queueItems = (0 until service.player.mediaItemCount).mapNotNull {
            runCatching { service.player.getMediaItemAt(it) }.getOrNull()
        }
        incoming.setMediaItems(queueItems, index.coerceIn(0, (queueItems.size - 1).coerceAtLeast(0)), positionMs)
        incoming.repeatMode = service.localPlayer.repeatMode
        incoming.shuffleModeEnabled = service.localPlayer.shuffleModeEnabled
        runCatching { incoming.setShuffleOrder(service.localPlayer.shuffleOrder) }
        incoming.playbackParameters = parameters
        incoming.volume = service.localPlayer.volume
        incoming.playWhenReady = false
        val activeSessionId = service.localPlayer.audioSessionId
        val previousSessionId = incoming.audioSessionId
        if (activeSessionId != C.AUDIO_SESSION_ID_UNSET && activeSessionId != 0) {
            incoming.setAudioSessionId(activeSessionId)
        }
        Timber.tag(PlaybackConstants.TAG).i(
            "Crossmix createIncoming audioSessionId: %d -> %d (result=%d)",
            previousSessionId,
            activeSessionId,
            incoming.audioSessionId,
        )
        return incoming
    }

    override fun promote(incoming: ExoPlayer, outgoing: ExoPlayer) {
        val diagOutgoingSessionBefore = outgoing.audioSessionId
        val diagIncomingSessionBefore = incoming.audioSessionId
        val diagLocalSessionBefore = service.localPlayer.audioSessionId
        val diagIncomingVolumeBefore = incoming.volume
        val diagIncomingSpeedBefore = incoming.playbackParameters.speed
        val diagOutgoingVolumeBefore = outgoing.volume
        val diagOutgoingSpeedBefore = outgoing.playbackParameters.speed
        outgoing.pauseAtEndOfMediaItems = true

        service.transferAudioEffects(incoming)
        incoming.repeatMode = outgoing.repeatMode
        incoming.shuffleModeEnabled = outgoing.shuffleModeEnabled
        runCatching { incoming.setShuffleOrder(outgoing.shuffleOrder) }

        service.localPlayer = incoming
        pinOutgoingVarispeedForTrackChange(
            outgoing = service.playerEngineHolder.varispeedFor(outgoing),
            incoming = service.playerEngineHolder.varispeedFor(incoming),
            currentEffect = VarispeedEffectsState.current,
            nextMediaId = incoming.currentMediaItem?.mediaId ?: incoming.currentMetadata?.id,
        )
        service.updateAudioOffload(service.dataStore.get(AudioOffload, false))
        service.reconcileAudioEffectSession()
        service.publishStreamTelemetry(incoming)
        service.playerEngineHolder.dualForwardingPlayer.attachPlayer(incoming)

        val exoDeckController = service.playerEngineHolder.controller as? ExoDeckController
        if (exoDeckController != null) {
            val filter = service.djFilterFor(incoming) ?: DjFilterAudioProcessor()
            exoDeckController.promoteDeck(incoming, filter)
        }

        val applyVolBefore = service.localPlayer.volume
        val applyStart = System.nanoTime()
        service.applyEffectiveVolumeImmediately()
        val applyMs = (System.nanoTime() - applyStart) / 1_000_000.0
        val applyVolAfter = service.localPlayer.volume
        if (abs(applyVolAfter - applyVolBefore) > 0.05f) {
            Timber.tag("GlitchDiag").d(
                "promote applyEffectiveVolumeImmediately jump before=%s after=%s delta=%s elapsedMs=%s t=%d",
                "%.3f".format(Locale.US, applyVolBefore),
                "%.3f".format(Locale.US, applyVolAfter),
                "%.3f".format(Locale.US, applyVolAfter - applyVolBefore),
                "%.2f".format(Locale.US, applyMs),
                SystemClock.elapsedRealtime(),
            )
        }

        incoming.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!service.crossmixDirector.isTransitioning || service.crossmixDirector.isOutgoingReleased(outgoing)) {
                    incoming.removeListener(this)
                    return
                }
                if (isPlaying) {
                    val finished = outgoing.playbackState == Player.STATE_ENDED ||
                        (outgoing.duration > 0 && outgoing.currentPosition >= outgoing.duration - 250)
                    if (!finished && !outgoing.playWhenReady) outgoing.play()
                } else {
                    if (outgoing.playWhenReady) outgoing.pause()
                }
            }
        })

        service.currentMediaMetadata.value = incoming.currentMetadata
        if (service.transitionMode == TransitionMode.CROSSMIX) {
            service.kickOffTrackAnalysis(incoming.currentMediaItem)
            service.kickOffUpcomingTrackAnalysis(incoming.currentMediaItemIndex)
        }
        Timber.tag("GlitchDiag").d(
            "promote outgoingSession=%d->%d incomingSession=%d->%d localSession=%d->%d incomingVol=%s->%s incomingSpeed=%s->%s outgoingVol=%s->%s outgoingSpeed=%s->%s t=%d",
            diagOutgoingSessionBefore,
            outgoing.audioSessionId,
            diagIncomingSessionBefore,
            incoming.audioSessionId,
            diagLocalSessionBefore,
            service.localPlayer.audioSessionId,
            "%.3f".format(Locale.US, diagIncomingVolumeBefore),
            "%.3f".format(Locale.US, incoming.volume),
            "%.3f".format(Locale.US, diagIncomingSpeedBefore),
            "%.3f".format(Locale.US, incoming.playbackParameters.speed),
            "%.3f".format(Locale.US, diagOutgoingVolumeBefore),
            "%.3f".format(Locale.US, outgoing.volume),
            "%.3f".format(Locale.US, diagOutgoingSpeedBefore),
            "%.3f".format(Locale.US, outgoing.playbackParameters.speed),
            SystemClock.elapsedRealtime(),
        )
    }

    override fun release(outgoing: ExoPlayer) {
        val activeBefore = service.localPlayer
        val activeSessionBefore = activeBefore.audioSessionId
        val activeVolBefore = activeBefore.volume
        val activeSpeedBefore = activeBefore.playbackParameters.speed
        val outgoingSessionId = outgoing.audioSessionId
        service.unregisterStreamInspector(outgoing)
        var stopMs = 0.0
        var clearMs = 0.0
        var releaseMs = 0.0
        runCatching {
            val stopStart = System.nanoTime()
            outgoing.stop()
            stopMs = (System.nanoTime() - stopStart) / 1_000_000.0
            val clearStart = System.nanoTime()
            outgoing.clearMediaItems()
            clearMs = (System.nanoTime() - clearStart) / 1_000_000.0
            val releaseStart = System.nanoTime()
            outgoing.release()
            releaseMs = (System.nanoTime() - releaseStart) / 1_000_000.0
        }
        service.playerEngineHolder.varispeedFor(outgoing)?.pinnedEffect = null
        service.playerEngineHolder.varispeedByPlayer.remove(outgoing)
        service.crossmixProcessorByPlayer.remove(outgoing)
        service.playerEngineHolder.djFilterByPlayer.remove(outgoing)
        var reconcileMs = 0.0
        if (outgoingSessionId != C.AUDIO_SESSION_ID_UNSET && outgoingSessionId == service.localPlayer.audioSessionId) {
            val reconcileStart = System.nanoTime()
            service.reconcileAudioEffectSession(forceReopen = true)
            reconcileMs = (System.nanoTime() - reconcileStart) / 1_000_000.0
        }
        val activeAfter = service.localPlayer
        val activeSessionAfter = activeAfter.audioSessionId
        val activeVolAfter = activeAfter.volume
        val activeSpeedAfter = activeAfter.playbackParameters.speed
        Timber.tag("GlitchDiag").d(
            "release outgoingSession=%d activeSession=%d->%d activeVol=%s->%s activeSpeed=%s->%s stopMs=%s clearMs=%s releaseMs=%s reconcileMs=%s t=%d",
            outgoingSessionId,
            activeSessionBefore,
            activeSessionAfter,
            "%.3f".format(Locale.US, activeVolBefore),
            "%.3f".format(Locale.US, activeVolAfter),
            "%.3f".format(Locale.US, activeSpeedBefore),
            "%.3f".format(Locale.US, activeSpeedAfter),
            "%.2f".format(Locale.US, stopMs),
            "%.2f".format(Locale.US, clearMs),
            "%.2f".format(Locale.US, releaseMs),
            "%.2f".format(Locale.US, reconcileMs),
            SystemClock.elapsedRealtime(),
        )
    }

    override fun discard(incoming: ExoPlayer) {
        runCatching {
            incoming.stop()
            incoming.clearMediaItems()
            incoming.release()
        }
        service.playerEngineHolder.varispeedFor(incoming)?.pinnedEffect = null
        service.playerEngineHolder.varispeedByPlayer.remove(incoming)
        service.crossmixProcessorByPlayer.remove(incoming)
        service.playerEngineHolder.djFilterByPlayer.remove(incoming)
    }

    override fun crossmixBlocker(): String? = when {
        service.transitionMode != TransitionMode.CROSSMIX -> "Crossfade is set to ${service.transitionMode.name.lowercase()}, not Crossmix"
        service.crossfadeState.isCrossfading -> "A plain crossfade is running"
        service.player.repeatMode == Player.REPEAT_MODE_ONE -> "Repeat one plays the song straight round"
        (service.castPlaybackRepository.screenState.value as? CastScreenState.Success)?.uiState?.isConnected == true -> "Casting: Crossmix waits until you're back"
        service.sleepTimer.pauseWhenSongEnd.value -> "The sleep timer stops after this song"
        else -> null
    }

    override fun nextIndex(): Int =
        if (service.player.repeatMode == Player.REPEAT_MODE_ONE) service.player.currentMediaItemIndex else service.player.nextMediaItemIndex

    override suspend fun lyrics(item: MediaItem): String? = withContext(Dispatchers.IO) {
        val stored = runCatching { service.database.lyrics(item.mediaId).first()?.lyrics }.getOrNull()
        if (stored != null) return@withContext stored.takeUnless { it == LyricsEntity.LYRICS_NOT_FOUND }
        val metadata = item.metadata ?: return@withContext null
        val lyrics = withTimeoutOrNull(1_500L) {
            runCatching { service.lyricsHelper.getLyrics(metadata) }.getOrNull()
        } ?: return@withContext null
        lyrics.takeUnless { it == LyricsEntity.LYRICS_NOT_FOUND }
    }

    override fun baseParameters(): PlaybackParameters = service.player.playbackParameters

    override fun onMixingChanged(mixing: Boolean) {
        service.crossmixMixing.value = mixing
    }

    override fun onStatus(status: String) {
        service._crossmixStatus.value = status
    }

    override fun albumOf(index: Int): String? {
        if (!service.crossfadeState.crossfadeGapless || index !in 0 until service.player.mediaItemCount) return null
        return service.player.getMediaItemAt(index).mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() }
    }

    override fun settings(): CrossmixSettings = service.crossmixSettings

    override fun learnedStartLatencyMs(): Double? = null

    override fun onStartLatencyLearned(ms: Double) {}

    override fun kickOffAnalysis(item: MediaItem) {
        service.kickOffTrackAnalysis(item)
    }

    override fun onPlannedMarkerChanged(marker: TransitionMarker?) {
        updateTransitionMarker(marker)
    }

    override fun fallbackDurationMs(): Long =
        if (service.crossfadeState.crossfadeDurationMs > 0L) service.crossfadeState.crossfadeDurationMs else 5_000L
}
