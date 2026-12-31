/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:Suppress("DEPRECATION")

package re.muwmix.yuma.playback

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.net.ConnectivityManager
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import re.muwmix.yuma.audiodsp.AudioDeck
import re.muwmix.yuma.audiodsp.CustomEqualizerAudioProcessor
import re.muwmix.yuma.audiodsp.DjFilterAudioProcessor
import re.muwmix.yuma.audiodsp.VarispeedEffectsAudioProcessor
import re.muwmix.yuma.cast.CastPlaybackRepository
import re.muwmix.yuma.constants.HiFiResamplerKey
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.constants.PreferUsbDacKey
import re.muwmix.yuma.constants.SkipSilenceKey
import re.muwmix.yuma.constants.StopMusicOnTaskClearKey
import re.muwmix.yuma.constants.TransitionMode
import re.muwmix.yuma.constants.UsbPassthroughKey
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.FormatEntity
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.di.DownloadCache
import re.muwmix.yuma.di.PlayerCache
import re.muwmix.yuma.extensions.currentMetadata
import re.muwmix.yuma.lyrics.LyricsHelper
import re.muwmix.yuma.lyrics.LyricsPreloadManager
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playback.audio.AudioFxService
import re.muwmix.yuma.playback.audio.AudioLabStore
import re.muwmix.yuma.playback.audio.AudioOutputs
import re.muwmix.yuma.playback.audio.AudioSignalPathState
import re.muwmix.yuma.playback.audio.AudioSignalPathTracker
import re.muwmix.yuma.playback.audio.EqualizerService
import re.muwmix.yuma.playback.audio.MusicServiceAudioPass
import re.muwmix.yuma.playback.audio.ServiceAudioPolicyHolder
import re.muwmix.yuma.playback.audio.StreamInspector
import re.muwmix.yuma.playback.audio.applyEqSettingsToEffects
import re.muwmix.yuma.playback.audio.ensureAudioEffects
import re.muwmix.yuma.playback.audio.isPlayerInitialized
import re.muwmix.yuma.playback.audio.onAudioOutputDeviceChanged
import re.muwmix.yuma.playback.audio.pass.AudioPass
import re.muwmix.yuma.playback.audio.pass.PassBlocker
import re.muwmix.yuma.playback.crossfade.isFullyCached
import re.muwmix.yuma.playback.crossfade.kickOffTrackAnalysis
import re.muwmix.yuma.playback.crossmix.CrossmixDirector
import re.muwmix.yuma.playback.crossmix.CrossmixSettings
import re.muwmix.yuma.playback.crossmix.CrossmixTransitionAudioProcessor
import re.muwmix.yuma.playback.crossmix.MusicServiceCrossmixHost
import re.muwmix.yuma.playback.discord.DiscordHoldController
import re.muwmix.yuma.playback.discord.DiscordSyncOrchestrator
import re.muwmix.yuma.playback.discord.PausedPresenceGate
import re.muwmix.yuma.playback.discord.resolvePresenceSong
import re.muwmix.yuma.playback.engine.FLAC_CACHE_KEY_PREFIX
import re.muwmix.yuma.playback.engine.PlayerEngineHolder
import re.muwmix.yuma.playback.engine.StreamPrefetcher
import re.muwmix.yuma.playback.engine.shouldBypassPlayerCache
import re.muwmix.yuma.playback.history.PlaybackHistoryStore
import re.muwmix.yuma.playback.host.AdvancedSleepTimer
import re.muwmix.yuma.playback.host.MusicServiceWidgetUpdater
import re.muwmix.yuma.playback.host.ServiceConfigCollector
import re.muwmix.yuma.playback.host.ensurePresenceManagerInternal
import re.muwmix.yuma.playback.host.handlePresenceAndListenBrainzInternal
import re.muwmix.yuma.playback.host.initializeMediaSessionAndConnectivity
import re.muwmix.yuma.playback.host.initializePlaybackCore
import re.muwmix.yuma.playback.host.initializePlaybackIntegrations
import re.muwmix.yuma.playback.host.startDiscordSyncWorker
import re.muwmix.yuma.playback.listeners.MusicServicePlayerListeners
import re.muwmix.yuma.playback.queue.QueuePersistenceStore
import re.muwmix.yuma.playback.queue.addToQueueInternal
import re.muwmix.yuma.playback.queue.clearQueueInternal
import re.muwmix.yuma.playback.queue.createQueuePersistenceStore
import re.muwmix.yuma.playback.queue.markArtistAsAiInternal
import re.muwmix.yuma.playback.queue.onInfiniteQueueDisabledInternal
import re.muwmix.yuma.playback.queue.onInfiniteQueueEnabledInternal
import re.muwmix.yuma.playback.queue.playFromVoiceSearchInternal
import re.muwmix.yuma.playback.queue.playNextInternal
import re.muwmix.yuma.playback.queue.playQueueInternal
import re.muwmix.yuma.playback.queue.setDislikeInternal
import re.muwmix.yuma.playback.queue.startRadioSeamlesslyInternal
import re.muwmix.yuma.playback.queue.stopAndClearPlaybackInternal
import re.muwmix.yuma.playback.queue.toggleDislikeInternal
import re.muwmix.yuma.playback.queue.toggleLibraryInternal
import re.muwmix.yuma.playback.queue.toggleLikeInternal
import re.muwmix.yuma.playback.queue.toggleStartRadioInternal
import re.muwmix.yuma.playback.queue.unmarkArtistAsAiInternal
import re.muwmix.yuma.playback.queues.EmptyQueue
import re.muwmix.yuma.playback.queues.Queue
import re.muwmix.yuma.playback.queues.SpotifyQueue
import re.muwmix.yuma.playback.recovery.PlaybackRecoveryEngine
import re.muwmix.yuma.playback.recovery.PlaybackStreamRecoveryTracker
import re.muwmix.yuma.playback.resolvers.updateActualPlaybackSources
import re.muwmix.yuma.playback.service.MusicServiceLifecycle
import re.muwmix.yuma.playback.service.MusicServiceLifecycleDelegate
import re.muwmix.yuma.playback.service.createPlaybackRecoveryEngine
import re.muwmix.yuma.playback.session.MediaLibrarySessionCallback
import re.muwmix.yuma.playback.session.MusicServiceNotification
import re.muwmix.yuma.playback.session.ServiceSessionHolder
import re.muwmix.yuma.playback.together.ServiceTogetherCoordinator
import re.muwmix.yuma.playback.together.createTogetherCoordinator
import re.muwmix.yuma.spotify.SpotifyPlaceholders
import re.muwmix.yuma.spotify.SpotifyPlaybackResolver
import re.muwmix.yuma.utils.NetworkConnectivityObserver
import re.muwmix.yuma.utils.ProxyAuth
import re.muwmix.yuma.utils.SyncUtils
import re.muwmix.yuma.utils.YTPlayerUtils
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.isLocalMediaId
import re.muwmix.yuma.utils.reportException
import re.muwmix.yuma.widget.LoadWidgetInsightsUseCase

