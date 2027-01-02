/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.edit
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.hilt.android.HiltAndroidApp
import re.muwmix.yuma.app.init.createAppImageLoader
import re.muwmix.yuma.app.init.initializeDeferredAsync
import re.muwmix.yuma.auth.YumaAuthLogger
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import re.muwmix.yuma.addons.AddonHttpClients
import re.muwmix.yuma.canvas.ArchiveTuneCanvas
import re.muwmix.yuma.canvas.CanvasHttpClients
import re.muwmix.yuma.canvas.SpotifyCanvasProvider
import re.muwmix.yuma.cipher.CipherBootstrap
import re.muwmix.yuma.cipher.CipherEngineType
import re.muwmix.yuma.constants.*
import re.muwmix.yuma.innertube.PlaybackAuthState
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.YouTubeLocale
import re.muwmix.yuma.innertube.network.AuthSessionStore
import re.muwmix.yuma.innertube.network.InnerTubeHttpClients
import re.muwmix.yuma.kugou.KuGou
import re.muwmix.yuma.lastfm.LastFM
import re.muwmix.yuma.lrclib.LrcLib
import re.muwmix.yuma.lyrics.language.Romanizer
import re.muwmix.yuma.moriextractor.StreamingExtractionManager
import re.muwmix.yuma.network.SharedHttpClients
import re.muwmix.yuma.obfuscator.quickjs.youtubei.configureYoutubeiBaseClient
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.spotify.SpotifyGraphqlClient
import re.muwmix.yuma.spotify.SpotifyHashDiscovery
import re.muwmix.yuma.spotify.SpotifyHashRefresher
import re.muwmix.yuma.spotify.net.SpotifyHttpClients
import re.muwmix.yuma.spotify.sync.SpotifyTokenManager
import re.muwmix.yuma.unison.Unison
import re.muwmix.yuma.youlyplus.YouLyPlus
import re.muwmix.yuma.ui.player.CanvasArtworkPlaybackCache
import re.muwmix.yuma.ui.screens.settings.graphics.DeviceGraphicsClassifier
import re.muwmix.yuma.ui.theme.ArtworkPaletteRepository
import re.muwmix.yuma.utils.PreferenceStore
import re.muwmix.yuma.utils.ProxyAuth
import re.muwmix.yuma.utils.SyncUtils
import re.muwmix.yuma.utils.clearPlaybackAuthSession
import re.muwmix.yuma.utils.clearPlaybackWebAuthSession
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.potoken.BotGuardTokenGenerator
import timber.log.Timber
import java.io.File
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean

@HiltAndroidApp
class App :
    Application(),
    SingletonImageLoader.Factory {
    @Inject internal lateinit var syncUtils: dagger.Lazy<SyncUtils>
    @Inject lateinit var deviceGraphicsClassifier: DeviceGraphicsClassifier

    internal val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Volatile internal var isInitialized = false
    internal val didRunImageCacheTrim = AtomicBoolean(false)

    private fun currentProcessName(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            val pid = android.os.Process.myPid()
            val activityManager = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
            activityManager?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onCreate() {
        super.onCreate()
        val t0 = if (BuildConfig.DEBUG) re.muwmix.yuma.playback.PlaybackTiming.markProcessStart() else 0L
        if (BuildConfig.DEBUG) {
            re.muwmix.yuma.innertube.InnerTube.TimingHook.onRetry = { attempt, delayMs ->
                Timber.tag(re.muwmix.yuma.playback.PlaybackTiming.TAG).d(
                    "HTTP_RETRY attempt=$attempt delayMs=$delayMs tNs=${re.muwmix.yuma.playback.PlaybackTiming.nowNanos()}"
                )
            }
        }
        instance = this
        if (currentProcessName()?.endsWith(":crash") == true) {
            if (BuildConfig.DEBUG) {
                Timber.plant(Timber.DebugTree())
            }
            return
        }
        BotGuardTokenGenerator.initialize(this)
        PreferenceStore.start(this)
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
            Timber.tag(re.muwmix.yuma.playback.PlaybackTiming.TAG).d("PROCESS_START tNs=$t0")
        }
        try {
            Timber.plant(re.muwmix.yuma.utils.GlobalLogTree())
        } catch (_: Exception) {
        }
        re.muwmix.yuma.flaccore.FlacLogger.sink = { priority, tag, message ->
            re.muwmix.yuma.utils.GlobalLog.append(priority, tag, message)
        }
        re.muwmix.yuma.innertube.InnerTube.DiagnosticHook.onLog = { tag, message, isError ->
            if (isError) Timber.tag(tag).w(message) else Timber.tag(tag).d(message)
        }

        initializeCriticalSync()
        initializeDeferredAsync()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (currentProcessName()?.endsWith(":crash") == true) return
        ArtworkPaletteRepository.onTrimMemory(level)
        when (level) {
            TRIM_MEMORY_BACKGROUND,
            TRIM_MEMORY_UI_HIDDEN,
            TRIM_MEMORY_RUNNING_LOW,
            -> Romanizer.releaseKuromoji()
        }
        val memoryCache = SingletonImageLoader.get(this).memoryCache ?: return
        when (level) {
            TRIM_MEMORY_BACKGROUND -> memoryCache.clear()
            TRIM_MEMORY_UI_HIDDEN -> memoryCache.trimToSize(memoryCache.maxSize / 4)
            TRIM_MEMORY_RUNNING_LOW -> memoryCache.trimToSize(memoryCache.maxSize / 2)
        }
    }

    private fun initializeCriticalSync() {
        val baseHttp = SharedHttpClients.baseOkHttpClient
        InnerTubeHttpClients.configureBaseClient(baseHttp)
        StreamingExtractionManager.configureBaseClient(baseHttp)
        configureYoutubeiBaseClient(baseHttp)
        SpotifyHttpClients.configureBaseClient(baseHttp)
        CanvasHttpClients.configureBaseClient(baseHttp)
        LastFM.configureBaseClient(baseHttp)
        Unison.configureBaseClient(baseHttp)
        YouLyPlus.configureBaseClient(baseHttp)
        LrcLib.configureBaseClient(baseHttp)
        AddonHttpClients.configureBaseClient(baseHttp)
        AuthSessionStore.cookieRotation.logger = { isWarning, message ->
            YumaAuthLogger.log(isWarning, message)
        }
        ProxyAuth.init()
        CanvasArtworkPlaybackCache.init(this)
        CipherBootstrap.init(this, CipherEngineType.QUICKJS)
        ArchiveTuneCanvas.initialize(
            bearerToken = BuildConfig.CANVAS_BEARER_TOKEN,
            tidalToken = BuildConfig.CANVAS_TIDAL_TOKEN,
        )
        SpotifyCanvasProvider.initialize(
            provider = {
                SpotifyTokenManager.ensureToken(this)
                Spotify.accessToken
            },
            logger = { Timber.tag("SpotifyCanvas").d(it) },
        )

        val locale = Locale.getDefault()
        val languageTag = locale.toLanguageTag().replace("-Hant", "")
        val normalizedLanguage = when (locale.language) {
            "in" -> "id"
            "iw" -> "he"
            "ji" -> "yi"
            else -> locale.language
        }
        YouTube.locale = YouTubeLocale(
            gl = locale.country.takeIf { it in CountryCodeToName } ?: "US",
            hl = normalizedLanguage.takeIf { it in LanguageCodeToName }
                ?: languageTag.takeIf { it in LanguageCodeToName }
                ?: languageTag.substringBefore('-').takeIf { it in LanguageCodeToName }
                ?: "en",
        )
        if (languageTag == "zh-TW") KuGou.useTraditionalChinese = true
        LastFM.initialize(apiKey = BuildConfig.LASTFM_API_KEY, secret = BuildConfig.LASTFM_SECRET)
        Spotify.logger = { level, message ->
            val (tag, msg) =
                if (message.startsWith("[SpotifySync] ")) {
                    "SpotifySync" to message.removePrefix("[SpotifySync] ")
                } else {
                    "SpotifyPipeline" to message
                }
            when (level) {
                "D" -> Timber.tag(tag).d(msg)
                "W" -> Timber.tag(tag).w(msg)
                "E" -> Timber.tag(tag).e(msg)
                else -> Timber.tag(tag).i(msg)
            }
        }
        installSpotifyHashRefresher()
        YouTube.traceLogger = { message ->
            Timber.tag("ArtistItemsTrace").d(message)
        }
    }

    private fun installSpotifyHashRefresher() {
        val refresher =
            SpotifyHashRefresher(
                discovery =
                    SpotifyHashDiscovery(
                        fetch = { url -> SpotifyGraphqlClient.gqlClient.get(url) { header(HttpHeaders.Accept, "*/*") }.bodyAsText() },
                    ),
                store = File(filesDir, "spotify_gql_hashes.json"),
            )
        Spotify.hashRefresher = refresher
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = createAppImageLoader(context)

    companion object {
        lateinit var instance: App
            private set

        fun forgetAccount(
            context: Context,
            clearWebAuthSession: Boolean = true,
        ) {
            AuthSessionStore.onAccountBoundaryChanged("forget_account")
            AuthSessionStore.authState = PlaybackAuthState.EMPTY
            if (clearWebAuthSession) clearPlaybackWebAuthSession(context)
            CoroutineScope(Dispatchers.IO).launch {
                context.dataStore.edit { settings -> settings.clearPlaybackAuthSession() }
            }
        }
    }
}
