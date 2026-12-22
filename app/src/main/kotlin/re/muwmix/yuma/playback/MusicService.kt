/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:Suppress("DEPRECATION")

package re.muwmix.yuma.playback

import re.muwmix.yuma.playback.recovery.PlaybackRecoveryEngine
import re.muwmix.yuma.playback.recovery.PlaybackStreamRecoveryTracker
import re.muwmix.yuma.playback.resolvers.updateActualPlaybackSources
import re.muwmix.yuma.playback.together.ServiceTogetherCoordinator
import re.muwmix.yuma.playback.audio.*
import re.muwmix.yuma.playback.discord.*
import re.muwmix.yuma.playback.engine.*
import re.muwmix.yuma.playback.host.*
import re.muwmix.yuma.playback.listeners.*
import re.muwmix.yuma.playback.queue.*
import re.muwmix.yuma.playback.service.*
import re.muwmix.yuma.playback.session.*
import re.muwmix.yuma.playback.together.*

import android.app.ActivityManager
import android.app.NotificationManager
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.net.ConnectivityManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.getSystemService
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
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
import re.muwmix.yuma.audiodsp.AutomixPlan
import re.muwmix.yuma.audiodsp.CrossfadeConfig
import re.muwmix.yuma.audiodsp.CrossfadeTarget
import re.muwmix.yuma.audiodsp.DeckController
import re.muwmix.yuma.audiodsp.DjFilterAudioProcessor
import re.muwmix.yuma.cast.CastMediaItemResolver
import re.muwmix.yuma.cast.CastPlaybackRepository
import re.muwmix.yuma.cast.CastPlaybackRepositoryLocator
import re.muwmix.yuma.constants.AudioOffload
import re.muwmix.yuma.constants.AudioQuality
import re.muwmix.yuma.constants.HiFiResamplerKey
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.constants.PlayerStreamClient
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
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.lyrics.LyricsHelper
import re.muwmix.yuma.lyrics.LyricsPreloadManager
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.PersistPlayerState
import re.muwmix.yuma.models.PersistQueue
import re.muwmix.yuma.playback.audio.AudioOutputs
import re.muwmix.yuma.playback.audio.AudioSignalPathState
import re.muwmix.yuma.playback.audio.ServiceAudioPolicyHolder
import re.muwmix.yuma.playback.audio.StreamInspector
import re.muwmix.yuma.playback.audio.pass.AudioPass
import re.muwmix.yuma.playback.audio.pass.PassBlocker
import re.muwmix.yuma.playback.crossfade.isFullyCached
import re.muwmix.yuma.playback.crossfade.kickOffTrackAnalysis
import re.muwmix.yuma.playback.crossfade.registerCacheListenerForKey
import re.muwmix.yuma.playback.crossfade.unregisterAllCacheListeners
import re.muwmix.yuma.playback.crossmix.CrossmixDirector
import re.muwmix.yuma.playback.crossmix.CrossmixSettings
import re.muwmix.yuma.playback.crossmix.CrossmixTransitionAudioProcessor
import re.muwmix.yuma.playback.crossmix.MusicServiceCrossmixHost
import re.muwmix.yuma.playback.discord.DiscordHoldController
import re.muwmix.yuma.playback.discord.DiscordSyncOrchestrator
import re.muwmix.yuma.playback.engine.PlayerEngineHolder
import re.muwmix.yuma.playback.history.PlaybackHistoryStore
import re.muwmix.yuma.playback.host.ServiceConfigCollector
import re.muwmix.yuma.playback.queues.EmptyQueue
import re.muwmix.yuma.playback.queues.Queue
import re.muwmix.yuma.playback.queues.SpotifyQueue
import re.muwmix.yuma.playback.session.ServiceSessionHolder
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
import okhttp3.OkHttpClient

