/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:Suppress("DEPRECATION")

package moe.rukamori.archivetune.playback.engine

import moe.rukamori.archivetune.playback.engine.*

import android.content.Context
import android.media.AudioFormat
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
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
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import moe.rukamori.archivetune.audiodsp.AudioDeck
import moe.rukamori.archivetune.audiodsp.CrossfadeTarget
import moe.rukamori.archivetune.audiodsp.CustomEqualizerAudioProcessor
import moe.rukamori.archivetune.audiodsp.DeckController
import moe.rukamori.archivetune.audiodsp.DjFilterAudioProcessor
import moe.rukamori.archivetune.audiodsp.DualForwardingPlayer
import moe.rukamori.archivetune.audiodsp.DualPlayerRoleHolder
import moe.rukamori.archivetune.audiodsp.EightDAudioProcessor
import moe.rukamori.archivetune.audiodsp.LoudnessAudioProcessor
import moe.rukamori.archivetune.audiodsp.ReverbAudioProcessor
import moe.rukamori.archivetune.audiodsp.SpatialAudioProcessor
import moe.rukamori.archivetune.audiodsp.StageAudioProcessor
import moe.rukamori.archivetune.extensions.setOffloadEnabled
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.playback.PlaybackConstants
import moe.rukamori.archivetune.playback.audio.AudioDecoderPolicy
import moe.rukamori.archivetune.playback.audio.AudioOutputs
import moe.rukamori.archivetune.playback.audio.PrecisionSink
import moe.rukamori.archivetune.playback.audio.StreamInspector
import moe.rukamori.archivetune.playback.audio.pass.AudioPass
import moe.rukamori.archivetune.playback.audio.pass.PassRouterSink
import moe.rukamori.archivetune.playback.audio.pass.PassSink
import moe.rukamori.archivetune.playback.crossmix.CrossmixClockSink
import moe.rukamori.archivetune.playback.crossmix.CrossmixTransitionAudioProcessor
import moe.rukamori.archivetune.playback.engine.flacCacheKey
import moe.rukamori.archivetune.playback.engine.flacStreamCacheKey
import moe.rukamori.archivetune.playback.engine.ytStreamCacheKey
import moe.rukamori.archivetune.constants.PlaybackSource
import moe.rukamori.archivetune.moriextractor.StreamingExtractionManager
import moe.rukamori.archivetune.playback.resolvers.StreamUrlCache
import moe.rukamori.archivetune.utils.StreamUrlCache as YouTubeStreamUrlCache
import moe.rukamori.archivetune.utils.AuthScopedCacheValue
import moe.rukamori.archivetune.utils.ProxyAuth
import moe.rukamori.archivetune.utils.StreamClientUtils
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
            bearerToken = moe.rukamori.archivetune.BuildConfig.EXTRACTOR_BEARER,
        )
    }

    fun djFilterFor(player: ExoPlayer?): DjFilterAudioProcessor? = player?.let { djFilterByPlayer[it] }

    fun crossmixProcessorFor(player: Player?): CrossmixTransitionAudioProcessor? = player?.let { crossmixProcessorByPlayer[it] }

    fun resetDjFilters(vararg players: ExoPlayer?) {
        for (player in players) {
            djFilterFor(player)?.clearAutomation()
        }
    }

    fun removeDjFilterFromLocalPlayer() {
        runCatching { djFilterByPlayer.remove(localPlayer) }
    }

    fun transferAudioEffects(to: ExoPlayer, listener: Player.Listener) {
        localPlayer.removeListener(listener)
        to.addListener(listener)
    }

    private var lastEffectiveOffloadEnabled: Boolean? = null

    fun updateAudioOffload(enabled: Boolean, crossfadeEnabled: Boolean, passEngaged: Boolean = false) {
        val effectiveEnabled = enabled && !crossfadeEnabled && !passEngaged
        if (lastEffectiveOffloadEnabled == effectiveEnabled) return
        lastEffectiveOffloadEnabled = effectiveEnabled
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
            ).setPrioritizeTimeOverSizeThresholds(true)
            .build()

    fun createCrossfadeLoadControl(): DefaultLoadControl =
        DefaultLoadControl
            .Builder()
            .setBufferDurationsMs(
                PlaybackConstants.CROSSFADE_MIN_BUFFER_MS,
                PlaybackConstants.CROSSFADE_MAX_BUFFER_MS,
                PlaybackConstants.CROSSFADE_MIN_BUFFER_BEFORE_START_MS.toInt(),
                PlaybackConstants.CROSSFADE_MIN_BUFFER_BEFORE_START_MS.toInt(),
            ).setPrioritizeTimeOverSizeThresholds(true)
            .build()

    fun createRenderersFactory(
        context: Context,
        djFilter: DjFilterAudioProcessor,
        customEq: CustomEqualizerAudioProcessor? = null,
        stage: StageAudioProcessor? = null,
        spatial: SpatialAudioProcessor? = null,
        reverb: ReverbAudioProcessor? = null,
        loudness: LoudnessAudioProcessor? = null,
        eightD: EightDAudioProcessor? = null,
        audioOutputs: AudioOutputs? = null,
        audioPass: AudioPass? = null,
        crossmixProcessor: CrossmixTransitionAudioProcessor? = null,
        streamInspector: StreamInspector? = null,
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
                    .setEnableFloatOutput(audioOutputs != null && audioPass != null)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessorChain(
                        DefaultAudioSink.DefaultAudioProcessorChain(
                            *listOfNotNull(
                                djFilter,
                                customEq,
                                stage,
                                spatial,
                                reverb,
                                loudness,
                                eightD,
                                crossmixProcessor,
                            ).toTypedArray(),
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
                            val wantFloat = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                                codecInfo.codecMimeType != MimeTypes.AUDIO_RAW &&
                                newFormat.channelCount > 0 &&
                                newFormat.sampleRate > 0 &&
                                AudioDecoderPolicy.shouldRequestFloatForMediaCodec(newFormat) &&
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
                                val allowFloat = superRequestedFloat &&
                                    AudioDecoderPolicy.shouldRequestFloatForMediaCodec(format)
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
        }

    fun releaseReserveAndTransitionDecks() {
        if (isControllerInitialized) {
            (controller as? ExoDeckController)?.releaseReserveDeck()
            (controller as? ExoDeckController)?.releaseTransitionDeck()
        }
    }

    fun releasePlayer() {
        player.release()
    }
}