internal typealias PendingHistoryFinalization = re.muwmix.yuma.playback.history.PendingHistoryFinalization
internal typealias ImmediateHistoryResult = re.muwmix.yuma.playback.history.ImmediateHistoryResult

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class, UnstableApi::class)
@AndroidEntryPoint
class MusicService : MediaLibraryService() {
    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var lyricsHelper: LyricsHelper

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var dislikeStore: re.muwmix.yuma.utils.DislikeStore

    @Inject
    lateinit var aiMarkedArtistsStore: re.muwmix.yuma.aicontentfilter.AiMarkedArtistsStore

    @Inject
    lateinit var loadAiContentFilterPolicyUseCase: re.muwmix.yuma.aicontentfilter.LoadAiContentFilterPolicyUseCase

    @Inject
    lateinit var filterAiContentUseCase: re.muwmix.yuma.aicontentfilter.FilterAiContentUseCase

    @Inject
    lateinit var mediaLibrarySessionCallback: MediaLibrarySessionCallback

    internal val isMediaLibrarySessionCallbackInitialized: Boolean
        get() = ::mediaLibrarySessionCallback.isInitialized

    @Inject
    internal lateinit var losslessStreamResolver: dagger.Lazy<re.muwmix.yuma.playback.resolvers.LosslessStreamResolver>

    @Inject
    internal lateinit var loadWidgetInsightsUseCase: LoadWidgetInsightsUseCase

    @Inject
    lateinit var sponsorBlockPlaybackController: re.muwmix.yuma.sponsorblock.SponsorBlockPlaybackController

    @Inject
    lateinit var equalizerService: EqualizerService

    @Inject
    lateinit var audioFxService: AudioFxService

    @Inject
    lateinit var audioLabStore: AudioLabStore

    val isEqualizerServiceActive: Boolean
        get() = runCatching { equalizerService.isEnabled() }.getOrDefault(false)

    fun releaseEqualizerService() {
        runCatching { equalizerService.release() }
    }

    internal var scopeJob = Job()
    internal var scope = CoroutineScope(Dispatchers.Main + scopeJob)
    internal var ioScope = CoroutineScope(Dispatchers.IO + scopeJob)

    val audioOutputs by lazy { AudioOutputs(this) }
    val audioPass by lazy { AudioPass(this, audioOutputs) }