internal typealias PendingHistoryFinalization = re.muwmix.yuma.playback.history.PendingHistoryFinalization
internal typealias ImmediateHistoryResult = re.muwmix.yuma.playback.history.ImmediateHistoryResult

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class, UnstableApi::class)
@AndroidEntryPoint
class MusicService :
    MediaLibraryService(),
    MusicServiceLifecycle.Delegate {
    @Inject
    override lateinit var database: MusicDatabase

    @Inject
    override lateinit var lyricsHelper: LyricsHelper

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
            onReapplyEq = { applyEqSettings(desiredEqSettings.value) },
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
    override var currentPlaybackSource: PlaybackSource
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

    internal var audioManager: AudioManager get() = audioPolicyHolder.audioManager; set(v) { audioPolicyHolder.audioManager = v }
    internal var audioFocusRequest: AudioFocusRequest? get() = audioPolicyHolder.audioFocusRequest; set(v) { audioPolicyHolder.audioFocusRequest = v }
    internal var lastAudioFocusState: Int get() = audioPolicyHolder.lastAudioFocusState; set(v) { audioPolicyHolder.lastAudioFocusState = v }
    internal var wasPlayingBeforeAudioFocusLoss: Boolean get() = audioPolicyHolder.wasPlayingBeforeAudioFocusLoss; set(v) { audioPolicyHolder.wasPlayingBeforeAudioFocusLoss = v }
    override var pauseOnDeviceMuteEnabled: Boolean get() = audioPolicyHolder.pauseOnDeviceMuteEnabled; set(v) { audioPolicyHolder.pauseOnDeviceMuteEnabled = v }
    override var deviceMutePlaybackRecoveryVolumePercent: Int get() = audioPolicyHolder.deviceMutePlaybackRecoveryVolumePercent; set(v) { audioPolicyHolder.deviceMutePlaybackRecoveryVolumePercent = v }
    override var wasAutoPausedByDeviceMute: Boolean get() = audioPolicyHolder.wasAutoPausedByDeviceMute; set(v) { audioPolicyHolder.wasAutoPausedByDeviceMute = v }
    internal var muteRecoveryObserver: ContentObserver? get() = audioPolicyHolder.muteRecoveryObserver; set(v) { audioPolicyHolder.muteRecoveryObserver = v }
    internal var lastDeviceMutePlaybackNoticeAtElapsedMs: Long get() = audioPolicyHolder.lastDeviceMutePlaybackNoticeAtElapsedMs; set(v) { audioPolicyHolder.lastDeviceMutePlaybackNoticeAtElapsedMs = v }
    internal var hasAudioFocus: Boolean get() = audioPolicyHolder.hasAudioFocus; set(v) { audioPolicyHolder.hasAudioFocus = v }
    internal val autoStartOnBluetoothEnabled: Boolean get() = serviceLifecycle.autoStartOnBluetoothEnabled
    private var wakeLock: PowerManager.WakeLock? = null
    internal var audioRouteRecoveryJob: Job? get() = audioPolicyHolder.audioRouteRecoveryJob; set(v) { audioPolicyHolder.audioRouteRecoveryJob = v }
    internal var audiblePlaybackRecoveryJob: Job? get() = audioPolicyHolder.audiblePlaybackRecoveryJob; set(v) { audioPolicyHolder.audiblePlaybackRecoveryJob = v }
    internal var lastAudioOutputDeviceSignature: String? get() = audioPolicyHolder.lastAudioOutputDeviceSignature; set(v) { audioPolicyHolder.lastAudioOutputDeviceSignature = v }
    internal var lastAudioRouteRecoveryRealtimeMs: Long get() = audioPolicyHolder.lastAudioRouteRecoveryRealtimeMs; set(v) { audioPolicyHolder.lastAudioRouteRecoveryRealtimeMs = v }

    internal val serviceLifecycle: MusicServiceLifecycle by lazy {
        MusicServiceLifecycle(
            scope = scope,
            ioScope = ioScope,
            delegate = this,
        )
    }
    private val binder = MusicBinder()

    override lateinit var connectivityManager: ConnectivityManager
    override lateinit var connectivityObserver: NetworkConnectivityObserver
    override val isNetworkConnected = MutableStateFlow(false)
    val waitingForNetworkConnection: MutableStateFlow<Boolean> get() = playbackRecoveryEngine.waitingForNetworkConnection
    internal var networkStallRecoveryJob: Job? get() = playbackRecoveryEngine.networkStallRecoveryJob; set(value) { playbackRecoveryEngine.networkStallRecoveryJob = value }

    override val playbackRecoveryEngine: PlaybackRecoveryEngine by lazy {
        createPlaybackRecoveryEngine()
    }

    internal val audioQuality: AudioQuality get() = configCollector.audioQuality
    internal val preferredStreamClient: PlayerStreamClient get() = configCollector.preferredStreamClient
    internal val enableMemoryCache: Boolean get() = configCollector.enableMemoryCache
    internal val losslessUrlCache get() = playerEngineHolder.losslessUrlCache
    @Volatile override var isLowDataEnabled: Boolean = true
    internal val extractorPlaybackUrlCache get() = playerEngineHolder.extractorPlaybackUrlCache
    internal val remotePlaybackTrackingUrlCache get() = playerEngineHolder.remotePlaybackTrackingUrlCache
    internal val contentLengthCache get() = playerEngineHolder.contentLengthCache
    internal fun invalidatePlaybackUrlCache(mediaId: String) = playerEngineHolder.invalidatePlaybackUrlCache(mediaId)
    internal fun invalidateLosslessUrlCache(mediaId: String) = playerEngineHolder.invalidateLosslessUrlCache(mediaId)
    internal val streamingExtractionManager get() = playerEngineHolder.streamingExtractionManager
    internal val mediaOkHttpClient: OkHttpClient get() = playerEngineHolder.mediaOkHttpClient
    internal val extractorMediaOkHttpClient: OkHttpClient get() = playerEngineHolder.extractorMediaOkHttpClient

    internal var currentQueue: Queue = EmptyQueue
    var queueTitle: String? = null
    var queueOriginRoute: String? = null
    @Volatile
    internal var isInitializingQueue = false

    @Volatile
    override var isRestoringPersistentState = false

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

    override val currentMediaMetadata: MutableStateFlow<re.muwmix.yuma.models.MediaMetadata?> get() = configCollector.currentMediaMetadata
    override val queueRestoreCompleted = MutableStateFlow(false)
    val infiniteQueueLoading = MutableStateFlow(false)
    val previousQueueLoading = MutableStateFlow(false)
    internal var infiniteQueueJob: Job? = null
    internal var listenBrainzJob: Job? = null
    override val playerInitialized = MutableStateFlow(false)
    override val currentSong: StateFlow<Song?> get() = configCollector.currentSong
    override val isCurrentSongLiked: StateFlow<Boolean> get() = configCollector.isCurrentSongLiked
    override val currentFormat: kotlinx.coroutines.flow.Flow<FormatEntity?> get() = configCollector.currentFormat

    override val normalizeFactor: MutableStateFlow<Float> get() = audioPolicyHolder.normalizeFactor
    internal val audioNormalizationFactorCache: ConcurrentHashMap<String, Float> get() = audioPolicyHolder.audioNormalizationFactorCache
    override var audioNormalizationEnabled: Boolean get() = audioPolicyHolder.audioNormalizationEnabled; set(v) { audioPolicyHolder.audioNormalizationEnabled = v }
    override var playerVolume: MutableStateFlow<Float> get() = audioPolicyHolder.playerVolume; set(v) { audioPolicyHolder.playerVolume = v }
    override val audioFocusVolumeFactor: MutableStateFlow<Float> get() = audioPolicyHolder.audioFocusVolumeFactor
    internal var effectiveVolumeRampJob: Job? get() = audioPolicyHolder.effectiveVolumeRampJob; set(v) { audioPolicyHolder.effectiveVolumeRampJob = v }
    override var crossfadeEnabled = false
    override var automixEnabled = false
    override var automixTransitionPreset = "auto"
    internal var activeAutomixPlan: AutomixPlan? = null
    override var crossfadeDurationMs = 0L
    override var crossfadeGapless = false
    internal var crossfadeTriggerJob: Job? = null
    internal var upcomingAnalysisDebounceJob: Job? = null
    internal var activeCrossfadeScheduledKey: Pair<String, CrossfadeTarget>? = null
    internal var crossfadeJob: Job? = null
    internal var controller: DeckController get() = playerEngineHolder.controller; set(v) { playerEngineHolder.controller = v }
    val isControllerInitialized: Boolean get() = playerEngineHolder.isControllerInitialized
    val activeDeck: AudioDeck get() = playerEngineHolder.activeDeck
    val transitionDeck: AudioDeck? get() = playerEngineHolder.transitionDeck
    override var crossfadeConfig: CrossfadeConfig = CrossfadeConfig()

    override val secondaryCrossfadePlayer: ExoPlayer? get() = playerEngineHolder.secondaryCrossfadePlayer
    internal var secondaryCrossfadeTarget: CrossfadeTarget? get() = playerEngineHolder.secondaryCrossfadeTarget; set(v) { playerEngineHolder.secondaryCrossfadeTarget = v }

    internal var secondaryPreparationFailedMediaId: String? = null
    internal var hasPreparedSecondaryPlayer: Boolean = false
    private val isCrossfadingFlow = MutableStateFlow(false)
    internal var isCrossfading = false
        set(value) {
            field = value
            isCrossfadingFlow.value = value
        }
    internal var crossfadeHandoffInProgress = false
    internal var crossfadeBaseVolume = 1f
    internal var crossfadeIncomingBaseVolume = 1f
    internal var crossfadeProgress = 0f
    internal var crossfadePlaybackRequested = false
    internal val djFilterByPlayer: ConcurrentHashMap<ExoPlayer, DjFilterAudioProcessor> get() = playerEngineHolder.djFilterByPlayer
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

    override fun isAppInForeground(): Boolean {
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
    override lateinit var downloadCache: Cache

    internal val registeredCacheKeys: MutableSet<String> get() = playbackRecoveryEngine.registeredCacheKeys

    internal val automixCacheListener: Cache.Listener by lazy {
        playbackRecoveryEngine.createAutomixCacheListener(
            tag = PlaybackConstants.TAG,
            flacCacheKeyPrefix = FLAC_CACHE_KEY_PREFIX,
            onRetrySecondary = { mediaId ->
                if (secondaryPreparationFailedMediaId == mediaId) {
                    secondaryPreparationFailedMediaId = null
                    scope.launch { scheduleCrossfade() }
                }
            },
            isFullyCached = ::isFullyCached,
            onAnalyzeTrack = ::kickOffTrackAnalysis,
        )
    }

    override var localPlayer: ExoPlayer get() = playerEngineHolder.localPlayer; internal set(value) { playerEngineHolder.localPlayer = value }
    override var player: Player get() = playerEngineHolder.player; internal set(value) { playerEngineHolder.player = value }

    internal fun transferAudioEffects(to: ExoPlayer) {
        playerEngineHolder.transferAudioEffects(to, audioEffectPlayerListener)
    }
    internal lateinit var castPlaybackRepository: CastPlaybackRepository
    internal val mediaSession: MediaLibrarySession get() = serviceSessionHolder.mediaSession

    internal var isAudioEffectSessionOpened: Boolean get() = audioPolicyHolder.isAudioEffectSessionOpened; set(v) { audioPolicyHolder.isAudioEffectSessionOpened = v }
    internal var openedAudioSessionId: Int? get() = audioPolicyHolder.openedAudioSessionId; set(v) { audioPolicyHolder.openedAudioSessionId = v }
    val eqCapabilities: MutableStateFlow<EqCapabilities?> get() = audioPolicyHolder.eqCapabilities
    override val desiredEqSettings: MutableStateFlow<EqSettings> get() = audioPolicyHolder.desiredEqSettings
    internal var audioEffectsSessionId: Int? get() = audioPolicyHolder.audioEffectsSessionId; set(v) { audioPolicyHolder.audioEffectsSessionId = v }
    internal var audioEffectsInitializationJob: Job? get() = audioPolicyHolder.audioEffectsInitializationJob; set(v) { audioPolicyHolder.audioEffectsInitializationJob = v }
    internal var equalizer: Equalizer? get() = audioPolicyHolder.equalizer; set(v) { audioPolicyHolder.equalizer = v }
    internal var bassBoost: BassBoost? get() = audioPolicyHolder.bassBoost; set(v) { audioPolicyHolder.bassBoost = v }
    internal var virtualizer: Virtualizer? get() = audioPolicyHolder.virtualizer; set(v) { audioPolicyHolder.virtualizer = v }
    internal var loudnessEnhancer: LoudnessEnhancer? get() = audioPolicyHolder.loudnessEnhancer; set(v) { audioPolicyHolder.loudnessEnhancer = v }
    internal val audioEffectPlayerListener: Player.Listener get() = playerListeners.audioEffectPlayerListener

    override var scrobbleManager: re.muwmix.yuma.utils.ScrobbleManager? = null

    internal lateinit var widgetUpdater: MusicServiceWidgetUpdater

    val autoAddedMediaIds: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())

    internal var consecutivePlaybackErr: Int get() = playbackRecoveryEngine.consecutivePlaybackErrorCount; set(value) { playbackRecoveryEngine.consecutivePlaybackErr = value }

    val maxSafeGainFactor: Float get() = audioPolicyHolder.maxSafeGainFactor

    override val togetherSessionState: MutableStateFlow<re.muwmix.yuma.together.TogetherSessionState> get() = configCollector.togetherSessionState
    internal var togetherServer: re.muwmix.yuma.together.TogetherServer? get() = configCollector.togetherServer; set(v) { configCollector.togetherServer = v }
    internal var togetherOnlineHost: re.muwmix.yuma.together.TogetherOnlineHost? get() = configCollector.togetherOnlineHost; set(v) { configCollector.togetherOnlineHost = v }
    internal var togetherClient: re.muwmix.yuma.together.TogetherClient? get() = configCollector.togetherClient; set(v) { configCollector.togetherClient = v }
    internal var togetherBroadcastJob: Job? get() = configCollector.togetherBroadcastJob; set(v) { configCollector.togetherBroadcastJob = v }
    internal var togetherOnlineConnectJob: Job? get() = configCollector.togetherOnlineConnectJob; set(v) { configCollector.togetherOnlineConnectJob = v }
    internal var togetherClientEventsJob: Job? get() = configCollector.togetherClientEventsJob; set(v) { configCollector.togetherClientEventsJob = v }
    internal var togetherHeartbeatJob: Job? get() = configCollector.togetherHeartbeatJob; set(v) { configCollector.togetherHeartbeatJob = v }
    internal var togetherClock: re.muwmix.yuma.together.TogetherClock? get() = configCollector.togetherClock; set(v) { configCollector.togetherClock = v }
    internal var togetherSelfParticipantId: String? get() = configCollector.togetherSelfParticipantId; set(v) { configCollector.togetherSelfParticipantId = v }
    internal var togetherAuthorityParticipantId: String? get() = configCollector.togetherAuthorityParticipantId; set(v) { configCollector.togetherAuthorityParticipantId = v }
    internal var togetherLastAppliedQueueHash: String? get() = configCollector.togetherLastAppliedQueueHash; set(v) { configCollector.togetherLastAppliedQueueHash = v }
    internal var togetherIsOnlineSession: Boolean get() = configCollector.togetherIsOnlineSession; set(v) { configCollector.togetherIsOnlineSession = v }
    internal var togetherApplyingRemote: Boolean get() = configCollector.togetherApplyingRemote; set(v) { configCollector.togetherApplyingRemote = v }
    internal var togetherSuppressEchoUntilElapsedMs: Long get() = configCollector.togetherSuppressEchoUntilElapsedMs; set(v) { configCollector.togetherSuppressEchoUntilElapsedMs = v }
    internal var togetherLastAppliedRoomStateSentAtElapsedMs: Long get() = configCollector.togetherLastAppliedRoomStateSentAtElapsedMs; set(v) { configCollector.togetherLastAppliedRoomStateSentAtElapsedMs = v }
    internal var togetherLastRemoteAppliedPlayWhenReady: Boolean? get() = configCollector.togetherLastRemoteAppliedPlayWhenReady; set(v) { configCollector.togetherLastRemoteAppliedPlayWhenReady = v }
    internal var togetherLastRemoteAppliedIndex: Int get() = configCollector.togetherLastRemoteAppliedIndex; set(v) { configCollector.togetherLastRemoteAppliedIndex = v }
    internal var togetherLastSentControlAtElapsedMs: Long get() = configCollector.togetherLastSentControlAtElapsedMs; set(v) { configCollector.togetherLastSentControlAtElapsedMs = v }
    internal var togetherLastSentControlAction: re.muwmix.yuma.together.ControlAction? get() = configCollector.togetherLastSentControlAction; set(v) { configCollector.togetherLastSentControlAction = v }

    internal fun isTogetherApplyingRemote(): Boolean = configCollector.isTogetherApplyingRemote()
    internal val togetherHostId: String get() = configCollector.togetherHostId

    internal fun showTogetherParticipantNotification(participantName: String, joined: Boolean) =
        serviceSessionHolder.showTogetherParticipantNotification(this, participantName, joined)

    internal suspend fun getOrCreateTogetherClientId(): String = configCollector.getOrCreateTogetherClientId()

    internal val togetherCoordinator: ServiceTogetherCoordinator by lazy {
        ServiceTogetherCoordinator(
            configCollector = configCollector,
            playerProvider = { player },
            delegate = object : ServiceTogetherCoordinator.Delegate {
                override fun getString(resId: Int): String = this@MusicService.getString(resId)
                override fun showTogetherNotice(message: String, key: String?) = this@MusicService.showTogetherNotice(message, key)
                override fun playNext(items: List<MediaItem>) = this@MusicService.playNext(items)
                override fun addToQueue(items: List<MediaItem>) = this@MusicService.addToQueue(items)
                override var suppressAutoPlayback: Boolean
                    get() = this@MusicService.suppressAutoPlayback
                    set(value) { this@MusicService.suppressAutoPlayback = value }
                override var currentQueue: Queue
                    get() = this@MusicService.currentQueue
                    set(value) { this@MusicService.currentQueue = value }
                override var queueTitle: String?
                    get() = this@MusicService.queueTitle
                    set(value) { this@MusicService.queueTitle = value }
                override fun getPendingGuestControl(): TogetherPendingGuestControl? = togetherPendingGuestControl
                override fun clearPendingGuestControl() { togetherPendingGuestControl = null }
            },
        )
    }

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

        val localInspector = createDeckStreamInspector()
        playerListeners = createMusicServicePlayerListeners()
        val localDjFilter =
            playerEngineHolder.initializeLocalPlayer(
                context = this,
                mediaSourceFactory = createMediaSourceFactory(),
                renderersFactoryProvider = { djFilter, crossmixProcessor ->
                    createRenderersFactory(djFilter, crossmixProcessor, localInspector)
                },
                loadControl = createPrimaryLoadControl(),
                audioAttributes = playbackAudioAttributes(),
                analyticsListener = PlaybackStatsListener(false, playerListeners),
                audioEffectPlayerListener = playerListeners.audioEffectPlayerListener,
            )
        registerStreamInspector(localPlayer, localInspector)
        if (re.muwmix.yuma.BuildConfig.DEBUG) {
            PlaybackTiming.log("PLAYER_CREATED", startNanos = timingStartNanos)
        }
        castPlaybackRepository = CastPlaybackRepositoryLocator.get(this)
        val basePlayer =
            castPlaybackRepository
                .createPlayer(
                    context = this,
                    localPlayer = localPlayer,
                    mediaItemResolver = CastMediaItemResolver(::resolveMediaItemForCast),
                )
        player =
            playerEngineHolder
                .attachDeckController(
                    service = this,
                    basePlayer = basePlayer,
                    localDjFilter = localDjFilter,
                ).apply {
                    addListener(playerListeners)
                    sleepTimer = AdvancedSleepTimer(scope, this)
                    addListener(sleepTimer)
                    addListener(
                        crossmixHost.createPlayerListener(
                            onActiveMediaIdChanged = { mediaId ->
                                if (::mediaLibrarySessionCallback.isInitialized) {
                                    mediaLibrarySessionCallback.downloadUtil.activePlayingMediaId = mediaId
                                }
                            },
                        ),
                    )
                }
        playerInitialized.value = true
        crossmixDirector = CrossmixDirector(scope = scope, host = crossmixHost)
        crossmixHost.observeTransitionSettings()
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
                isCrossfading || crossfadeHandoffInProgress || (isControllerInitialized && controller.transitionDeck != null)
            },
        )

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            audioManager.setAllowedCapturePolicy(android.media.AudioAttributes.ALLOW_CAPTURE_BY_ALL)
        }
        wakeLock =
            (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ArchiveTune:Playback")
                .also { it.setReferenceCounted(false) }
        setupAudioFocusRequest()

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
        setMediaNotificationProvider(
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
                updateAudioOffload(offloadEnabled && !skipSilenceEnabled)
                applyEqSettings(desiredEqSettings.value)
            }
        }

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

    override fun cancelRestoredQueueHydration() {
        queuePersistenceStore.cancelRestoredQueueHydration()
        restoredQueueHydrationGeneration.incrementAndGet()
        restoredQueueBackfillJob?.cancel()
        restoredQueueBackfillJob = null
        isHydratingRestoredQueue = false
    }

    override fun ensurePresenceManager() = ensurePresenceManagerInternal()

    internal fun calculateAudioNormalizationFactor(format: FormatEntity?, normalizeAudio: Boolean): Float =
        re.muwmix.yuma.playback.audio.calculateAudioNormalizationFactor(format, normalizeAudio)

    override fun resolveAudioNormalizationFactor(mediaId: String?, format: FormatEntity?, normalizeAudio: Boolean): Float =
        re.muwmix.yuma.playback.audio.resolveAudioNormalizationFactor(mediaId, format, normalizeAudio)

    override fun hasBluetoothConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    override fun registerBluetoothReceiver(receiver: BroadcastReceiver) {
        val filter = IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(receiver, filter, RECEIVER_EXPORTED) else registerReceiver(receiver, filter)
    }

    override fun unregisterBluetoothReceiver(receiver: BroadcastReceiver) { runCatching { unregisterReceiver(receiver) } }

    override fun registerBecomingNoisyReceiver(receiver: BroadcastReceiver) {
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun unregisterBecomingNoisyReceiver(receiver: BroadcastReceiver) { runCatching { unregisterReceiver(receiver) } }

    internal fun forceRevivePlayback(): Boolean = playbackRecoveryEngine.forceRevivePlayback()
    internal fun evictMediaConnectionPools() = playerEngineHolder.evictMediaConnectionPools()

    override fun updateNotification() {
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

    override fun updateAudioOffload(enabled: Boolean) {
        val passEngaged = audioPass.engaged
        playerEngineHolder.updateAudioOffload(enabled, crossfadeEnabled, passEngaged, isEqualizerServiceActive)
    }

    internal fun updateWakeLock() = serviceLifecycle.updateWakeLock()

    override fun acquireWakeLock() {
        runCatching { wakeLock?.acquire() }
    }

    override fun releaseWakeLock() {
        runCatching { wakeLock?.release() }
    }

    override fun isWakeLockHeld(): Boolean = wakeLock?.isHeld == true

    internal fun createPrimaryLoadControl(): DefaultLoadControl = playerEngineHolder.createPrimaryLoadControl()

    internal fun createCrossfadeLoadControl(): DefaultLoadControl = playerEngineHolder.createCrossfadeLoadControl()

    internal fun createRenderersFactory(
        djFilter: DjFilterAudioProcessor,
        crossmixProcessor: CrossmixTransitionAudioProcessor? = null,
        streamInspector: StreamInspector? = null,
    ): androidx.media3.exoplayer.DefaultRenderersFactory =
        playerEngineHolder.createRenderersFactory(
            context = this,
            djFilter = djFilter,
            equalizerService = if (::equalizerService.isInitialized) equalizerService else null,
            audioFxService = if (::audioFxService.isInitialized) audioFxService else null,
            audioOutputs = audioOutputs,
            audioPass = audioPass,
            crossmixProcessor = crossmixProcessor,
            streamInspector = streamInspector,
            isEqualizerActive = { isEqualizerServiceActive },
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

    override fun onBind(intent: Intent?): android.os.IBinder? =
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

    override val dataStore: DataStore<Preferences> get() = (this as Context).dataStore

    override val serviceBinder: IBinder get() = binder

    override val mediaLibrarySession: MediaLibrarySession get() = mediaSession

    override fun computeEffectivePlayerVolume(volume: Float, factor: Float, focus: Float): Float = this.calculateEffectivePlayerVolume(volume, factor, focus)
    override fun applyEffectiveVolume(volume: Float) = this.updateEffectiveVolume(volume)
    override fun updateCurrentMediaMetadata(metadata: MediaMetadata?) { currentMediaMetadata.value = metadata }
    override fun dispatchDiscordSync(reason: String, force: Boolean) = this.requestDiscordSync(reason = reason, force = force)
    override fun handleMediaNotificationDismissedWhilePausedInBackground() {
        pausedPresenceGate = PausedPresenceGate.HiddenByNotificationDismiss
        requestDiscordSync(reason = "notification_dismissed_while_paused_background", force = true)
    }

    override fun initLyricsPreloadManager() {
        lyricsPreloadManager = LyricsPreloadManager(context = this, database = database, networkConnectivity = connectivityObserver, lyricsHelper = lyricsHelper)
    }

    override fun parseEqSettings(prefs: Preferences): EqSettings = this.readEqSettingsFromPrefs(prefs)
    override fun applyEqSettings(settings: EqSettings) = this.applyEqSettingsToEffects(settings)
    override fun onDeviceMuteChanged() = this.handleDeviceMuteStateChanged(playbackRequestedWhileMuted = false)
    override fun removeMuteRecoveryObserver() = this.unregisterMuteRecoveryObserver()
    override fun schedulePlayerCrossfade() = this.scheduleCrossfade()
    override fun cancelPlayerCrossfade(resetVolume: Boolean, resetPauseAtEnd: Boolean) = this.cancelCrossfade(resetVolume = resetVolume, resetPauseAtEnd = resetPauseAtEnd)
    override fun registerCacheListener(key: String) = this.registerCacheListenerForKey(key)
    override suspend fun performTrimPlayerCache(limitBytes: Long) = playbackRecoveryEngine.trimPlayerCacheToBytes(limitBytes)
    override fun createScrobbleManager(minSongDuration: Int, scrobbleDelayPercent: Float, scrobbleDelaySeconds: Int): re.muwmix.yuma.utils.ScrobbleManager =
        re.muwmix.yuma.utils.ScrobbleManager(ioScope, minSongDuration = minSongDuration, scrobbleDelayPercent = scrobbleDelayPercent, scrobbleDelaySeconds = scrobbleDelaySeconds)

    override suspend fun restorePersistentState() {
        val persistedQueue = readPersistentObject<PersistQueue>(QueuePersistenceStore.PERSISTENT_QUEUE_FILE)
        val persistedPlayerState = readPersistentObject<PersistPlayerState>(QueuePersistenceStore.PERSISTENT_PLAYER_STATE_FILE)
        if (persistedQueue != null || persistedPlayerState != null) isRestoringPersistentState = true
        var restoredQueue = false
        try {
            persistedQueue?.let { queue -> restorePersistentQueue(queue); restoredQueue = true }
            persistedPlayerState?.let { playerState -> restorePersistentPlayerState(playerState, restoredQueue) }
        } finally {
            isRestoringPersistentState = false
        }
    }

    override fun clearQueuePersistenceFiles() = this.clearPersistedQueueFiles()
    override fun triggerServerQueueSyncOnStartup() = serverQueueSyncCoordinator.scheduleSyncIfIdle(reason = "startup", forceCheck = true)
    fun onAppForegrounded() = serverQueueSyncCoordinator.scheduleSyncIfIdle(reason = "foreground")
    override suspend fun saveQueueToStorage() = this.saveQueueToDisk(immediate = true)
    override fun captureQueueSaveAction(): (suspend () -> Unit)? = queuePersistenceStore.captureSaveAction()
    override fun startForegroundPlaybackService(): Boolean = serviceSessionHolder.startForegroundPlaybackService(this)
    override fun stopForegroundService() = serviceSessionHolder.stopForegroundService(this)
    override fun stopSelfService() = stopSelf()
    override fun pauseAllPlayersAndStopSelfService() = pauseAllPlayersAndStopSelf()
    override fun startSelfService() { runCatching { startService(Intent(this, MusicService::class.java)) }.onFailure { reportException(it) } }
    override fun registerAudioDeviceCallback() = audioPolicyHolder.registerAudioDeviceCallback(mainLooper, currentAudioOutputDeviceSignature())
    override fun unregisterAudioDeviceCallback() = audioPolicyHolder.unregisterAudioDeviceCallback()
    override fun cancelStreamPrefetch() = this.cancelPrefetch()
    override fun setDiscordServiceStopping(stopping: Boolean) { discordServiceStopping = stopping }
    override fun cancelEffectiveVolumeRamp() = audioPolicyHolder.cancelEffectiveVolumeRamp()
    override fun cancelAudioRouteRecovery() = audioPolicyHolder.cancelAudioRouteRecovery()
    override suspend fun stopTogether() = stopTogetherInternal()
    override fun abandonPlaybackAudioFocus() = this.abandonAudioFocus()
    override fun releaseServiceAudioEffects() = this.releaseAudioEffects()
    override fun releaseReserveAndTransitionDecks() = playerEngineHolder.releaseReserveAndTransitionDecks()
    override fun removeDjFilterFromLocalPlayer() = playerEngineHolder.removeDjFilterFromLocalPlayer()
    override fun removePlayerListeners() {
        localPlayer.removeListener(playerListeners.audioEffectPlayerListener)
        player.removeListener(playerListeners)
        player.removeListener(sleepTimer)
    }

    override fun releasePlayer() = playerEngineHolder.releasePlayer()
    override fun releaseAllCacheListeners() = this.unregisterAllCacheListeners()
    override fun cancelScopeJob() = scopeJob.cancel()
    override fun isTogetherHostSessionActive(): Boolean = configCollector.isTogetherHostSessionActive()
    override fun isTogetherSessionIdle(): Boolean = configCollector.isTogetherSessionIdle()
    override fun resetTogetherSessionState() = configCollector.resetTogetherSessionState()
    override fun isTogetherGuestSessionActive(): Boolean = this.isTogetherGuestSession()
    override fun stopAndClearPlaybackSession(clearPersistentState: Boolean) = this.stopAndClearPlayback(clearPersistentState)

    // ── Widget Support ────────────────────────────────────────────────────────────

    fun updateWidget() = widgetUpdater.update()

    inner class MusicBinder : Binder() {
        val service: MusicService get() = this@MusicService
    }
}
