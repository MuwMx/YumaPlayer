/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.host

import re.muwmix.yuma.playback.discord.*
import re.muwmix.yuma.playback.history.*

import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.utils.dataStore

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.getSystemService
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.session.MediaNotification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.BuildConfig
import re.muwmix.yuma.audiodsp.CustomEqualizerAudioProcessor
import re.muwmix.yuma.cast.CastMediaItemResolver
import re.muwmix.yuma.cast.CastPlaybackRepositoryLocator
import re.muwmix.yuma.cast.CastScreenState
import re.muwmix.yuma.constants.AudioOffload
import re.muwmix.yuma.constants.CrossfadeEnabledKey
import re.muwmix.yuma.constants.DiscordTokenKey
import re.muwmix.yuma.constants.EnableDiscordRPCKey
import re.muwmix.yuma.constants.ListenBrainzEnabledKey
import re.muwmix.yuma.constants.ListenBrainzTokenKey
import re.muwmix.yuma.constants.SkipSilenceKey
import re.muwmix.yuma.constants.TransitionMode
import re.muwmix.yuma.constants.TransitionModeKey
import re.muwmix.yuma.extensions.currentMetadata
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playback.audio.applyEqSettingsToEffects
import re.muwmix.yuma.playback.audio.playbackAudioAttributes
import re.muwmix.yuma.playback.audio.setupAudioFocusRequest
import re.muwmix.yuma.playback.crossmix.CrossmixDirector
import re.muwmix.yuma.playback.discord.DiscordHoldController
import re.muwmix.yuma.playback.discord.DiscordPresenceApplier
import re.muwmix.yuma.playback.discord.DiscordSyncOrchestrator
import re.muwmix.yuma.playback.discord.DiscordSyncRequest
import re.muwmix.yuma.playback.PlaybackTiming
import re.muwmix.yuma.playback.isOffloadBlockedByTransition
import re.muwmix.yuma.playback.parseTransitionMode
import re.muwmix.yuma.playback.engine.createMediaSourceFactory
import re.muwmix.yuma.playback.engine.resolveMediaItemForCast
import re.muwmix.yuma.playback.cancelCrossfade
import re.muwmix.yuma.playback.isCastConnected
import re.muwmix.yuma.playback.scheduleCrossfade
import re.muwmix.yuma.playback.history.PlaybackHistoryStore
import re.muwmix.yuma.playback.history.PlaybackHistoryTracker
import re.muwmix.yuma.playback.history.remotePlaybackTrackingUrl as storeRemotePlaybackTrackingUrl
import re.muwmix.yuma.playback.listeners.createMusicServicePlayerListeners
import re.muwmix.yuma.playback.queue.moveInShuffleOrderInternal
import re.muwmix.yuma.playback.queue.queueManager
import re.muwmix.yuma.ui.screens.settings.DiscordPresenceManager
import re.muwmix.yuma.ui.screens.settings.ListenBrainzManager
import re.muwmix.yuma.utils.NetworkConnectivityObserver
import re.muwmix.yuma.utils.get
import timber.log.Timber

internal fun MusicService.startDiscordSyncWorker() = discordSyncOrchestrator.startDiscordSyncWorker()
internal fun MusicService.requestDiscordSync(reason: String, force: Boolean = false) =
    discordSyncOrchestrator.requestDiscordSync(reason, force)
internal fun MusicService.forceDiscordSync(reason: String) = discordSyncOrchestrator.forceDiscordSync(reason)
internal fun MusicService.ensureDiscordSyncFresh(epoch: Long) = discordSyncOrchestrator.ensureDiscordSyncFresh(epoch)

internal fun MusicService.updateActiveDiscordHoldState(nextHoldState: ActiveHoldState?) =
    discordHoldController.updateActiveDiscordHoldState(nextHoldState)
internal fun MusicService.reconcileDiscordHoldTimeoutJob(previousHoldState: ActiveHoldState?, nextHoldState: ActiveHoldState?) =
    discordHoldController.reconcileDiscordHoldTimeoutJob(previousHoldState, nextHoldState)
internal fun MusicService.clearDiscordHoldState() = discordHoldController.clearDiscordHoldState()
internal fun MusicService.markLastAppliedVisiblePresence(visibleDecision: DiscordPresenceDecision.Visible) =
    discordHoldController.markLastAppliedVisiblePresence(visibleDecision)

