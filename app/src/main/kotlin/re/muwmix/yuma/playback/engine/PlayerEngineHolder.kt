/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:Suppress("DEPRECATION")

package re.muwmix.yuma.playback.engine

import re.muwmix.yuma.playback.engine.*

import android.content.Context
import android.media.AudioFormat
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import re.muwmix.yuma.audiodsp.AudioDeck
import re.muwmix.yuma.audiodsp.CrossfadeTarget
import re.muwmix.yuma.audiodsp.CustomEqualizerAudioProcessor
import re.muwmix.yuma.audiodsp.DeckController
import re.muwmix.yuma.audiodsp.DjFilterAudioProcessor
import re.muwmix.yuma.audiodsp.DualForwardingPlayer
import re.muwmix.yuma.audiodsp.DualPlayerRoleHolder
import re.muwmix.yuma.audiodsp.EightDAudioProcessor
import re.muwmix.yuma.audiodsp.LoudnessAudioProcessor
import re.muwmix.yuma.audiodsp.MasterLimiterAudioProcessor
import re.muwmix.yuma.audiodsp.ReverbAudioProcessor
import re.muwmix.yuma.audiodsp.SpatialAudioProcessor
import re.muwmix.yuma.audiodsp.StageAudioProcessor
import re.muwmix.yuma.audiodsp.ToneStereoAudioProcessor
import re.muwmix.yuma.audiodsp.VarispeedAudioProcessorChain
import re.muwmix.yuma.audiodsp.VarispeedEffectsAudioProcessor
import re.muwmix.yuma.extensions.setOffloadEnabled
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.PlaybackConstants
import re.muwmix.yuma.playback.audio.AudioDecoderPolicy
import re.muwmix.yuma.playback.audio.AudioFxService
import re.muwmix.yuma.playback.audio.AudioOutputs
import re.muwmix.yuma.playback.audio.EqualizerService
import re.muwmix.yuma.playback.audio.PrecisionSink
import re.muwmix.yuma.playback.audio.StreamInspector
import re.muwmix.yuma.playback.audio.pass.AudioPass
import re.muwmix.yuma.playback.audio.pass.PassRouterSink
import re.muwmix.yuma.playback.audio.pass.PassSink
import re.muwmix.yuma.playback.crossmix.CrossmixClockSink
import re.muwmix.yuma.playback.crossmix.CrossmixTransitionAudioProcessor
import re.muwmix.yuma.playback.engine.flacCacheKey
import re.muwmix.yuma.playback.engine.flacStreamCacheKey
import re.muwmix.yuma.playback.engine.ytStreamCacheKey
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.moriextractor.StreamingExtractionManager
import re.muwmix.yuma.playback.resolvers.StreamUrlCache
import re.muwmix.yuma.utils.StreamUrlCache as YouTubeStreamUrlCache
import re.muwmix.yuma.utils.AuthScopedCacheValue
import re.muwmix.yuma.utils.ProxyAuth
import re.muwmix.yuma.utils.StreamClientUtils
import okhttp3.OkHttpClient
import timber.log.Timber
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@UnstableApi
class PlayerEngineHolder {
    lateinit var localPlayer: ExoPlayer
    lateinit var player: Player
    lateinit var controller: DeckController

    val isLocalPlayerInitialized: Boolean get() = ::localPlayer.isInitialized
    val isControllerInitialized: Boolean get() = ::controller.isInitialized
    val activeDeck: AudioDeck get() = controller.activeDeck
    val transitionDeck: AudioDeck? get() = if (isControllerInitialized) controller.transitionDeck else null

    val dualForwardingPlayer: DualForwardingPlayer
        get() = (controller as ExoDeckController).dualForwardingPlayer
    val localPlayerForwarder: DualForwardingPlayer
        get() = (controller as ExoDeckController).localPlayerForwarder
    val dualPlayerRoleHolder: DualPlayerRoleHolder
        get() = if (isControllerInitialized) (controller as ExoDeckController).dualPlayerRoleHolder else DualPlayerRoleHolder()
    val secondaryCrossfadePlayer: ExoPlayer?
        get() = if (isControllerInitialized) (controller as? ExoDeckController)?.secondaryCrossfadePlayer else null
    var secondaryCrossfadeTarget: CrossfadeTarget?
        get() = if (isControllerInitialized) (controller as? ExoDeckController)?.secondaryCrossfadeTarget else null
        set(value) { if (isControllerInitialized) (controller as? ExoDeckController)?.secondaryCrossfadeTarget = value }
    val reserveCrossfadePlayer: ExoPlayer?
        get() = if (isControllerInitialized) (controller as? ExoDeckController)?.reserveCrossfadePlayer else null