    private val audioPassCoordinator by lazy {
        MusicServiceAudioPass(
            scope = scope,
            dataStore = dataStore,
            audioLabStore = audioLabStore,
            audioOutputs = audioOutputs,
            audioPass = audioPass,
            playerVolume = playerVolume,
            onUpdateAudioOffload = ::updateAudioOffload,
            onReapplyEq = { applyEqSettingsToEffects(desiredEqSettings.value) },
        )
    }

    val passBlockers: StateFlow<Set<PassBlocker>>
        get() = audioPassCoordinator.passBlockers

    var preferredDeviceId: Int? = null
        private set

    fun setPreferredAudioDevice(deviceId: Int?) {
        preferredDeviceId = deviceId
        audioOutputs.select(deviceId)
    }

    private fun applyOutputRoute(device: AudioDeviceInfo?) {
        if (playerEngineHolder.isLocalPlayerInitialized) localPlayer.setPreferredAudioDevice(device)
        secondaryCrossfadePlayer?.setPreferredAudioDevice(device)
    }

    fun clearPassBlockers() = audioPassCoordinator.clearPassBlockers()

    fun restorePassBlockers() = audioPassCoordinator.restorePassBlockers()

    val canRestorePassBlockers: Flow<Boolean>
        get() = audioPassCoordinator.canRestorePassBlockers

    internal val currentPlaybackSourceFlow = MutableStateFlow(PlaybackSource.YT_MUSIC)
    var currentPlaybackSource: PlaybackSource
        get() = currentPlaybackSourceFlow.value
        set(value) { currentPlaybackSourceFlow.value = value }

    internal val actualPlaybackSources = MutableStateFlow<Map<String, PlaybackSource>>(emptyMap())

    internal fun setActualPlaybackSource(mediaId: String, source: PlaybackSource) {
        if (mediaId.isBlank()) return
        val currentPlayingId = runCatching { player.currentMediaItem?.mediaId }.getOrNull()
        actualPlaybackSources.update { current ->
            updateActualPlaybackSources(current, mediaId, source, currentPlayingId)
        }
    }

    internal val configCollector by lazy {
        ServiceConfigCollector(
            context = this,
            scope = scope,
            database = database,
            dataStore = dataStore,
            actualPlaybackSources = actualPlaybackSources,
        )
    }

    internal val audioPolicyHolder by lazy {
        ServiceAudioPolicyHolder(
            context = this,
            scope = scope,
            ioScope = ioScope,
            dataStore = dataStore,
            onAudioOutputDeviceChanged = { onAudioOutputDeviceChanged() },
            ensureAudioEffects = { ensureAudioEffects(it) },
            desiredEqSettings = configCollector.desiredEqSettings,
        )
    }

    internal val playerEngineHolder = PlayerEngineHolder()
    internal val serviceSessionHolder = ServiceSessionHolder()

    var pauseOnDeviceMuteEnabled: Boolean get() = audioPolicyHolder.pauseOnDeviceMuteEnabled; set(v) { audioPolicyHolder.pauseOnDeviceMuteEnabled = v }
    var deviceMutePlaybackRecoveryVolumePercent: Int get() = audioPolicyHolder.deviceMutePlaybackRecoveryVolumePercent; set(v) { audioPolicyHolder.deviceMutePlaybackRecoveryVolumePercent = v }
    var wasAutoPausedByDeviceMute: Boolean get() = audioPolicyHolder.wasAutoPausedByDeviceMute; set(v) { audioPolicyHolder.wasAutoPausedByDeviceMute = v }
    internal val autoStartOnBluetoothEnabled: Boolean get() = serviceLifecycle.autoStartOnBluetoothEnabled
    internal var wakeLock: PowerManager.WakeLock? = null

    internal val serviceLifecycle: MusicServiceLifecycle by lazy {
        MusicServiceLifecycle(
            scope = scope,
            ioScope = ioScope,
            delegate = MusicServiceLifecycleDelegate(this),
        )
    }
    internal val binder = MusicBinder()

    lateinit var connectivityManager: ConnectivityManager
    lateinit var connectivityObserver: NetworkConnectivityObserver
    val isNetworkConnected = MutableStateFlow(false)
    val waitingForNetworkConnection: MutableStateFlow<Boolean> get() = playbackRecoveryEngine.waitingForNetworkConnection
    internal var networkStallRecoveryJob: Job? get() = playbackRecoveryEngine.networkStallRecoveryJob; set(value) { playbackRecoveryEngine.networkStallRecoveryJob = value }

    val playbackRecoveryEngine: PlaybackRecoveryEngine by lazy {
        createPlaybackRecoveryEngine()
    }