internal suspend fun MusicService.addPendingDiscordRefreshWaiter(waiter: CompletableDeferred<Boolean>) =
    discordSyncOrchestrator.addPendingDiscordRefreshWaiter(waiter)
internal suspend fun MusicService.takePendingDiscordRefreshWaiters(): List<CompletableDeferred<Boolean>> =
    discordSyncOrchestrator.takePendingDiscordRefreshWaiters()
internal suspend fun MusicService.requeueDiscordRefreshWaiters(waiters: List<CompletableDeferred<Boolean>>) =
    discordSyncOrchestrator.requeueDiscordRefreshWaiters(waiters)
internal fun MusicService.completeDiscordRefreshWaiters(waiters: List<CompletableDeferred<Boolean>>, result: Boolean) =
    discordSyncOrchestrator.completeDiscordRefreshWaiters(waiters, result)
internal suspend fun MusicService.refreshDiscordNow(): Boolean = discordSyncOrchestrator.refreshDiscordNow()
internal suspend fun MusicService.syncDiscordStateInternal(request: DiscordSyncRequest) =
    discordSyncOrchestrator.syncDiscordStateInternal(request)

internal suspend fun MusicService.applyDiscordPresenceDecision(
    request: DiscordSyncRequest,
    resolution: DiscordPresenceResolution,
    token: String,
    song: re.muwmix.yuma.db.entities.Song?,
): Boolean = DiscordPresenceApplier(this).applyDiscordPresenceDecision(request, resolution, token, song)

internal suspend fun MusicService.buildDiscordPresenceSnapshot(
    song: re.muwmix.yuma.db.entities.Song?,
    isPaused: Boolean,
): DiscordPresenceSnapshot? = DiscordPresenceApplier(this).buildDiscordPresenceSnapshot(song, isPaused)

internal fun MusicService.historyThresholdMs(): Long = PlaybackHistoryTracker(this).historyThresholdMs()
internal fun MusicService.currentHistoryPlayedMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long =
    PlaybackHistoryTracker(this).currentHistoryPlayedMs(nowElapsedMs)
internal fun MusicService.flushCurrentHistoryPlayedTime(nowElapsedMs: Long = SystemClock.elapsedRealtime()) =
    PlaybackHistoryTracker(this).flushCurrentHistoryPlayedTime(nowElapsedMs)

internal fun MusicService.updatePendingHistoryFinalization(
    mediaId: String,
    sessionToken: Long,
    result: ImmediateHistoryResult,
) = PlaybackHistoryStore(this).updatePendingHistoryFinalization(mediaId, sessionToken, result)
internal fun MusicService.enqueueCurrentHistorySessionForFinalization() =
    PlaybackHistoryStore(this).enqueueCurrentHistorySessionForFinalization()
internal fun MusicService.popPendingHistoryFinalization(mediaId: String): PendingHistoryFinalization? =
    PlaybackHistoryStore(this).popPendingHistoryFinalization(mediaId)

internal fun MusicService.beginHistorySession(mediaId: String?, forceNew: Boolean = false) =
    PlaybackHistoryTracker(this).beginHistorySession(mediaId, forceNew)
internal fun MusicService.updateHistoryTrackingPlaybackState() = PlaybackHistoryTracker(this).updateHistoryTrackingPlaybackState()
internal fun MusicService.syncHistoryThresholdJob() = PlaybackHistoryTracker(this).syncHistoryThresholdJob()
internal fun MusicService.maybeRecordCurrentPlaybackHistory() =
    PlaybackHistoryStore(this, PlaybackHistoryTracker(this)).maybeRecordCurrentPlaybackHistory()

internal suspend fun MusicService.insertPlaybackHistoryEvent(
    mediaId: String,
    playTimeMs: Long,
    mediaMetadata: MediaMetadata?,
): Long? = PlaybackHistoryStore(this).insertPlaybackHistoryEvent(mediaId, playTimeMs, mediaMetadata)

internal suspend fun MusicService.registerRemotePlaybackHistory(mediaId: String): Boolean =
    PlaybackHistoryStore(this).registerRemotePlaybackHistory(mediaId)

internal fun re.muwmix.yuma.innertube.models.response.PlayerResponse.PlaybackTracking.remotePlaybackTrackingUrl(): String? =
    storeRemotePlaybackTrackingUrl()

internal fun MusicService.notifyScrobbleManagerOnStart() =
    scrobbleManager?.onSongStart(player.currentMetadata, duration = player.duration)