    val djFilterByPlayer = ConcurrentHashMap<ExoPlayer, DjFilterAudioProcessor>()
    val crossmixProcessorByPlayer = ConcurrentHashMap<ExoPlayer, CrossmixTransitionAudioProcessor>()
    val varispeedByPlayer = ConcurrentHashMap<ExoPlayer, VarispeedEffectsAudioProcessor>()
    val eqByPlayer = ConcurrentHashMap<ExoPlayer, CustomEqualizerAudioProcessor>()
    private var equalizerService: EqualizerService? = null

    val mediaOkHttpClient: OkHttpClient by lazy {
        OkHttpClient
            .Builder()
            .proxy(YouTube.streamOkHttpProxy)
            .proxyAuthenticator(ProxyAuth.proxyAuthenticator)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                val host = request.url.host
                val isYouTubeMediaHost =
                    host.endsWith("googlevideo.com") ||
                        host.endsWith("googleusercontent.com") ||
                        host.endsWith("youtube.com") ||
                        host.endsWith("youtube-nocookie.com") ||
                        host.endsWith("ytimg.com")

                if (!isYouTubeMediaHost) return@addInterceptor chain.proceed(request)

                val requestProfile = StreamClientUtils.resolveRequestProfile(request.url)
                chain.proceed(
                    StreamClientUtils
                        .applyRequestProfile(
                            request.newBuilder(),
                            requestProfile,
                        ).build(),
                )
            }.build()
    }

    val extractorMediaOkHttpClient: OkHttpClient by lazy {
        OkHttpClient
            .Builder()
            .proxy(Proxy.NO_PROXY)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request =
                    chain
                        .request()
                        .newBuilder()
                        .header(
                            "User-Agent",
                            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
                        ).header("Accept", "*/*")
                        .build()
                chain.proceed(request)
            }.build()
    }

    fun evictMediaConnectionPools() {
        runCatching { mediaOkHttpClient.connectionPool.evictAll() }
        runCatching { extractorMediaOkHttpClient.connectionPool.evictAll() }
    }

    val losslessUrlCache = StreamUrlCache()
    val extractorPlaybackUrlCache = ConcurrentHashMap<String, AuthScopedCacheValue>()
    val remotePlaybackTrackingUrlCache = ConcurrentHashMap<String, String>()
    val contentLengthCache = ConcurrentHashMap<String, Long>()

    fun invalidatePlaybackUrlCache(mediaId: String) {
        YouTubeStreamUrlCache.invalidateCachedStreamUrls(mediaId)
    }

    fun invalidateLosslessUrlCache(mediaId: String) {
        losslessUrlCache.remove(mediaId)
        losslessUrlCache.remove("${mediaId}_${PlaybackSource.YT_MUSIC.name}")
        losslessUrlCache.remove(flacCacheKey(mediaId))
        losslessUrlCache.remove(ytStreamCacheKey(mediaId))
        losslessUrlCache.remove(flacStreamCacheKey(mediaId))
        losslessUrlCache.remove("${mediaId}_${PlaybackSource.FLAC.name}")
    }

    val streamingExtractionManager by lazy {
        StreamingExtractionManager(
            bearerToken = re.muwmix.yuma.BuildConfig.EXTRACTOR_BEARER,
        )
    }

    fun djFilterFor(player: ExoPlayer?): DjFilterAudioProcessor? = player?.let { djFilterByPlayer[it] }

    fun crossmixProcessorFor(player: Player?): CrossmixTransitionAudioProcessor? = player?.let { crossmixProcessorByPlayer[it] }

    fun varispeedFor(player: ExoPlayer?): VarispeedEffectsAudioProcessor? = player?.let { varispeedByPlayer[it] }

    fun resetDjFilters(vararg players: ExoPlayer?) {
        for (player in players) {
            djFilterFor(player)?.clearAutomation()
        }
    }

    fun removeDjFilterFromLocalPlayer() {
        runCatching { djFilterByPlayer.remove(localPlayer) }
        runCatching { varispeedByPlayer.remove(localPlayer)?.pinnedEffect = null }
    }

    fun releaseEqualizerFor(player: ExoPlayer) {
        val processor = eqByPlayer.remove(player) ?: return
        equalizerService?.removeAudioProcessor(processor)
    }

    fun transferAudioEffects(to: ExoPlayer, listener: Player.Listener) {
        localPlayer.removeListener(listener)
        to.addListener(listener)
    }

    private var lastEffectiveOffloadEnabled: Boolean? = null
    private var lastOffloadPlayer: ExoPlayer? = null

    fun updateAudioOffload(
        enabled: Boolean,
        crossfadeEnabled: Boolean,
        passEngaged: Boolean = false,
        dspActive: Boolean = false,
    ) {
        val effectiveEnabled = enabled && !crossfadeEnabled && !passEngaged && !dspActive
        if (lastOffloadPlayer === localPlayer && lastEffectiveOffloadEnabled == effectiveEnabled) return
        lastEffectiveOffloadEnabled = effectiveEnabled
        lastOffloadPlayer = localPlayer
        runCatching {
            val builder = localPlayer.trackSelectionParameters.buildUpon()
            val audioOffloadPrefsClass = Class.forName("androidx.media3.common.AudioOffloadPreferences")
            val audioOffloadPrefsBuilderClass = Class.forName("androidx.media3.common.AudioOffloadPreferences\$Builder")

            val modeFieldName = if (effectiveEnabled) "AUDIO_OFFLOAD_MODE_ENABLED" else "AUDIO_OFFLOAD_MODE_DISABLED"
            val mode = audioOffloadPrefsClass.getField(modeFieldName).getInt(null)

            val prefsBuilder = audioOffloadPrefsBuilderClass.getDeclaredConstructor().newInstance()
            audioOffloadPrefsBuilderClass.getMethod("setAudioOffloadMode", Int::class.javaPrimitiveType).invoke(prefsBuilder, mode)
            val prefs = audioOffloadPrefsBuilderClass.getMethod("build").invoke(prefsBuilder)

            val setMethod =
                builder.javaClass.methods.firstOrNull { method ->
                    method.name == "setAudioOffloadPreferences" && method.parameterTypes.size == 1
                }
            if (setMethod != null) {
                setMethod.invoke(builder, prefs)
                localPlayer.trackSelectionParameters = builder.build()
            }
        }
        localPlayer.setOffloadEnabled(effectiveEnabled)
    }

    fun createPrimaryLoadControl(): DefaultLoadControl =
        DefaultLoadControl
            .Builder()
            .setBufferDurationsMs(
                PlaybackConstants.PRIMARY_MIN_BUFFER_MS,
                PlaybackConstants.PRIMARY_MAX_BUFFER_MS,
                PlaybackConstants.PRIMARY_BUFFER_FOR_PLAYBACK_MS,
                PlaybackConstants.PRIMARY_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
            ).setTargetBufferBytes(PlaybackConstants.PRIMARY_TARGET_BUFFER_BYTES)
            // Keep 2.5 s minimum headroom even past the cap on high-bitrate streams; 8 MB caps the rest.
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

    fun createCrossfadeLoadControl(): DefaultLoadControl =
        DefaultLoadControl
            .Builder()
            .setBufferDurationsMs(
                PlaybackConstants.CROSSFADE_MIN_BUFFER_MS,
                PlaybackConstants.CROSSFADE_MAX_BUFFER_MS,
                PlaybackConstants.CROSSFADE_MIN_BUFFER_BEFORE_START_MS.toInt(),
                PlaybackConstants.CROSSFADE_MIN_BUFFER_BEFORE_START_MS.toInt(),
            ).setTargetBufferBytes(PlaybackConstants.CROSSFADE_TARGET_BUFFER_BYTES)
            // Hard byte ceiling: 15 s of hi-res FLAC would overshoot 12 MB if time won over size.
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

    fun createRenderersFactory(
        context: Context,
        djFilter: DjFilterAudioProcessor,
        equalizerService: EqualizerService?,
        audioFxService: AudioFxService?,
        audioOutputs: AudioOutputs?,
        audioPass: AudioPass?,
        crossmixProcessor: CrossmixTransitionAudioProcessor? = null,
        varispeed: VarispeedEffectsAudioProcessor = VarispeedEffectsAudioProcessor(bypassLimiter = true),
        streamInspector: StreamInspector? = null,
        isEqualizerActive: () -> Boolean,
        onEqualizerCreated: (CustomEqualizerAudioProcessor) -> Unit = {},
    ): DefaultRenderersFactory {
        val eq = CustomEqualizerAudioProcessor(useLegacyLimiter = false)
        equalizerService?.let {
            this.equalizerService = it
            it.addAudioProcessor(eq)
        }
        onEqualizerCreated(eq)
        val toneStereo = audioFxService?.let { fx ->
            ToneStereoAudioProcessor(
                config = fx,
            )
        }
        val stage = audioFxService?.let(::StageAudioProcessor)
        val spatial = audioFxService?.let(::SpatialAudioProcessor)
        val reverb = audioFxService?.let(::ReverbAudioProcessor)
        val loudness = audioFxService?.let { LoudnessAudioProcessor(it, useLegacyLimiter = false) }
        val eightD = audioFxService?.let(::EightDAudioProcessor)
        val masterLimiter = audioFxService?.let(::MasterLimiterAudioProcessor)
        return createRenderersFactory(
            context = context,
            djFilter = djFilter,
            customEq = eq,
            toneStereo = toneStereo,
            stage = stage,
            spatial = spatial,
            reverb = reverb,
            loudness = loudness,
            eightD = eightD,
            masterLimiter = masterLimiter,
            varispeed = varispeed,
            audioOutputs = audioOutputs,
            audioPass = audioPass,
            crossmixProcessor = crossmixProcessor,
            streamInspector = streamInspector,
            isEqualizerActive = isEqualizerActive,
        )
    }

    fun createRenderersFactory(
        context: Context,
        djFilter: DjFilterAudioProcessor,
        customEq: CustomEqualizerAudioProcessor? = null,
        toneStereo: ToneStereoAudioProcessor? = null,
        stage: StageAudioProcessor? = null,
        spatial: SpatialAudioProcessor? = null,
        reverb: ReverbAudioProcessor? = null,
        loudness: LoudnessAudioProcessor? = null,
        eightD: EightDAudioProcessor? = null,
        masterLimiter: MasterLimiterAudioProcessor? = null,
        varispeed: VarispeedEffectsAudioProcessor = VarispeedEffectsAudioProcessor(bypassLimiter = true),
        audioOutputs: AudioOutputs? = null,
        audioPass: AudioPass? = null,
        crossmixProcessor: CrossmixTransitionAudioProcessor? = null,
        streamInspector: StreamInspector? = null,
        isEqualizerActive: () -> Boolean = { customEq?.isEnabled() == true },
    ) =
        object : DefaultRenderersFactory(context.applicationContext) {
            private var router: PassRouterSink? = null
            private var precision: PrecisionSink? = null

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                val defaultAudioSink = DefaultAudioSink
                    .Builder(context)
                    .setEnableFloatOutput(
                        enableFloatOutput && audioOutputs != null && audioPass != null,
                    )
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessorChain(
                        VarispeedAudioProcessorChain(
                            audioProcessors = listOfNotNull(
                                djFilter,
                                customEq,
                                toneStereo,
                                stage,
                                spatial,
                                reverb,
                                loudness,
                                eightD,
                                varispeed,
                                masterLimiter,
                                crossmixProcessor,
                            ).toTypedArray(),
                            varispeedSpeedProvider = { varispeed.effectiveSpeed() },
                        ),
                    ).build()

                val baseSink = if (audioOutputs != null && audioPass != null) {
                    val prec = PrecisionSink(defaultAudioSink, audioOutputs, streamInspector).also { precision = it }
                    PassRouterSink(prec, PassSink(audioPass), audioPass).also { router = it }
                } else {
                    defaultAudioSink
                }

                return if (crossmixProcessor != null) {
                    CrossmixClockSink(baseSink, crossmixProcessor)
                } else {
                    baseSink
                }
            }

            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: AudioSink,
                eventHandler: Handler,
                eventListener: AudioRendererEventListener,
                out: ArrayList<Renderer>,
            ) {
                val songs = router
                val prec = precision
                val audioCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                    val decoders = mediaCodecSelector.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
                    val selected = AudioDecoderPolicy.selectDecoders(mimeType, decoders, hasFfmpegFallback = false)
                    if (mimeType == MimeTypes.AUDIO_FLAC || mimeType == MimeTypes.AUDIO_ALAC) {
                        Timber.tag("AudioDecoder").i(
                            "selectDecoders mime=%s available=%s selected=%s",
                            mimeType,
                            decoders.joinToString(",") { it.name },
                            selected.joinToString(",") { it.name },
                        )
                    }
                    selected
                }
                out.add(
                    object : MediaCodecAudioRenderer(
                        context,
                        codecAdapterFactory,
                        audioCodecSelector,
                        enableDecoderFallback,
                        eventHandler,
                        eventListener,
                        audioSink,
                    ) {
                        private var codecConfiguredFloat: Boolean? = null

                        override fun onDisabled() {
                            codecConfiguredFloat = null
                            super.onDisabled()
                        }

                        override fun onInputFormatChanged(formatHolder: FormatHolder): DecoderReuseEvaluation? {
                            songs?.sourceFormat = formatHolder.format
                            prec?.sourceFormat = formatHolder.format
                            streamInspector?.onSourceFormatChanged(formatHolder.format)
                            return super.onInputFormatChanged(formatHolder)
                        }

                        override fun canReuseCodec(
                            codecInfo: MediaCodecInfo,
                            oldFormat: Format,
                            newFormat: Format,
                            isBypassing: Boolean,
                        ): DecoderReuseEvaluation {
                            songs?.sourceFormat = newFormat
                            prec?.sourceFormat = newFormat
                            val evaluation = super.canReuseCodec(codecInfo, oldFormat, newFormat, isBypassing)
                            val floatPipelineActive = audioOutputs != null && audioPass != null
                            val wantFloat = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                                codecInfo.codecMimeType != MimeTypes.AUDIO_RAW &&
                                newFormat.channelCount > 0 &&
                                newFormat.sampleRate > 0 &&
                                (floatPipelineActive || AudioDecoderPolicy.shouldRequestFloatForMediaCodec(newFormat)) &&
                                audioSink.getFormatSupport(
                                    Util.getPcmFormat(
                                        C.ENCODING_PCM_FLOAT,
                                        newFormat.channelCount,
                                        newFormat.sampleRate,
                                    ),
                                ) == AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
                            if (codecConfiguredFloat != null && codecConfiguredFloat != wantFloat) {
                                Timber.tag("AudioDecoder").i(
                                    "canReuseCodec=NO codec=%s oldBits=%s newBits=%s configuredFloat=%s wantFloat=%s",
                                    codecInfo.name,
                                    AudioDecoderPolicy.sourceBitDepth(oldFormat),
                                    AudioDecoderPolicy.sourceBitDepth(newFormat),
                                    codecConfiguredFloat,
                                    wantFloat,
                                )
                                return DecoderReuseEvaluation(
                                    codecInfo.name,
                                    oldFormat,
                                    newFormat,
                                    DecoderReuseEvaluation.REUSE_RESULT_NO,
                                    evaluation.discardReasons or DecoderReuseEvaluation.DISCARD_REASON_AUDIO_ENCODING_CHANGED,
                                )
                            }
                            return evaluation
                        }

                        override fun getMediaFormat(
                            format: Format,
                            codecMimeType: String,
                            codecMaxInputSize: Int,
                            codecOperatingRate: Float,
                        ): MediaFormat {
                            songs?.sourceFormat = format
                            prec?.sourceFormat = format
                            val mediaFormat = super.getMediaFormat(format, codecMimeType, codecMaxInputSize, codecOperatingRate)
                            val sourceBits = AudioDecoderPolicy.sourceBitDepth(format)
                            val requestedPcmEncoding: Int
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && codecMimeType != MimeTypes.AUDIO_RAW) {
                                val superRequestedFloat = mediaFormat.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                                    mediaFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                                val floatPipelineActive = audioOutputs != null && audioPass != null
                                val allowFloat = superRequestedFloat &&
                                    (floatPipelineActive || AudioDecoderPolicy.shouldRequestFloatForMediaCodec(format))
                                if (!allowFloat) {
                                    mediaFormat.setInteger(
                                        MediaFormat.KEY_PCM_ENCODING,
                                        AudioFormat.ENCODING_PCM_16BIT,
                                    )
                                }
                                requestedPcmEncoding = if (allowFloat) AudioFormat.ENCODING_PCM_FLOAT else AudioFormat.ENCODING_PCM_16BIT
                                codecConfiguredFloat = allowFloat
                            } else {
                                requestedPcmEncoding = if (mediaFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                    mediaFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                } else {
                                    AudioFormat.ENCODING_PCM_16BIT
                                }
                                codecConfiguredFloat = false
                            }
                            Timber.tag("AudioDecoder").i(
                                "getMediaFormat mime=%s sampleRate=%d channels=%d sourceBits=%s requestedPcmEncoding=%d",
                                format.sampleMimeType,
                                format.sampleRate,
                                format.channelCount,
                                sourceBits,
                                requestedPcmEncoding,
                            )
                            return mediaFormat
                        }

                        override fun onCodecInitialized(
                            name: String,
                            configuration: MediaCodecAdapter.Configuration,
                            initializedTimestampMs: Long,
                            initializationDurationMs: Long,
                        ) {
                            Timber.tag("AudioDecoder").i(
                                "onCodecInitialized codec=%s durationMs=%d",
                                name,
                                initializationDurationMs,
                            )
                            super.onCodecInitialized(name, configuration, initializedTimestampMs, initializationDurationMs)
                        }
                    },
                )
            }
        }.apply {
            setEnableDecoderFallback(true)
            setEnableAudioFloatOutput(true)
        }

    fun initializeLocalPlayer(
        context: Context,
        mediaSourceFactory: MediaSource.Factory,
        renderersFactoryProvider: (DjFilterAudioProcessor, CrossmixTransitionAudioProcessor, VarispeedEffectsAudioProcessor) -> DefaultRenderersFactory,
        loadControl: DefaultLoadControl,
        audioAttributes: AudioAttributes,
        analyticsListener: AnalyticsListener,
        audioEffectPlayerListener: Player.Listener,
    ): DjFilterAudioProcessor {
        val localDjFilter = DjFilterAudioProcessor()
        val localCrossmixProcessor = CrossmixTransitionAudioProcessor()
        val localVarispeed = VarispeedEffectsAudioProcessor(bypassLimiter = true)
        val createdPlayer =
            ExoPlayer
                .Builder(context.applicationContext)
                .setMediaSourceFactory(mediaSourceFactory)
                .setRenderersFactory(renderersFactoryProvider(localDjFilter, localCrossmixProcessor, localVarispeed))
                .setLoadControl(loadControl)
                .setTrackSelector(DefaultTrackSelector(context, SafeTrackSelectionFactory()))
                .setHandleAudioBecomingNoisy(false)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setAudioAttributes(
                    audioAttributes,
                    false,
                ).setSeekBackIncrementMs(5000)
                .setSeekForwardIncrementMs(5000)
                .build()
                .apply {
                    addAnalyticsListener(analyticsListener)
                    addListener(audioEffectPlayerListener)
                    setOffloadEnabled(false)
                }
        localPlayer = createdPlayer
        djFilterByPlayer[createdPlayer] = localDjFilter
        crossmixProcessorByPlayer[createdPlayer] = localCrossmixProcessor
        varispeedByPlayer[createdPlayer] = localVarispeed
        return localDjFilter
    }

    fun attachDeckController(
        service: MusicService,
        basePlayer: Player,
        localDjFilter: DjFilterAudioProcessor,
        localPlayerForwarder: DualForwardingPlayer,
    ): DualForwardingPlayer {
        val initialDualForwardingPlayer = DualForwardingPlayer(basePlayer)
        val initialDeck = ExoDeck(player = localPlayer, djFilter = localDjFilter)
        controller =
            ExoDeckController(
                service = service,
                initialDeck = initialDeck,
                dualForwardingPlayer = initialDualForwardingPlayer,
                localPlayerForwarder = localPlayerForwarder,
            )
        return initialDualForwardingPlayer
    }

    fun createLocalPlayerForwarder(): DualForwardingPlayer = DualForwardingPlayer(localPlayer)

    fun releaseReserveAndTransitionDecks() {
        if (isControllerInitialized) {
            (controller as? ExoDeckController)?.releaseReserveDeck()
            (controller as? ExoDeckController)?.releaseTransitionDeck()
        }
    }

    fun releasePlayer() {
        crossmixProcessorByPlayer.remove(player)
        if (isLocalPlayerInitialized) {
            varispeedByPlayer.remove(localPlayer)?.pinnedEffect = null
            releaseEqualizerFor(localPlayer)
        }
        player.release()
    }
}