    @Volatile var isLowDataEnabled: Boolean = true
    internal fun invalidatePlaybackUrlCache(mediaId: String) = playerEngineHolder.invalidatePlaybackUrlCache(mediaId)
    internal fun invalidateLosslessUrlCache(mediaId: String) = playerEngineHolder.invalidateLosslessUrlCache(mediaId)

    internal var currentQueue: Queue = EmptyQueue
    var queueTitle: String? = null
    var queueOriginRoute: String? = null
    @Volatile
    internal var isInitializingQueue = false

    @Volatile
    var isRestoringPersistentState = false

    @Volatile
    internal var isHydratingRestoredQueue = false
    internal val restoredQueueHydrationGeneration = AtomicLong(0L)
    internal var restoredQueueBackfillJob: Job? = null

    @Volatile
    internal var suppressAutoPlayback = false

    internal val discordHoldController = DiscordHoldController(this)
    internal val discordSyncOrchestrator by lazy { DiscordSyncOrchestrator(this, discordHoldController) }

    internal var pausedPresenceGate: PausedPresenceGate get() = discordHoldController.pausedPresenceGate; set(v) { discordHoldController.pausedPresenceGate = v }
    internal var discordServiceStopping: Boolean get() = discordSyncOrchestrator.discordServiceStopping; set(v) { discordSyncOrchestrator.discordServiceStopping = v }
    internal var lastPresenceToken: String? get() = discordSyncOrchestrator.lastPresenceToken; set(v) { discordSyncOrchestrator.lastPresenceToken = v }

    internal val playbackStreamRecoveryTracker = PlaybackStreamRecoveryTracker()
    internal val queuePersistenceStore: QueuePersistenceStore by lazy {
        createQueuePersistenceStore()
    }
    internal val historyCoordinator = re.muwmix.yuma.playback.history.ServicePlaybackHistoryCoordinator()
    internal val serverQueueSyncCoordinator = re.muwmix.yuma.playback.history.ServerQueueSyncCoordinator(this)

    val currentMediaMetadata: MutableStateFlow<re.muwmix.yuma.models.MediaMetadata?> get() = configCollector.currentMediaMetadata
    val queueRestoreCompleted = MutableStateFlow(false)
    val infiniteQueueLoading = MutableStateFlow(false)
    val previousQueueLoading = MutableStateFlow(false)
    internal var infiniteQueueJob: Job? = null
    internal var listenBrainzJob: Job? = null
    val playerInitialized = MutableStateFlow(false)
    val currentSong: StateFlow<Song?> get() = configCollector.currentSong
    val isCurrentSongLiked: StateFlow<Boolean> get() = configCollector.isCurrentSongLiked
    val currentFormat: kotlinx.coroutines.flow.Flow<FormatEntity?> get() = configCollector.currentFormat

    val normalizeFactor: MutableStateFlow<Float> get() = audioPolicyHolder.normalizeFactor
    var audioNormalizationEnabled: Boolean get() = audioPolicyHolder.audioNormalizationEnabled; set(v) { audioPolicyHolder.audioNormalizationEnabled = v }
    var playerVolume: MutableStateFlow<Float> get() = audioPolicyHolder.playerVolume; set(v) { audioPolicyHolder.playerVolume = v }
    val audioFocusVolumeFactor: MutableStateFlow<Float> get() = audioPolicyHolder.audioFocusVolumeFactor
    internal val crossfadeState = re.muwmix.yuma.playback.crossfade.CrossfadeStateHolder()
    val isControllerInitialized: Boolean get() = playerEngineHolder.isControllerInitialized
    val activeDeck: AudioDeck get() = playerEngineHolder.activeDeck
    val transitionDeck: AudioDeck? get() = playerEngineHolder.transitionDeck
    val secondaryCrossfadePlayer: ExoPlayer? get() = playerEngineHolder.secondaryCrossfadePlayer
    val crossmixProcessorByPlayer: ConcurrentHashMap<ExoPlayer, CrossmixTransitionAudioProcessor>
        get() = playerEngineHolder.crossmixProcessorByPlayer

    fun crossmixProcessorFor(player: Player?): CrossmixTransitionAudioProcessor? =
        playerEngineHolder.crossmixProcessorFor(player)

    var transitionMode: TransitionMode = TransitionMode.OFF
        internal set

    var crossmixSettings: CrossmixSettings = CrossmixSettings.Default
        internal set

    lateinit var crossmixDirector: CrossmixDirector

    val isCrossmixDirectorInitialized: Boolean get() = ::crossmixDirector.isInitialized

    internal val crossmixHost by lazy { MusicServiceCrossmixHost(this) }

    internal val _crossmixStatus = MutableStateFlow<String?>(null)
    val crossmixStatus: StateFlow<String?> = _crossmixStatus.asStateFlow()