internal fun MusicService.notifyScrobbleManagerOnStop() = scrobbleManager?.onSongStop()
internal fun MusicService.updateScrobbleManagerState(isPlaying: Boolean) =
    scrobbleManager?.onPlayerStateChanged(isPlaying, player.currentMetadata, duration = player.duration)

internal fun MusicService.ensurePresenceManagerInternal() {
    if (DiscordPresenceManager.isRunning() && lastPresenceToken != null) return

    scope.launch {
        if (!dataStore.get(EnableDiscordRPCKey, true)) {
            if (DiscordPresenceManager.isRunning()) {
                Timber.tag("MusicService").d("Discord RPC disabled → stopping presence manager")
                try {
                    DiscordPresenceManager.stop()
                } catch (_: Exception) {
                }
                lastPresenceToken = null
            }
            return@launch
        }

        val key: String = dataStore.get(DiscordTokenKey, "")
        if (key.isNullOrBlank()) {
            if (DiscordPresenceManager.isRunning()) {
                Timber.tag("MusicService").d("No Discord OAuth session -> stopping presence manager")
                try {
                    DiscordPresenceManager.stop()
                } catch (_: Exception) {
                }
                lastPresenceToken = null
            }
            return@launch
        }

        if (DiscordPresenceManager.isRunning() && lastPresenceToken == key) {
            return@launch
        }

        try {
            DiscordPresenceManager.stop()
            DiscordPresenceManager.start(
                context = this@ensurePresenceManagerInternal,
                token = key,
            )
            DiscordPresenceManager.setOnTransportInvalidated { reason ->
                Timber.tag(re.muwmix.yuma.playback.discord.DiscordConstants.DISCORD_SYNC_TAG).w(
                    "transport invalidated reason=%s; requesting forced sync",
                    reason,
                )
                requestDiscordSync(
                    reason = "transport_invalidated:$reason",
                    force = true,
                )
            }
            Timber.tag("MusicService").d("Presence manager started")
            lastPresenceToken = key
            requestDiscordSync(
                reason = "presence_manager_started",
                force = true,
            )
        } catch (ex: Exception) {
            Timber.tag("MusicService").e(ex, "Failed to start presence manager")
        }
    }
}

