/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:Suppress("DEPRECATION")

package re.muwmix.yuma.playback

import re.muwmix.yuma.utils.isLowDataModeActive

import re.muwmix.yuma.audiodsp.CustomEqualizerAudioProcessor
import re.muwmix.yuma.audiodsp.EightDAudioProcessor
import re.muwmix.yuma.audiodsp.LoudnessAudioProcessor
import re.muwmix.yuma.audiodsp.ReverbAudioProcessor
import re.muwmix.yuma.audiodsp.SpatialAudioProcessor
import re.muwmix.yuma.audiodsp.StageAudioProcessor
import re.muwmix.yuma.playback.engine.ExoDeck
import re.muwmix.yuma.playback.engine.ExoDeckController
import re.muwmix.yuma.playback.engine.SafeTrackSelectionFactory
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
import androidx.datastore.preferences.core.edit
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import re.muwmix.yuma.audiodsp.AudioDeck
import re.muwmix.yuma.audiodsp.AutomixPlan
import re.muwmix.yuma.audiodsp.CrossfadeConfig
import re.muwmix.yuma.audiodsp.CrossfadeTarget
import re.muwmix.yuma.audiodsp.DeckController
import re.muwmix.yuma.audiodsp.DjFilterAudioProcessor
import re.muwmix.yuma.audiodsp.DualForwardingPlayer
import re.muwmix.yuma.cast.CastMediaItemResolver
import re.muwmix.yuma.cast.CastPlaybackRepository
import re.muwmix.yuma.cast.CastPlaybackRepositoryLocator
import re.muwmix.yuma.cast.CastScreenState
import re.muwmix.yuma.constants.AudioOffload
import re.muwmix.yuma.constants.AudioPassFixedVolumeKey
import re.muwmix.yuma.constants.AudioPassMode
import re.muwmix.yuma.constants.AudioPassModeKey
import re.muwmix.yuma.constants.AudioPassRestoreKey
import re.muwmix.yuma.constants.AudioQuality
import re.muwmix.yuma.constants.CrossmixAlwaysMixKey
import re.muwmix.yuma.constants.CrossmixLength
import re.muwmix.yuma.constants.CrossmixLengthKey
import re.muwmix.yuma.constants.CrossmixStuntsKey
import re.muwmix.yuma.constants.CrossmixStyleAuto
import re.muwmix.yuma.constants.CrossmixStyleKey
import re.muwmix.yuma.constants.CrossmixTempoKey
import re.muwmix.yuma.constants.CrossmixTempoMatch
import re.muwmix.yuma.constants.HiFiResamplerKey
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.constants.PlayerStreamClient
import re.muwmix.yuma.constants.PreferUsbDacKey
import re.muwmix.yuma.constants.SkipSilenceKey
import re.muwmix.yuma.constants.TransitionMode
import re.muwmix.yuma.constants.TransitionModeKey
import re.muwmix.yuma.constants.UsbPassthroughKey
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.FormatEntity
import re.muwmix.yuma.db.entities.LyricsEntity
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.di.DownloadCache
import re.muwmix.yuma.di.PlayerCache
import re.muwmix.yuma.extensions.collect
import re.muwmix.yuma.extensions.currentMetadata
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.extensions.setOffloadEnabled
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.lyrics.LyricsHelper
import re.muwmix.yuma.lyrics.LyricsPreloadManager
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.PersistPlayerState
import re.muwmix.yuma.models.PersistQueue
import androidx.media3.common.Format
import re.muwmix.yuma.constants.AudioNormalizationKey
import re.muwmix.yuma.db.entities.codecLabel
import re.muwmix.yuma.playback.audio.AudioOutputs
import re.muwmix.yuma.playback.audio.AudioSignalPathState
import re.muwmix.yuma.playback.audio.ServiceAudioPolicyHolder
import re.muwmix.yuma.playback.audio.SincResampler
import re.muwmix.yuma.playback.audio.StreamInspector
import re.muwmix.yuma.playback.audio.pass.AudioPass
import re.muwmix.yuma.playback.audio.pass.LabSound
import re.muwmix.yuma.playback.audio.pass.PassBlocker
import re.muwmix.yuma.playback.audio.pass.PassBlockersBefore
import re.muwmix.yuma.playback.audio.pass.clearPassBlockers
import re.muwmix.yuma.playback.audio.pass.passBlockersOf
import re.muwmix.yuma.playback.audio.pass.restorePassBlockers
import re.muwmix.yuma.playback.crossfade.isFullyCached
import re.muwmix.yuma.playback.crossfade.kickOffTrackAnalysis
import re.muwmix.yuma.playback.crossfade.kickOffUpcomingTrackAnalysis
import re.muwmix.yuma.playback.crossfade.registerCacheListenerForKey
import re.muwmix.yuma.playback.crossfade.unregisterAllCacheListeners
import re.muwmix.yuma.playback.crossmix.CrossmixDirector
import re.muwmix.yuma.playback.crossmix.CrossmixSettings
import re.muwmix.yuma.playback.crossmix.CrossmixStyle
import re.muwmix.yuma.playback.crossmix.CrossmixTransitionAudioProcessor
import re.muwmix.yuma.playback.discord.DiscordHoldController
import re.muwmix.yuma.playback.discord.DiscordSyncOrchestrator
import re.muwmix.yuma.playback.engine.PlayerEngineHolder
import re.muwmix.yuma.playback.history.PlaybackHistoryStore
import re.muwmix.yuma.playback.host.ServiceConfigCollector
import re.muwmix.yuma.playback.queues.EmptyQueue
import re.muwmix.yuma.playback.queues.Queue
import re.muwmix.yuma.playback.queues.SpotifyQueue
import re.muwmix.yuma.playback.session.ServiceSessionHolder
import re.muwmix.yuma.playback.smart.TrackAnalyzer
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
    internal lateinit var losslessStreamResolver: re.muwmix.yuma.playback.resolvers.LosslessStreamResolver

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

    private val _passBlockers = MutableStateFlow<Set<PassBlocker>>(emptySet())
    val passBlockers: StateFlow<Set<PassBlocker>> = _passBlockers.asStateFlow()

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

    fun clearPassBlockers() {
        val lab = audioLabStore
        val volume = playerVolume.value
        scope.launch {
            dataStore.edit { prefs ->
                prefs[AudioPassRestoreKey] = passJson.encodeToString(PassBlockersBefore.of(prefs, lab, volume))
                prefs.clearPassBlockers()
            }
        }
        audioLabStore.clearPassBlockers()
        playerVolume.value = 1f
    }

    fun restorePassBlockers() {
        scope.launch {
            var before: PassBlockersBefore? = null
            dataStore.edit { prefs ->
                before = prefs[AudioPassRestoreKey]?.let { runCatching { passJson.decodeFromString<PassBlockersBefore>(it) }.getOrNull() }
                before?.let(prefs::restorePassBlockers)
                prefs.remove(AudioPassRestoreKey)
            }
            before?.let {
                audioLabStore.restorePassBlockers(it)
                playerVolume.value = it.playerVolume
            }
        }
    }

    val canRestorePassBlockers: Flow<Boolean> by lazy {
        dataStore.data.map { it[AudioPassRestoreKey] != null }.distinctUntilChanged()
    }

    internal val currentPlaybackSourceFlow = MutableStateFlow(PlaybackSource.YT_MUSIC)
    override var currentPlaybackSource: PlaybackSource
        get() = currentPlaybackSourceFlow.value
        set(value) { currentPlaybackSourceFlow.value = value }

    internal val actualPlaybackSources = MutableStateFlow<Map<String, PlaybackSource>>(emptyMap())
    internal val videoModeController: re.muwmix.yuma.playback.video.YumaVideoModeController by lazy {
        re.muwmix.yuma.playback.video.YumaVideoModeController(
            scope = scope,
            currentQualityProvider = {
                dataStore.get(
                    re.muwmix.yuma.constants.VideoQualityKey,
                    re.muwmix.yuma.constants.VideoQuality.AUTO.name,
                ).let { raw ->
                    re.muwmix.yuma.constants.VideoQuality.entries.firstOrNull { it.name == raw }
                        ?: re.muwmix.yuma.constants.VideoQuality.AUTO
                }
            },
            connectivityManagerProvider = {
                connectivityManager
            },
            isLowDataProvider = {
                applicationContext.isLowDataModeActive()
            },
            currentPositionMsProvider = {
                runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
            },
            onReloadAudioForVideo = { sourceSongId, targetVideoId, mappedPositionMs, enableVideoAudio ->
                val currentItem = runCatching { player.currentMediaItem }.getOrNull()
                if (currentItem?.mediaId != sourceSongId) return@YumaVideoModeController
                val index = player.currentMediaItemIndex
                if (index != androidx.media3.common.C.INDEX_UNSET && index in 0 until player.mediaItemCount) {
                    val wasPlaying = player.playWhenReady
                    runCatching { cancelCrossfade(resetVolume = true, resetPauseAtEnd = false) }
                    player.stop()
                    player.removeMediaItem(index)
                    player.addMediaItem(index, currentItem)
                    player.seekTo(index, mappedPositionMs.coerceAtLeast(0L))
                    player.prepare()
                    player.playWhenReady = wasPlaying
                    timber.log.Timber.tag("MusicService").i(
                        "Switched mode -> %s (targetVideo=%s) for %s at %dms (single ExoPlayer)",
                        if (enableVideoAudio) "VIDEO" else "SONG",
                        targetVideoId ?: sourceSongId,
                        sourceSongId,
                        mappedPositionMs,
                    )
                }
            },
            onOfficialVideoUnavailable = {
                android.widget.Toast.makeText(
                    applicationContext,
                    re.muwmix.yuma.R.string.video_no_official_fallback,
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            },
        ).also { ctrl ->
            scope.launch {
                currentMediaMetadata.collect { meta ->
                    ctrl.onTrackChanged(meta?.id)
                }
            }
        }
    }

    internal val videoModeEnabledFlow: kotlinx.coroutines.flow.StateFlow<Boolean>
        get() = videoModeController.isVideoModeEnabled

    internal val videoModeStateFlow: kotlinx.coroutines.flow.StateFlow<re.muwmix.yuma.playback.video.VideoModeState>
        get() = videoModeController.state

    fun setVideoModeEnabled(enabled: Boolean) {
        val meta = currentMediaMetadata.value
        val mediaId = meta?.id ?: runCatching { player.currentMediaItem?.mediaId }.getOrNull()
        val title = meta?.title.orEmpty()
        val artists = meta?.artists?.map { it.name }.orEmpty()
        val durationSec = meta?.duration?.takeIf { it > 0 }
        videoModeController.setVideoMode(
            enabled = enabled,
            sourceSongId = mediaId,
            title = title,
            artists = artists,
            durationSec = durationSec,
        )
    }

    internal fun setActualPlaybackSource(mediaId: String, source: PlaybackSource) {
        if (mediaId.isBlank()) return
        val currentPlayingId = runCatching { player.currentMediaItem?.mediaId }.getOrNull()
        actualPlaybackSources.update { current ->
            updateActualPlaybackSources(current, mediaId, source, currentPlayingId)
        }
    }

    private var isBecomingNoisyRegistered = false
    private val becomingNoisyReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
            if (intent.action == android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                player.pause()
            }
        }
    }

    internal val configCollector by lazy {
        ServiceConfigCollector(
            context = this,
            scope = scope,
            database = database,
            dataStore = dataStore,
            actualPlaybackSources = actualPlaybackSources,
            videoModeStateFlow = videoModeStateFlow,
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

    private val _crossmixStatus = MutableStateFlow<String?>(null)
    val crossmixStatus: StateFlow<String?> = _crossmixStatus.asStateFlow()

    val crossmixMixing = MutableStateFlow(false)

    val isMixing: StateFlow<Boolean> = crossmixMixing.asStateFlow()

    internal data class StreamProcessingSnapshot(
        val isResampling: Boolean = false,
        val inRate: Int = 0,
        val outRate: Int = 0,
        val dithered: Boolean = false,
    )

    internal data class PlayerStreamTelemetry(
        val sourceFormat: Format? = null,
        val sinkFormat: Format? = null,
        val processing: StreamProcessingSnapshot = StreamProcessingSnapshot(),
    )

    internal inner class DeckStreamInspector : StreamInspector {
        @Volatile
        var owner: ExoPlayer? = null

        @Volatile
        var snapshot = PlayerStreamTelemetry()

        override fun onSourceFormatChanged(format: Format?) {
            snapshot = snapshot.copy(sourceFormat = format)
            if (isPlayerInitialized() && owner === localPlayer) {
                streamSourceFormatFlow.value = format
            }
        }

        override fun onSinkConfigured(format: Format) {
            snapshot = snapshot.copy(sinkFormat = format)
            if (isPlayerInitialized() && owner === localPlayer) {
                streamSinkFormatFlow.value = format
            }
        }

        override fun onProcessing(resampler: SincResampler?, dithered: Boolean) {
            val proc = StreamProcessingSnapshot(
                isResampling = resampler != null,
                inRate = resampler?.inRate ?: 0,
                outRate = resampler?.outRate ?: 0,
                dithered = dithered,
            )
            snapshot = snapshot.copy(processing = proc)
            if (isPlayerInitialized() && owner === localPlayer) {
                streamProcessingFlow.value = proc
            }
        }
    }

    private val streamSourceFormatFlow = MutableStateFlow<Format?>(null)
    private val streamSinkFormatFlow = MutableStateFlow<Format?>(null)
    private val streamProcessingFlow = MutableStateFlow(StreamProcessingSnapshot())
    private val streamInspectorsByPlayer = ConcurrentHashMap<ExoPlayer, DeckStreamInspector>()

    internal fun createDeckStreamInspector(): DeckStreamInspector = DeckStreamInspector()

    internal fun registerStreamInspector(player: ExoPlayer, inspector: DeckStreamInspector) {
        inspector.owner = player
        streamInspectorsByPlayer[player] = inspector
    }

    internal fun unregisterStreamInspector(player: ExoPlayer) {
        streamInspectorsByPlayer.remove(player)?.owner = null
    }

    internal fun publishStreamTelemetry(player: ExoPlayer) {
        val snapshot = streamInspectorsByPlayer[player]?.snapshot ?: PlayerStreamTelemetry()
        streamSourceFormatFlow.value = snapshot.sourceFormat
        streamSinkFormatFlow.value = snapshot.sinkFormat
        streamProcessingFlow.value = snapshot.processing
    }

    private val _audioSignalPath = MutableStateFlow(AudioSignalPathState())
    val audioSignalPath: StateFlow<AudioSignalPathState> = _audioSignalPath.asStateFlow()

    private val _transitionMarker = MutableStateFlow<TransitionMarker?>(null)
    val transitionMarker: StateFlow<TransitionMarker?> = _transitionMarker.asStateFlow()

    internal fun updateTransitionMarker(marker: TransitionMarker?) {
        val blocked = when (transitionMode) {
            TransitionMode.OFF -> true
            TransitionMode.CROSSMIX -> isCrossmixLogicallyBlocked() || isCrossfading
            TransitionMode.CROSSFADE, TransitionMode.AUTOMIX -> !crossfadeEnabled
        }
        _transitionMarker.value = if (blocked) null else marker?.takeIf { it.mediaId.isNotBlank() && it.positionMs > 0L }
    }

    internal fun isCrossmixLogicallyBlocked(): Boolean =
        !isPlayerInitialized() ||
            player.repeatMode == Player.REPEAT_MODE_ONE ||
            (castPlaybackRepository.screenState.value as? CastScreenState.Success)?.uiState?.isConnected == true ||
            sleepTimer.pauseWhenSongEnd.value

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
        ) { cache, key, mediaId ->
            if (secondaryPreparationFailedMediaId == mediaId) {
                secondaryPreparationFailedMediaId = null
                scope.launch { scheduleCrossfade() }
            }
            if (cache !== playerCache && isFullyCached(cache, key)) {
                if (!TrackAnalyzer.hasCached(mediaId)) {
                    kickOffTrackAnalysis(mediaId)
                }
            }
        }
    }

    override var localPlayer: ExoPlayer get() = playerEngineHolder.localPlayer; internal set(value) { playerEngineHolder.localPlayer = value }
    override var player: Player get() = playerEngineHolder.player; internal set(value) { playerEngineHolder.player = value }

    internal fun transferAudioEffects(to: ExoPlayer) {
        playerEngineHolder.transferAudioEffects(to, audioEffectPlayerListener)
    }
    private lateinit var castPlaybackRepository: CastPlaybackRepository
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

        val localDjFilter = DjFilterAudioProcessor()
        val localCrossmixProcessor = CrossmixTransitionAudioProcessor()
        val localInspector = createDeckStreamInspector()
        playerListeners = createMusicServicePlayerListeners()
        localPlayer =
            ExoPlayer
                .Builder(applicationContext)
                .setMediaSourceFactory(createMediaSourceFactory())
                .setRenderersFactory(createRenderersFactory(localDjFilter, localCrossmixProcessor, localInspector))
                .setLoadControl(createPrimaryLoadControl())
                .setTrackSelector(DefaultTrackSelector(this, SafeTrackSelectionFactory()))
                .setHandleAudioBecomingNoisy(false)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setAudioAttributes(
                    playbackAudioAttributes(),
                    false,
                ).setSeekBackIncrementMs(5000)
                .setSeekForwardIncrementMs(5000)
                .build()
                .apply {
                    addAnalyticsListener(PlaybackStatsListener(false, playerListeners))
                    addListener(playerListeners.audioEffectPlayerListener)
                    videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                    setOffloadEnabled(false)
                }
        registerStreamInspector(localPlayer, localInspector)
        djFilterByPlayer[localPlayer] = localDjFilter
        crossmixProcessorByPlayer[localPlayer] = localCrossmixProcessor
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
        val initialDualForwardingPlayer = DualForwardingPlayer(basePlayer)
        val initialDeck = ExoDeck(player = localPlayer, djFilter = localDjFilter)
        controller =
            ExoDeckController(
                service = this,
                initialDeck = initialDeck,
                dualForwardingPlayer = initialDualForwardingPlayer,
            )
        player =
            initialDualForwardingPlayer.apply {
                addListener(playerListeners)
                sleepTimer = AdvancedSleepTimer(scope, this)
                addListener(sleepTimer)
                addListener(object : Player.Listener {
                    override fun onPositionDiscontinuity(
                        oldPosition: Player.PositionInfo,
                        newPosition: Player.PositionInfo,
                        reason: Int,
                    ) {
                        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                            if (::crossmixDirector.isInitialized && transitionMode == TransitionMode.CROSSMIX) {
                                crossmixDirector.onUserSeek()
                            }
                        }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        if (::mediaLibrarySessionCallback.isInitialized) {
                            mediaLibrarySessionCallback.downloadUtil.activePlayingMediaId = mediaItem?.mediaId
                        }
                        if (::crossmixDirector.isInitialized && transitionMode == TransitionMode.CROSSMIX) {
                            crossmixDirector.onItemChanged()
                            crossmixDirector.schedule()
                        }
                    }

                    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                        if (::crossmixDirector.isInitialized && transitionMode == TransitionMode.CROSSMIX) {
                            crossmixDirector.onPlaybackParametersChanged()
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (::crossmixDirector.isInitialized && transitionMode == TransitionMode.CROSSMIX) {
                            crossmixDirector.schedule()
                        }
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        if (::crossmixDirector.isInitialized && transitionMode == TransitionMode.CROSSMIX) {
                            crossmixDirector.schedule()
                        }
                    }
                })
            }
        playerInitialized.value = true
        crossmixDirector = CrossmixDirector(scope = scope, host = CrossmixHost())
        observeTransitionSettings()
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

        if (!isBecomingNoisyRegistered) {
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                android.content.IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            isBecomingNoisyRegistered = true
        }

        scope.launch {
            equalizerService.isActiveFlow.collect {
                val offloadEnabled = dataStore.get(AudioOffload, false)
                val skipSilenceEnabled = dataStore.get(SkipSilenceKey, false)
                updateAudioOffload(offloadEnabled && !skipSilenceEnabled)
                applyEqSettings(desiredEqSettings.value)
            }
        }

        serviceLifecycle.onCreate()
        observeAudioPassSettings()
        observeAudioSignalPath()
    }

    private fun observeAudioPassSettings() {
        val labSound = audioLabStore.state.map { LabSound.of(it) }
        combine(dataStore.data, labSound, playerVolume) { prefs, lab, volume ->
            passBlockersOf(prefs, lab, volume)
        }.distinctUntilChanged()
            .collect(scope) { blockers ->
                _passBlockers.value = blockers
                audioOutputs.floatAllowed = PassBlocker.EQUALIZER !in blockers && PassBlocker.AUDIO_FX !in blockers
            }

        combine(dataStore.data, passBlockers) { prefs, blockers ->
            PassSettings(
                enabled = prefs[UsbPassthroughKey] ?: false,
                mode = prefs[AudioPassModeKey].toEnum(AudioPassMode.Default),
                blocked = blockers.isNotEmpty(),
                fixedVolume = prefs[AudioPassFixedVolumeKey] ?: false,
            )
        }.distinctUntilChanged().collect(scope) {
            audioPass.update(it.enabled, it.mode, it.blocked, it.fixedVolume)
            updateAudioOffload(dataStore.get(AudioOffload, false))
            applyEqSettings(desiredEqSettings.value)
        }

        scope.launch {
            dataStore.data.map { it[PreferUsbDacKey] ?: false }.distinctUntilChanged().collect {
                audioOutputs.preferUsb = it
            }
        }
        scope.launch {
            dataStore.data.map { it[UsbPassthroughKey] ?: false }.distinctUntilChanged().collect {
                audioOutputs.passthrough = it
            }
        }
        scope.launch {
            dataStore.data.map { it[HiFiResamplerKey] ?: false }.distinctUntilChanged().collect {
                audioOutputs.resampler = it
            }
        }
    }

    private fun observeAudioSignalPath() {
        val streamFlow = combine(
            streamSourceFormatFlow,
            streamSinkFormatFlow,
            streamProcessingFlow,
            currentFormat,
        ) { sourceFmt, sinkFmt, proc, dbFmt ->
            SignalStreamTelemetry(sourceFmt, sinkFmt, proc, dbFmt)
        }
        val routeFlow = combine(
            audioPass.status,
            audioOutputs.devices,
            audioOutputs.mixer,
        ) { status, devices, mixer ->
            SignalRouteTelemetry(status, devices, mixer)
        }
        val dspFlow = combine(
            audioLabStore.state,
            audioLabStore.bypassed,
            dataStore.data.map { it[AudioNormalizationKey] ?: true }.distinctUntilChanged(),
            isMixing,
        ) { labState, bypassed, normalizeAudio, mixing ->
            SignalDspTelemetry(labState, bypassed, normalizeAudio, mixing)
        }

        combine(streamFlow, routeFlow, dspFlow) { stream, route, dsp ->
            buildAudioSignalPathState(stream, route, dsp)
        }.collect(scope) { state ->
            _audioSignalPath.value = state
        }
    }

    private fun buildAudioSignalPathState(
        stream: SignalStreamTelemetry,
        route: SignalRouteTelemetry,
        dsp: SignalDspTelemetry,
    ): AudioSignalPathState {
        val dbFormat = stream.dbFormat
        val sourceFmt = stream.sourceFormat
        val sinkFmt = stream.sinkFormat
        val proc = stream.processing

        val liveMimeType = sourceFmt?.sampleMimeType?.takeIf { it.isNotBlank() }
        val liveCodec = when {
            liveMimeType?.contains("flac", ignoreCase = true) == true -> "FLAC"
            liveMimeType?.contains("alac", ignoreCase = true) == true -> "ALAC"
            liveMimeType?.contains("opus", ignoreCase = true) == true -> "OPUS"
            !sourceFmt?.codecs.isNullOrBlank() -> sourceFmt?.codecs?.substringBefore(".")?.uppercase()
            liveMimeType != null -> liveMimeType.substringAfter("/").uppercase()
            else -> null
        }
        val dbMatchesLive = liveMimeType == null || dbFormat == null ||
            (liveMimeType.contains("flac", ignoreCase = true) == dbFormat.mimeType.contains("flac", ignoreCase = true))
        val matchedDbFormat = if (dbMatchesLive) dbFormat else null

        val codec = liveCodec
            ?: matchedDbFormat?.codecLabel()?.takeIf { it.isNotBlank() }
            ?: ""
        val mimeType = liveMimeType
            ?: matchedDbFormat?.mimeType?.takeIf { it.isNotBlank() }
            ?: ""
        val bitrateBps = matchedDbFormat?.bitrate?.takeIf { it > 0 }
            ?: sourceFmt?.bitrate?.takeIf { it > 0 }
            ?: 0
        val sourceRate = sourceFmt?.sampleRate?.takeIf { it > 0 }
            ?: matchedDbFormat?.sampleRate?.takeIf { it > 0 }
            ?: sinkFmt?.sampleRate?.takeIf { it > 0 }
            ?: 0
        val sourceBits = bitDepthOfPcmEncoding(sourceFmt?.pcmEncoding).takeIf { it > 0 }
            ?: matchedDbFormat?.bitsPerSample?.takeIf { it > 0 }
            ?: 0
        val sourceChannels = sourceFmt?.channelCount?.takeIf { it > 0 }
            ?: sinkFmt?.channelCount?.takeIf { it > 0 }
            ?: 0
        val isLossless = codec in LosslessCodecs ||
            mimeType.contains("flac", ignoreCase = true) ||
            mimeType.contains("alac", ignoreCase = true)

        val sourceStage = AudioSignalPathState.SourceStage(
            codec = codec,
            mimeType = mimeType,
            bitrateBps = bitrateBps,
            sampleRateHz = sourceRate,
            bitsPerSample = sourceBits,
            channels = sourceChannels,
            isLossless = isLossless,
        )

        val decoderRate = sinkFmt?.sampleRate?.takeIf { it > 0 } ?: sourceRate
        val decoderFloat = sinkFmt?.pcmEncoding == C.ENCODING_PCM_FLOAT
        val decoderBits = bitDepthOfPcmEncoding(sinkFmt?.pcmEncoding).takeIf { it > 0 } ?: 16
        val decoderChannels = sinkFmt?.channelCount?.takeIf { it > 0 } ?: sourceChannels
        val decoderStage = AudioSignalPathState.DecoderStage(
            sampleRateHz = decoderRate,
            bitDepth = decoderBits,
            isFloat = decoderFloat,
            channels = decoderChannels,
        )

        val passStatus = route.status
        val mixer = route.mixer
        val resamplerStage = when {
            passStatus is AudioPass.Status.Playing -> AudioSignalPathState.ResamplerStage(
                isActive = false,
                inputSampleRateHz = decoderRate,
                outputSampleRateHz = passStatus.sampleRate,
                resamplerType = AudioSignalPathState.ResamplerType.NONE,
                isDithered = false,
                isFloatOutput = decoderFloat,
            )
            proc.isResampling -> AudioSignalPathState.ResamplerStage(
                isActive = true,
                inputSampleRateHz = proc.inRate,
                outputSampleRateHz = proc.outRate,
                resamplerType = AudioSignalPathState.ResamplerType.SINC,
                isDithered = proc.dithered,
                isFloatOutput = !proc.dithered && (decoderFloat || audioOutputs.floatAllowed),
            )
            else -> {
                val mixerRate = mixer?.sampleRate ?: audioOutputs.fixedOutputRate ?: 0
                val androidResampling = mixerRate > 0 && decoderRate > 0 && mixerRate != decoderRate
                AudioSignalPathState.ResamplerStage(
                    isActive = androidResampling,
                    inputSampleRateHz = decoderRate,
                    outputSampleRateHz = if (mixerRate > 0) mixerRate else decoderRate,
                    resamplerType = if (androidResampling) {
                        AudioSignalPathState.ResamplerType.ANDROID_MIXER
                    } else {
                        AudioSignalPathState.ResamplerType.NONE
                    },
                    isDithered = proc.dithered,
                    isFloatOutput = decoderFloat,
                )
            }
        }

        val activeProcessors = buildList {
            if (!dsp.bypassed) {
                if (dsp.labState.eq.enabled) add(AudioSignalPathState.DspProcessor.CUSTOM_EQ)
                if (dsp.labState.stage.enabled) add(AudioSignalPathState.DspProcessor.STAGE)
                if (dsp.labState.spatial.enabled) add(AudioSignalPathState.DspProcessor.SPATIAL)
                if (dsp.labState.reverb.enabled) add(AudioSignalPathState.DspProcessor.REVERB)
                if (dsp.labState.loudness.enabled) add(AudioSignalPathState.DspProcessor.LOUDNESS)
                if (dsp.labState.eightD.enabled) add(AudioSignalPathState.DspProcessor.EIGHT_D)
            }
            if (dsp.mixing) add(AudioSignalPathState.DspProcessor.CROSSMIX)
            if (dsp.normalizeAudio && !dsp.bypassed && passStatus !is AudioPass.Status.Playing) {
                add(AudioSignalPathState.DspProcessor.NORMALIZATION)
            }
        }
        val dspStage = AudioSignalPathState.DspStage(
            activeProcessors = activeProcessors,
            isBitPerfect = activeProcessors.isEmpty() && passStatus is AudioPass.Status.Playing && passStatus.exact,
        )

        val activeDevice = route.devices.firstOrNull { it.isActive }
        val deviceKind = when (activeDevice?.kind) {
            AudioOutputs.Kind.USB -> AudioSignalPathState.OutputDeviceKind.USB_DAC
            AudioOutputs.Kind.WIRED -> AudioSignalPathState.OutputDeviceKind.WIRED
            AudioOutputs.Kind.BLUETOOTH -> AudioSignalPathState.OutputDeviceKind.BLUETOOTH
            AudioOutputs.Kind.HDMI -> AudioSignalPathState.OutputDeviceKind.HDMI
            AudioOutputs.Kind.PHONE, null -> AudioSignalPathState.OutputDeviceKind.SPEAKER
        }
        val deviceName = when (passStatus) {
            is AudioPass.Status.Playing -> passStatus.device
            else -> activeDevice?.name?.takeIf { it.isNotBlank() } ?: mixer?.deviceName.orEmpty()
        }
        val outputRate = when (passStatus) {
            is AudioPass.Status.Playing -> passStatus.sampleRate
            else -> mixer?.sampleRate ?: resamplerStage.outputSampleRateHz
        }
        val outputBits = when (passStatus) {
            is AudioPass.Status.Playing -> passStatus.bits
            else -> bitDepthOfPcmEncoding(mixer?.encoding).takeIf { it > 0 }
                ?: if (resamplerStage.isFloatOutput) 32 else decoderBits
        }
        val outputFloat = passStatus !is AudioPass.Status.Playing &&
            (mixer?.encoding == C.ENCODING_PCM_FLOAT || resamplerStage.isFloatOutput)
        val outputBitPerfect = (passStatus is AudioPass.Status.Playing && passStatus.exact) ||
            (mixer?.bitPerfect == true)

        val outputStage = AudioSignalPathState.OutputDeviceStage(
            deviceName = deviceName,
            deviceKind = deviceKind,
            passStatus = passStatus,
            sampleRateHz = outputRate,
            bitDepth = outputBits,
            isFloat = outputFloat,
            isBitPerfect = outputBitPerfect,
        )

        return AudioSignalPathState(
            source = sourceStage,
            decoder = decoderStage,
            resampler = resamplerStage,
            dsp = dspStage,
            output = outputStage,
        )
    }

    private fun bitDepthOfPcmEncoding(encoding: Int?): Int = when (encoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT -> 16
        C.ENCODING_PCM_24BIT -> 24
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 32
        else -> 0
    }

    private data class SignalStreamTelemetry(
        val sourceFormat: Format?,
        val sinkFormat: Format?,
        val processing: StreamProcessingSnapshot,
        val dbFormat: FormatEntity?,
    )

    private data class SignalRouteTelemetry(
        val status: AudioPass.Status,
        val devices: List<AudioOutputs.Device>,
        val mixer: AudioOutputs.Mixer?,
    )

    private data class SignalDspTelemetry(
        val labState: re.muwmix.yuma.audiodsp.AudioLabState,
        val bypassed: Boolean,
        val normalizeAudio: Boolean,
        val mixing: Boolean,
    )

    private companion object {
        val LosslessCodecs = setOf("FLAC", "ALAC", "WAV", "PCM", "AIFF")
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

    internal fun forceRevivePlayback(): Boolean = playbackRecoveryEngine.forceRevivePlayback()
    internal fun evictMediaConnectionPools() = playerEngineHolder.evictMediaConnectionPools()

    override fun updateNotification() {
        serviceSessionHolder.updateNotification(
            context = this, player = player, mediaMetadata = currentMediaMetadata.value ?: player.currentMetadata,
            hasMetadata = currentMediaMetadata.value != null || player.currentMediaItem != null, isLiked = currentSong.value?.song?.liked == true,
        )
    }

    fun refreshPlaybackNotification() {
        serviceSessionHolder.refreshPlaybackNotification(
            context = this, player = player, mediaMetadata = currentMediaMetadata.value ?: player.currentMetadata,
            hasMetadata = currentMediaMetadata.value != null || player.currentMediaItem != null, isLiked = currentSong.value?.song?.liked == true,
            onUpdateNotification = ::onUpdateNotification,
        )
    }

    private val activeRecoveryJobs = ConcurrentHashMap<String, Job>()

    internal suspend fun recoverSong(mediaId: String, playbackData: YTPlayerUtils.PlaybackData? = null) {
        val currentJob = currentCoroutineContext()[Job]
        if (currentJob == null) {
            playbackRecoveryEngine.recoverSong(mediaId, playbackData)
            return
        }
        while (true) {
            val existing = activeRecoveryJobs.putIfAbsent(mediaId, currentJob)
            if (existing == null) break
            if (existing.isActive) return
            activeRecoveryJobs.remove(mediaId, existing)
        }
        try {
            playbackRecoveryEngine.recoverSong(mediaId, playbackData)
        } finally {
            activeRecoveryJobs.remove(mediaId, currentJob)
        }
    }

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

    private fun createPrimaryLoadControl(): DefaultLoadControl = playerEngineHolder.createPrimaryLoadControl()

    internal fun createCrossfadeLoadControl(): DefaultLoadControl = playerEngineHolder.createCrossfadeLoadControl()

    internal fun createRenderersFactory(
        djFilter: DjFilterAudioProcessor,
        crossmixProcessor: CrossmixTransitionAudioProcessor? = null,
        streamInspector: StreamInspector? = null,
    ): androidx.media3.exoplayer.DefaultRenderersFactory {
        val eq = CustomEqualizerAudioProcessor()
        if (::equalizerService.isInitialized) {
            equalizerService.addAudioProcessor(eq)
        }
        val stage = if (::audioFxService.isInitialized) StageAudioProcessor(audioFxService) else null
        val spatial = if (::audioFxService.isInitialized) SpatialAudioProcessor(audioFxService) else null
        val reverb = if (::audioFxService.isInitialized) ReverbAudioProcessor(audioFxService) else null
        val loudness = if (::audioFxService.isInitialized) LoudnessAudioProcessor(audioFxService) else null
        val eightD = if (::audioFxService.isInitialized) EightDAudioProcessor(audioFxService) else null
        return playerEngineHolder.createRenderersFactory(
            context = this,
            djFilter = djFilter,
            customEq = eq,
            stage = stage,
            spatial = spatial,
            reverb = reverb,
            loudness = loudness,
            eightD = eightD,
            audioOutputs = audioOutputs,
            audioPass = audioPass,
            crossmixProcessor = crossmixProcessor,
            streamInspector = streamInspector,
            isEqualizerActive = { isEqualizerServiceActive },
        )
    }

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
        if (isBecomingNoisyRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
            isBecomingNoisyRegistered = false
        }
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
        super.onTaskRemoved(rootIntent)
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
    override fun startForegroundPlaybackService(): Boolean = serviceSessionHolder.startForegroundPlaybackService(this)
    override fun stopForegroundService() = serviceSessionHolder.stopForegroundService(this)
    override fun stopSelfService() = stopSelf()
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

    private fun observeTransitionSettings() {
        dataStore.data.map { prefs ->
            val mode = prefs[TransitionModeKey]?.let { runCatching { TransitionMode.valueOf(it) }.getOrNull() } ?: TransitionMode.OFF
            val length = prefs[CrossmixLengthKey]?.let { runCatching { CrossmixLength.valueOf(it) }.getOrNull() } ?: CrossmixLength.MEDIUM
            val tempo = prefs[CrossmixTempoKey]?.let { runCatching { CrossmixTempoMatch.valueOf(it) }.getOrNull() } ?: CrossmixTempoMatch.FULL
            val styleRaw = prefs[CrossmixStyleKey]
            val style = if (styleRaw == null || styleRaw == CrossmixStyleAuto) null else runCatching { CrossmixStyle.valueOf(styleRaw) }.getOrNull()
            val stunts = prefs[CrossmixStuntsKey] ?: true
            val alwaysMix = prefs[CrossmixAlwaysMixKey] ?: true
            mode to CrossmixSettings(length, tempo, style, stunts, alwaysMix)
        }.distinctUntilChanged()
            .collect(scope) { (mode, settings) ->
                transitionMode = mode
                crossmixSettings = settings
                updateTransitionMarker(null)
                when (mode) {
                    TransitionMode.CROSSMIX -> {
                        crossfadeEnabled = false
                        automixEnabled = false
                        cancelPlayerCrossfade(resetVolume = true, resetPauseAtEnd = true)
                        crossmixDirector.onSettingsChanged()
                    }
                    TransitionMode.CROSSFADE, TransitionMode.AUTOMIX -> {
                        crossmixDirector.release()
                        _crossmixStatus.value = null
                        crossfadeEnabled = true
                        automixEnabled = (mode == TransitionMode.AUTOMIX)
                        scheduleCrossfade()
                    }
                    TransitionMode.OFF -> {
                        crossmixDirector.release()
                        _crossmixStatus.value = null
                        crossfadeEnabled = false
                        automixEnabled = false
                        cancelPlayerCrossfade(resetVolume = true, resetPauseAtEnd = true)
                    }
                }
            }
    }

    private inner class CrossmixHost : CrossmixDirector.Host {
        override val currentPlayer: ExoPlayer get() = localPlayer

        override fun processorFor(player: Player): CrossmixTransitionAudioProcessor? =
            playerEngineHolder.crossmixProcessorFor(player)

        override fun createIncoming(index: Int, positionMs: Long, parameters: PlaybackParameters): ExoPlayer {
            val incomingDjFilter = DjFilterAudioProcessor()
            val incomingCrossmixProcessor = CrossmixTransitionAudioProcessor()
            val incomingInspector = createDeckStreamInspector()
            val incoming = ExoPlayer
                .Builder(applicationContext)
                .setMediaSourceFactory(createMediaSourceFactory())
                .setRenderersFactory(createRenderersFactory(incomingDjFilter, incomingCrossmixProcessor, incomingInspector))
                .setLoadControl(createPrimaryLoadControl())
                .setTrackSelector(DefaultTrackSelector(this@MusicService, SafeTrackSelectionFactory()))
                .setHandleAudioBecomingNoisy(false)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setAudioAttributes(playbackAudioAttributes(), false)
                .setSeekBackIncrementMs(5000)
                .setSeekForwardIncrementMs(5000)
                .build()
                .apply {
                    setOffloadEnabled(false)
                }
            registerStreamInspector(incoming, incomingInspector)
            djFilterByPlayer[incoming] = incomingDjFilter
            crossmixProcessorByPlayer[incoming] = incomingCrossmixProcessor

            val queueItems = (0 until player.mediaItemCount).mapNotNull {
                runCatching { player.getMediaItemAt(it) }.getOrNull()
            }
            incoming.setMediaItems(queueItems, index.coerceIn(0, (queueItems.size - 1).coerceAtLeast(0)), positionMs)
            incoming.repeatMode = localPlayer.repeatMode
            incoming.shuffleModeEnabled = localPlayer.shuffleModeEnabled
            runCatching { incoming.setShuffleOrder(localPlayer.shuffleOrder) }
            incoming.playbackParameters = parameters
            incoming.volume = localPlayer.volume
            incoming.playWhenReady = false
            return incoming
        }

        override fun promote(incoming: ExoPlayer, outgoing: ExoPlayer) {
            outgoing.pauseAtEndOfMediaItems = true

            transferAudioEffects(incoming)
            incoming.repeatMode = outgoing.repeatMode
            incoming.shuffleModeEnabled = outgoing.shuffleModeEnabled
            runCatching { incoming.setShuffleOrder(outgoing.shuffleOrder) }

            localPlayer = incoming
            reconcileAudioEffectSession()
            publishStreamTelemetry(incoming)
            playerEngineHolder.dualForwardingPlayer.attachPlayer(incoming)

            val exoDeckController = controller as? ExoDeckController
            if (exoDeckController != null) {
                val filter = djFilterFor(incoming) ?: DjFilterAudioProcessor()
                exoDeckController.promoteDeck(incoming, filter)
            }

            applyEffectiveVolumeImmediately()

            incoming.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (!crossmixDirector.isTransitioning) {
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

            currentMediaMetadata.value = incoming.currentMetadata
            if (transitionMode == TransitionMode.CROSSMIX) {
                this@MusicService.kickOffTrackAnalysis(incoming.currentMediaItem)
                this@MusicService.kickOffUpcomingTrackAnalysis(incoming.currentMediaItemIndex)
            }
        }

        override fun release(outgoing: ExoPlayer) {
            unregisterStreamInspector(outgoing)
            runCatching {
                outgoing.stop()
                outgoing.clearMediaItems()
                outgoing.release()
            }
            crossmixProcessorByPlayer.remove(outgoing)
            djFilterByPlayer.remove(outgoing)
        }

        override fun discard(incoming: ExoPlayer) {
            runCatching {
                incoming.stop()
                incoming.clearMediaItems()
                incoming.release()
            }
            crossmixProcessorByPlayer.remove(incoming)
            djFilterByPlayer.remove(incoming)
        }

        override fun crossmixBlocker(): String? = when {
            transitionMode != TransitionMode.CROSSMIX -> "Crossfade is set to ${transitionMode.name.lowercase()}, not Crossmix"
            isCrossfading -> "A plain crossfade is running"
            player.repeatMode == Player.REPEAT_MODE_ONE -> "Repeat one plays the song straight round"
            (castPlaybackRepository.screenState.value as? CastScreenState.Success)?.uiState?.isConnected == true -> "Casting: Crossmix waits until you're back"
            sleepTimer.pauseWhenSongEnd.value -> "The sleep timer stops after this song"
            else -> null
        }

        override fun nextIndex(): Int =
            if (player.repeatMode == Player.REPEAT_MODE_ONE) player.currentMediaItemIndex else player.nextMediaItemIndex

        override suspend fun lyrics(item: MediaItem): String? = withContext(Dispatchers.IO) {
            val stored = runCatching { database.lyrics(item.mediaId).first()?.lyrics }.getOrNull()
            if (stored != null) return@withContext stored.takeUnless { it == LyricsEntity.LYRICS_NOT_FOUND }
            val metadata = item.metadata ?: return@withContext null
            val lyrics = kotlinx.coroutines.withTimeoutOrNull(1_500L) {
                runCatching { lyricsHelper.getLyrics(metadata) }.getOrNull()
            } ?: return@withContext null
            lyrics.takeUnless { it == LyricsEntity.LYRICS_NOT_FOUND }
        }

        override fun baseParameters(): PlaybackParameters = player.playbackParameters

        override fun onMixingChanged(mixing: Boolean) {
            crossmixMixing.value = mixing
        }

        override fun onStatus(status: String) {
            _crossmixStatus.value = status
        }

        override fun albumOf(index: Int): String? {
            if (!crossfadeGapless || index !in 0 until player.mediaItemCount) return null
            return player.getMediaItemAt(index).mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() }
        }

        override fun settings(): CrossmixSettings = crossmixSettings

        override fun learnedStartLatencyMs(): Double? = null

        override fun onStartLatencyLearned(ms: Double) {}

        override fun kickOffAnalysis(item: MediaItem) {
            this@MusicService.kickOffTrackAnalysis(item)
        }

        override fun onPlannedMarkerChanged(marker: TransitionMarker?) {
            updateTransitionMarker(marker)
        }

        override fun fallbackDurationMs(): Long =
            if (crossfadeDurationMs > 0L) crossfadeDurationMs else 5_000L
    }

    fun updateWidget() = widgetUpdater.update()

    inner class MusicBinder : Binder() {
        val service: MusicService get() = this@MusicService
    }
}

private data class PassSettings(val enabled: Boolean, val mode: AudioPassMode, val blocked: Boolean, val fixedVolume: Boolean)
private val passJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