    val crossmixMixing = MutableStateFlow(false)

    val isMixing: StateFlow<Boolean> = crossmixMixing.asStateFlow()

    private val audioSignalPathTracker by lazy {
        AudioSignalPathTracker(
            isActivePlayer = { owner -> isPlayerInitialized() && owner === localPlayer },
            audioOutputsProvider = { audioOutputs },
        )
    }

    internal fun createDeckStreamInspector(): AudioSignalPathTracker.DeckStreamInspector =
        audioSignalPathTracker.createDeckStreamInspector()

    internal fun registerStreamInspector(player: ExoPlayer, inspector: AudioSignalPathTracker.DeckStreamInspector) =
        audioSignalPathTracker.registerStreamInspector(player, inspector)

    internal fun unregisterStreamInspector(player: ExoPlayer) =
        audioSignalPathTracker.unregisterStreamInspector(player)

    internal fun publishStreamTelemetry(player: ExoPlayer) =
        audioSignalPathTracker.publishStreamTelemetry(player)

    val audioSignalPath: StateFlow<AudioSignalPathState>
        get() = audioSignalPathTracker.audioSignalPath

    internal val _transitionMarker = MutableStateFlow<TransitionMarker?>(null)
    val transitionMarker: StateFlow<TransitionMarker?> = _transitionMarker.asStateFlow()

    internal fun updateTransitionMarker(marker: TransitionMarker?) =
        crossmixHost.updateTransitionMarker(marker)

    internal fun isCrossmixLogicallyBlocked(): Boolean =
        crossmixHost.isCrossmixLogicallyBlocked()

    fun testCrossmix() {
        if (::crossmixDirector.isInitialized) {
            crossmixDirector.testMix()
        }
    }
    internal var lyricsPreloadManager: LyricsPreloadManager? = null
    internal var streamPrefetcher: StreamPrefetcher? = null
    internal val placeholderLookahead by lazy { SpotifyPlaceholderLookahead(this) }
    internal lateinit var playerListeners: MusicServicePlayerListeners

    internal val secondaryCrossfadeListener: Player.Listener get() = playerListeners.secondaryCrossfadeListener

    internal fun isAppInForeground(): Boolean {
        val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val appProcesses = activityManager.runningAppProcesses ?: return false
        return appProcesses.any { processInfo ->
            processInfo.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND &&
                processInfo.processName == packageName
        }
    }

    internal fun promptLoginRecovery(
        mediaId: String,
        targetUrl: String,
    ) {
        playbackRecoveryEngine.promptLoginRecovery(mediaId, targetUrl)
    }

    lateinit var sleepTimer: AdvancedSleepTimer

    @Inject
    @PlayerCache
    lateinit var playerCache: Cache

    @Inject
    @DownloadCache
    lateinit var downloadCache: Cache

    internal val registeredCacheKeys: MutableSet<String> get() = playbackRecoveryEngine.registeredCacheKeys

    internal val automixCacheListener: Cache.Listener by lazy {
        playbackRecoveryEngine.createAutomixCacheListener(
            tag = PlaybackConstants.TAG,
            flacCacheKeyPrefix = FLAC_CACHE_KEY_PREFIX,
            onRetrySecondary = { mediaId ->
                if (crossfadeState.secondaryPreparationFailedMediaId == mediaId) {
                    crossfadeState.secondaryPreparationFailedMediaId = null
                    scope.launch { scheduleCrossfade() }
                }
            },
            isFullyCached = ::isFullyCached,
            onAnalyzeTrack = ::kickOffTrackAnalysis,
        )
    }

    var localPlayer: ExoPlayer get() = playerEngineHolder.localPlayer; internal set(value) { playerEngineHolder.localPlayer = value }
    var player: Player get() = playerEngineHolder.player; internal set(value) { playerEngineHolder.player = value }

    internal fun transferAudioEffects(to: ExoPlayer) {
        playerEngineHolder.transferAudioEffects(to, audioEffectPlayerListener)
    }
    internal lateinit var castPlaybackRepository: CastPlaybackRepository
    internal val mediaSession: MediaLibrarySession get() = serviceSessionHolder.mediaSession

    val eqCapabilities: MutableStateFlow<EqCapabilities?> get() = audioPolicyHolder.eqCapabilities
    val desiredEqSettings: MutableStateFlow<EqSettings> get() = audioPolicyHolder.desiredEqSettings
    internal val audioEffectPlayerListener: Player.Listener get() = playerListeners.audioEffectPlayerListener

    var scrobbleManager: re.muwmix.yuma.utils.ScrobbleManager? = null

    internal lateinit var widgetUpdater: MusicServiceWidgetUpdater