internal suspend fun MusicService.handlePresenceAndListenBrainzInternal(
    mediaId: String?,
    mediaMetadata: MediaMetadata?,
    durationMs: Long,
    positionMs: Long,
    reason: String,
) {
    listenBrainzJob?.cancel()
    listenBrainzJob = scope.launch(Dispatchers.IO) {
        try {
            delay(500L)
            val song = if (mediaId != null) database.song(mediaId).first() else null
            val finalSong =
                resolvePresenceSong(
                    dbSong = song,
                    mediaMetadata = mediaMetadata,
                    durationMs = durationMs,
                ) ?: return@launch

            val lbEnabled = dataStore.get(ListenBrainzEnabledKey, false)
            val lbToken = dataStore.get(ListenBrainzTokenKey, "")
            if (lbEnabled && !lbToken.isNullOrBlank()) {
                ListenBrainzManager.submitPlayingNow(this@handlePresenceAndListenBrainzInternal, lbToken, finalSong, positionMs)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag("MusicService").v(e, "ListenBrainz playing_now submit failed for $reason")
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun MusicService.initializePlaybackCore(timingStartNanos: Long) {
    val localInspector = createDeckStreamInspector()
    playerListeners = createMusicServicePlayerListeners()
    var localEqualizer: CustomEqualizerAudioProcessor? = null
    val localDjFilter =
        playerEngineHolder.initializeLocalPlayer(
            context = this,
            mediaSourceFactory = createMediaSourceFactory(),
            renderersFactoryProvider = { djFilter, crossmixProcessor, varispeed ->
                createRenderersFactory(
                    djFilter,
                    crossmixProcessor,
                    localInspector,
                    varispeed,
                    onEqualizerCreated = { localEqualizer = it },
                )
            },
            loadControl = createPrimaryLoadControl(),
            audioAttributes = playbackAudioAttributes(),
            analyticsListener = PlaybackStatsListener(false, playerListeners),
            audioEffectPlayerListener = playerListeners.audioEffectPlayerListener,
        )
    localEqualizer?.let { playerEngineHolder.eqByPlayer[localPlayer] = it }
    registerStreamInspector(localPlayer, localInspector)
    if (BuildConfig.DEBUG) {
        PlaybackTiming.log("PLAYER_CREATED", startNanos = timingStartNanos)
    }
    castPlaybackRepository = CastPlaybackRepositoryLocator.get(this)
    val localPlayerForwarder = playerEngineHolder.createLocalPlayerForwarder()
    val basePlayer =
        castPlaybackRepository
            .createPlayer(
                context = this,
                localPlayer = localPlayerForwarder,
                mediaItemResolver = CastMediaItemResolver(::resolveMediaItemForCast),
            )
    player =
        playerEngineHolder
            .attachDeckController(
                service = this,
                basePlayer = basePlayer,
                localDjFilter = localDjFilter,
                localPlayerForwarder = localPlayerForwarder,
            ).apply {
                addListener(playerListeners)
                sleepTimer = AdvancedSleepTimer(scope, this)
                addListener(sleepTimer)
                addListener(
                    crossmixHost.createPlayerListener(
                        onActiveMediaIdChanged = { mediaId ->
                            if (isMediaLibrarySessionCallbackInitialized) {
                                mediaLibrarySessionCallback.downloadUtil.activePlayingMediaId = mediaId
                            }
                        },
                    ),
                )
            }
    playerInitialized.value = true
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun MusicService.initializePlaybackIntegrations() {
    crossmixDirector = CrossmixDirector(scope = scope, host = crossmixHost)
    crossmixHost.observeTransitionSettings()
    var wasCastConnected = isCastConnected()
    scope.launch {
        castPlaybackRepository.screenState.collect { state ->
            val isConnected = (state as? CastScreenState.Success)?.uiState?.isConnected == true
            if (isConnected == wasCastConnected) return@collect
            wasCastConnected = isConnected
            if (isConnected) {
                if (transitionMode == TransitionMode.CROSSMIX) {
                    crossmixDirector.release()
                } else {
                    cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
                }
            } else {
                scheduleCrossfade()
            }
        }
    }
    queueManager
    widgetUpdater =
        MusicServiceWidgetUpdater(
            service = this,
            player = player,
            scope = scope,
            loadWidgetInsights = loadWidgetInsightsUseCase,
        )

    sponsorBlockPlaybackController.attach(
        player = player,
        scope = scope,
        playbackSourceProvider = { mediaId ->
            actualPlaybackSources.value[mediaId] ?: currentPlaybackSource
        },
        isTransitionActive = {
            crossfadeState.isCrossfading || crossfadeState.crossfadeHandoffInProgress || (isControllerInitialized && playerEngineHolder.controller.transitionDeck != null)
        },
    )

    audioPolicyHolder.audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        audioPolicyHolder.audioManager.setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_ALL)
    }
    wakeLock =
        (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ArchiveTune:Playback")
            .also { it.setReferenceCounted(false) }
    setupAudioFocusRequest()
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun MusicService.initializeMediaSessionAndConnectivity(
    setNotificationProvider: (MediaNotification.Provider) -> Unit,
) {
    mediaLibrarySessionCallback.apply {
        toggleLike = ::toggleLike
        toggleStartRadio = ::toggleStartRadio
        toggleLibrary = ::toggleLibrary
        moveInShuffleOrder = ::moveInShuffleOrderInternal
    }
    serviceSessionHolder.buildMediaLibrarySession(
        service = this,
        player = player,
        callback = mediaLibrarySessionCallback,
        scope = scope,
    )
    setNotificationProvider(
        serviceSessionHolder.createNotificationProvider(this),
    )

    player.repeatMode = REPEAT_MODE_OFF

    serviceSessionHolder.initSessionTokenAndController(this, MusicService::class.java)

    connectivityManager = getSystemService()!!
    connectivityObserver = NetworkConnectivityObserver(this)

    serviceLifecycle.registerBecomingNoisyReceiver()

    scope.launch {
        equalizerService.isActiveFlow.collect {
            val offloadEnabled = dataStore.get(AudioOffload, false)
            val skipSilenceEnabled = dataStore.get(SkipSilenceKey, false)
            val transitionMode = parseTransitionMode(dataStore.get(TransitionModeKey))
            val crossfadeEnabled = dataStore.get(CrossfadeEnabledKey, false)
            val transitionBlocked = isOffloadBlockedByTransition(transitionMode, crossfadeEnabled)
            updateAudioOffload(offloadEnabled && !skipSilenceEnabled && !transitionBlocked)
            applyEqSettingsToEffects(desiredEqSettings.value)
        }
    }
}