    val autoAddedMediaIds: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())

    internal var consecutivePlaybackErr: Int get() = playbackRecoveryEngine.consecutivePlaybackErrorCount; set(value) { playbackRecoveryEngine.consecutivePlaybackErr = value }

    val maxSafeGainFactor: Float get() = audioPolicyHolder.maxSafeGainFactor

    val togetherSessionState: MutableStateFlow<re.muwmix.yuma.together.TogetherSessionState> get() = configCollector.togetherSessionState

    internal fun isTogetherApplyingRemote(): Boolean = configCollector.isTogetherApplyingRemote()

    internal fun showTogetherParticipantNotification(participantName: String, joined: Boolean) =
        serviceSessionHolder.showTogetherParticipantNotification(this, participantName, joined)

    internal suspend fun getOrCreateTogetherClientId(): String = configCollector.getOrCreateTogetherClientId()

    internal val togetherCoordinator: ServiceTogetherCoordinator by lazy { createTogetherCoordinator() }

    internal suspend fun applyHostControl(action: re.muwmix.yuma.together.ControlAction) =
        togetherCoordinator.applyHostControl(action)

    internal suspend fun applyHostAddTrack(track: re.muwmix.yuma.together.TogetherTrack, mode: re.muwmix.yuma.together.AddTrackMode) =
        togetherCoordinator.applyHostAddTrack(track, mode)

    internal suspend fun buildTogetherRoomState(sessionId: String, hostId: String): re.muwmix.yuma.together.TogetherRoomState =
        togetherCoordinator.buildTogetherRoomState(sessionId, hostId)

    internal suspend fun applyRemoteRoomState(state: re.muwmix.yuma.together.TogetherRoomState, force: Boolean = false) =
        togetherCoordinator.applyRemoteRoomState(state, force)

    internal fun ensureStartedAsForeground() = serviceLifecycle.ensureStartedAsForeground()
    internal fun promoteToStartedService() = serviceLifecycle.promoteToStartedService()
    internal fun cancelIdleStop() = serviceLifecycle.cancelIdleStop()
    internal fun hasResumablePlaybackNotification(): Boolean = serviceLifecycle.hasResumablePlaybackNotification()
    internal fun scheduleStopIfIdle() = serviceLifecycle.scheduleStopIfIdle()

    override fun onCreate() {
        super.onCreate()
        SpotifyPlaceholders.isOnline = { isNetworkConnected.value }
        SpotifyPlaybackResolver.attachDatabase(database)
        val timingStartNanos = if (re.muwmix.yuma.BuildConfig.DEBUG) {
            val t = PlaybackTiming.nowNanos()
            PlaybackTiming.log("SERVICE_CREATE_START", startNanos = PlaybackTiming.processStartNanos.takeIf { it > 0L } ?: t)
            t
        } else 0L
        ProxyAuth.init()
        ensureScopesActive()

        try {
            MusicServiceNotification.createNotificationChannels(
                context = this,
                notificationManager = getSystemService(NotificationManager::class.java),
            )
        } catch (e: Exception) {
            reportException(e)
        }

        audioOutputs.onRouteChanged = ::applyOutputRoute
        audioOutputs.preferUsb = dataStore.get(PreferUsbDacKey, false)
        audioOutputs.passthrough = dataStore.get(UsbPassthroughKey, false)
        audioOutputs.resampler = dataStore.get(HiFiResamplerKey, false)
        audioOutputs.start()
        audioPass.start()

        initializePlaybackCore(timingStartNanos)
        initializePlaybackIntegrations()
        initializeMediaSessionAndConnectivity(::setMediaNotificationProvider)

        serviceLifecycle.onCreate()
        audioPassCoordinator.observeAudioPassSettings()
        audioSignalPathTracker.observe(scope, dataStore, currentFormat, audioPass, audioOutputs, audioLabStore, isMixing)
    }

    internal fun ensureScopesActive() {
        if (!scopeJob.isActive) scopeJob = Job()
        if (!scope.isActive) scope = CoroutineScope(Dispatchers.Main + scopeJob)
        if (!ioScope.isActive) ioScope = CoroutineScope(Dispatchers.IO + scopeJob)
        startDiscordSyncWorker()
    }

    internal fun cancelRestoredQueueHydration() {
        queuePersistenceStore.cancelRestoredQueueHydration()
        restoredQueueHydrationGeneration.incrementAndGet()
        restoredQueueBackfillJob?.cancel()
        restoredQueueBackfillJob = null
        isHydratingRestoredQueue = false
    }

    internal fun ensurePresenceManager() = ensurePresenceManagerInternal()

    internal fun calculateAudioNormalizationFactor(format: FormatEntity?, normalizeAudio: Boolean): Float =
        re.muwmix.yuma.playback.audio.calculateAudioNormalizationFactor(format, normalizeAudio)

    internal fun forceRevivePlayback(): Boolean = playbackRecoveryEngine.forceRevivePlayback()
    internal fun evictMediaConnectionPools() = playerEngineHolder.evictMediaConnectionPools()

    internal fun updateNotification() {
        serviceSessionHolder.updateNotification(
            context = this, player = player, mediaMetadata = currentMediaMetadata.value ?: player.currentMetadata,
            hasMetadata = currentMediaMetadata.value != null || player.currentMediaItem != null, isLiked = isCurrentSongLiked.value,
        )
    }

    fun refreshPlaybackNotification() {
        serviceSessionHolder.refreshPlaybackNotification(
            context = this, player = player, mediaMetadata = currentMediaMetadata.value ?: player.currentMetadata,
            hasMetadata = currentMediaMetadata.value != null || player.currentMediaItem != null, isLiked = isCurrentSongLiked.value,
            onUpdateNotification = ::onUpdateNotification,
        )
    }

    internal suspend fun recoverSong(mediaId: String, playbackData: YTPlayerUtils.PlaybackData? = null) =
        playbackRecoveryEngine.recoverSong(mediaId, playbackData)

    fun playQueue(queue: Queue, playWhenReady: Boolean = true) = playQueueInternal(queue, playWhenReady)
    fun startRadioSeamlessly() = startRadioSeamlesslyInternal()
    fun clearQueue() = clearQueueInternal()
    fun onInfiniteQueueDisabled() = onInfiniteQueueDisabledInternal()
    fun onInfiniteQueueEnabled() = onInfiniteQueueEnabledInternal()
    fun requestQueuePagination() {
        playerListeners.triggerPagination(isPlaybackEnded = false)
    }
    fun requestPreviousQueuePage(): Boolean = playerListeners.triggerBackwardPagination()
    fun hasPreviousQueuePage(): Boolean {
        val queue = currentQueue as? SpotifyQueue ?: return false
        return queue.hasPreviousPage() || playerListeners.hasPendingBackwardBatch()
    }
    fun stopAndClearPlayback(clearPersistentState: Boolean = false) = stopAndClearPlaybackInternal(clearPersistentState)
    fun playNext(items: List<MediaItem>) = playNextInternal(items)
    fun addToQueue(items: List<MediaItem>) = addToQueueInternal(items)
    fun playFromVoiceSearch(query: String) = playFromVoiceSearchInternal(query)
    internal fun toggleLibrary() = toggleLibraryInternal()
    fun toggleLike() = toggleLikeInternal()
    fun toggleDislike(songId: String) = toggleDislikeInternal(songId)
    fun setDislike(songId: String, disliked: Boolean) = setDislikeInternal(songId, disliked)
    fun markArtistAsAi(artistId: String?, artistName: String) = markArtistAsAiInternal(artistId, artistName)
    fun unmarkArtistAsAi(artistId: String?, artistName: String) = unmarkArtistAsAiInternal(artistId, artistName)
    fun toggleStartRadio() = toggleStartRadioInternal()

    internal fun decodeBandLevelsMb(raw: String?): List<Int> = audioPolicyHolder.decodeBandLevelsMb(raw)
    internal fun encodeBandLevelsMb(levelsMb: List<Int>): String = audioPolicyHolder.encodeBandLevelsMb(levelsMb)
    fun applyEqFlatPreset() = audioPolicyHolder.applyEqFlatPreset()
    fun applySystemEqPreset(presetIndex: Int) = audioPolicyHolder.applySystemEqPreset(presetIndex) { localPlayer.audioSessionId }

    internal fun isCurrentPlaybackItemLocal(currentMediaMetadata: MediaMetadata): Boolean =
        currentSong.value?.song?.isLocal == true || currentMediaMetadata.id.trim().isLocalMediaId() || player.currentMediaItem?.localConfiguration?.uri?.shouldBypassPlayerCache() == true

    internal fun onPlayerError(error: PlaybackException) = playbackRecoveryEngine.onPlayerError(error)

    internal suspend fun handlePresenceAndListenBrainz(
        mediaId: String?, mediaMetadata: MediaMetadata?, durationMs: Long, positionMs: Long, reason: String,
    ) = handlePresenceAndListenBrainzInternal(mediaId, mediaMetadata, durationMs, positionMs, reason)

    internal fun updateAudioOffload(enabled: Boolean) {
        val passEngaged = audioPass.engaged
        val transitionBlocked = crossfadeState.crossfadeEnabled || transitionMode == TransitionMode.CROSSMIX
        val skipSilenceEnabled = dataStore.get(SkipSilenceKey, false)
        val dspActive = isEqualizerServiceActive ||
            (if (::audioLabStore.isInitialized) audioLabStore.isAnyDspActive else false)
        playerEngineHolder.updateAudioOffload(
            enabled = enabled && !skipSilenceEnabled,
            crossfadeEnabled = transitionBlocked,
            passEngaged = passEngaged,
            dspActive = dspActive,
        )
    }

    internal fun updateWakeLock() = serviceLifecycle.updateWakeLock()

    internal fun createPrimaryLoadControl(): DefaultLoadControl = playerEngineHolder.createPrimaryLoadControl()

    internal fun createCrossfadeLoadControl(): DefaultLoadControl = playerEngineHolder.createCrossfadeLoadControl()

    internal fun createRenderersFactory(
        djFilter: DjFilterAudioProcessor,
        crossmixProcessor: CrossmixTransitionAudioProcessor? = null,
        streamInspector: StreamInspector? = null,
        varispeed: VarispeedEffectsAudioProcessor = VarispeedEffectsAudioProcessor(bypassLimiter = true),
        onEqualizerCreated: (CustomEqualizerAudioProcessor) -> Unit = {},
    ): androidx.media3.exoplayer.DefaultRenderersFactory =
        playerEngineHolder.createRenderersFactory(
            context = this,
            djFilter = djFilter,
            equalizerService = if (::equalizerService.isInitialized) equalizerService else null,
            audioFxService = if (::audioFxService.isInitialized) audioFxService else null,
            audioOutputs = audioOutputs,
            audioPass = audioPass,
            crossmixProcessor = crossmixProcessor,
            varispeed = varispeed,
            streamInspector = streamInspector,
            isEqualizerActive = { isEqualizerServiceActive },
            onEqualizerCreated = onEqualizerCreated,
        )

    internal fun djFilterFor(player: ExoPlayer?): DjFilterAudioProcessor? = playerEngineHolder.djFilterFor(player)

    internal fun resetDjFilters(vararg players: ExoPlayer?) {
        playerEngineHolder.resetDjFilters(*players)
    }

    internal fun handlePlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats,
    ) = PlaybackHistoryStore(this).handlePlaybackStatsReady(eventTime, playbackStats)

    internal fun currentPresenceSong(): Song? =
        resolvePresenceSong(
            dbSong = currentSong.value,
            mediaMetadata = player.currentMetadata,
            durationMs = player.duration,
        )

    internal fun createTransientSongFromMedia(media: MediaMetadata): Song =
        re.muwmix.yuma.playback.discord.createTransientSongFromMedia(media)

    override fun onDestroy() {
        if (::mediaLibrarySessionCallback.isInitialized) {
            mediaLibrarySessionCallback.downloadUtil.activePlayingMediaId = null
        }
        if (::crossmixDirector.isInitialized) {
            crossmixDirector.release()
        }
        audioOutputs.release()
        audioPass.release()
        serviceLifecycle.unregisterBecomingNoisyReceiver()
        SpotifyPlaceholders.isOnline = { true }
        sponsorBlockPlaybackController.detach()
        serviceLifecycle.onDestroy {
            super.onDestroy()
        }
    }

    override fun onBind(intent: Intent?): IBinder? =
        serviceLifecycle.onBind(intent, super.onBind(intent))

    override fun onUnbind(intent: Intent?): Boolean {
        serviceLifecycle.onUnbind(intent)
        return super.onUnbind(intent)
    }

    override fun onRebind(intent: Intent?) {
        serviceLifecycle.onRebind(intent)
        super.onRebind(intent)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!dataStore.get(StopMusicOnTaskClearKey, false)) {
            super.onTaskRemoved(rootIntent)
        }
        serviceLifecycle.onTaskRemoved(rootIntent)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession =
        serviceLifecycle.onGetSession(controllerInfo)

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int =
        serviceLifecycle.onStartCommand(intent, flags, startId) {
            super.onStartCommand(intent, flags, startId)
        }

    override fun onUpdateNotification(
        session: MediaSession,
        startInForegroundRequired: Boolean,
    ) {
        serviceLifecycle.onUpdateNotification(session, startInForegroundRequired) { keepInForeground ->
            try {
                super.onUpdateNotification(session, keepInForeground)
            } catch (e: IllegalStateException) {
                reportException(e)
            } catch (e: Exception) {
                reportException(e)
            }
        }
    }

    fun onAppForegrounded() = serverQueueSyncCoordinator.scheduleSyncIfIdle(reason = "foreground")

    // ── Widget Support ────────────────────────────────────────────────────────────

    fun updateWidget() = widgetUpdater.update()

    inner class MusicBinder : Binder() {
        val service: MusicService get() = this@MusicService
    }
}
