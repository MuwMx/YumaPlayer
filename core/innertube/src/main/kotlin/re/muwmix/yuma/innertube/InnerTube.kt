/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.innertube

import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import re.muwmix.yuma.innertube.models.MediaInfo
import re.muwmix.yuma.innertube.models.YouTubeClient
import re.muwmix.yuma.innertube.models.YouTubeLocale
import re.muwmix.yuma.innertube.network.InnerTubeHttp
import re.muwmix.yuma.innertube.network.accountIdentityKey
import re.muwmix.yuma.innertube.playback.PlayerTrackingOps
import re.muwmix.yuma.innertube.proxy.RotatingProxySelector
import okhttp3.Dns
import java.net.Proxy
import java.util.Locale

/**
 * Facade providing access to InnerTube endpoints.
 * Dispatches to specialized network delegates.
 */
class InnerTube internal constructor(
    internal val http: InnerTubeHttp,
) {
    constructor() : this(InnerTubeHttp())

    private val playback = InnerTubePlayback(http)
    private val browseDelegate = InnerTubeBrowse(http)
    private val library = InnerTubeLibrary(http)
    private val account = InnerTubeAccount(http)

    object TimingHook {
        var onRetry: ((attempt: Int, delayMs: Long) -> Unit)?
            get() = InnerTubeHttp.TimingHook.onRetry
            set(value) { InnerTubeHttp.TimingHook.onRetry = value }
    }

    object DiagnosticHook {
        @Volatile
        var onLog: ((tag: String, message: String, isError: Boolean) -> Unit)? = null
    }

    private fun emitDiagnosticLog(tag: String, message: String, isError: Boolean) {
        runCatching { DiagnosticHook.onLog?.invoke(tag, message, isError) }
    }

    var locale = YouTubeLocale(gl = Locale.getDefault().country, hl = Locale.getDefault().toLanguageTag())
    private val queueLocale = YouTubeLocale(gl = "US", hl = "en")

    @Volatile
    private var authState: PlaybackAuthState = PlaybackAuthState.EMPTY

    private val visitorDataMutex = Mutex()
    internal var onVisitorDataResolved: ((String) -> Unit)? = null

    var visitorData: String?
        get() = authState.visitorData
        set(value) { authState = authState.copy(visitorData = value).normalized() }
    var dataSyncId: String?
        get() = authState.dataSyncId
        set(value) { authState = authState.copy(dataSyncId = value).normalized() }
    val delegatedSessionId: String? get() = authState.delegatedSessionId
    var poToken: String?
        get() = authState.poToken
        set(value) { authState = authState.copy(poToken = value).normalized() }
    var cookie: String?
        get() = authState.cookie
        set(value) { authState = authState.copy(cookie = value).normalized() }

    var proxy: Proxy?
        get() = http.proxy
        set(value) { http.proxy = value }
    var proxyUsername: String?
        get() = http.proxyUsername
        set(value) { http.proxyUsername = value }
    var proxyPassword: String?
        get() = http.proxyPassword
        set(value) { http.proxyPassword = value }
    internal var proxySelector: RotatingProxySelector?
        get() = http.proxySelector
        set(value) { http.proxySelector = value }
    var dns: Dns
        get() = http.dns
        set(value) { http.dns = value }

    var useLoginForBrowse: Boolean = false

    fun currentAuthState(): PlaybackAuthState = authState
    fun applyAuthState(value: PlaybackAuthState) { authState = value.normalized() }

    suspend fun ensureVisitorData(forceRefresh: Boolean = false): String? {
        val current = authState
        if (!forceRefresh && (current.cookie != null || !current.visitorData.isNullOrBlank())) {
            return current.visitorData
        }
        return visitorDataMutex.withLock {
            val rechecked = authState
            if (!forceRefresh && (rechecked.cookie != null || !rechecked.visitorData.isNullOrBlank())) {
                return@withLock rechecked.visitorData
            }
            val fetched =
                PlayerTrackingOps
                    .visitorData(this)
                    .onFailure { e ->
                        emitDiagnosticLog(
                            tag = "InnerTube",
                            message = "visitorData fetch failed error=${e::class.simpleName}:${e.message?.take(120)}",
                            isError = true,
                        )
                    }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
            if (fetched != null) {
                visitorData = fetched
                onVisitorDataResolved?.invoke(fetched)
            }
            fetched
        }
    }

    // Browse / Search / Queue
    suspend fun search(
        client: YouTubeClient,
        query: String? = null,
        params: String? = null,
        continuation: String? = null,
        useAccountContext: Boolean = true,
        localeOverride: YouTubeLocale? = null,
    ): HttpResponse {
        ensureVisitorData()
        val initialAuth = currentAuthState()
        val mode = if (useAccountContext && useLoginForBrowse && !initialAuth.cookie.isNullOrBlank()) "auth" else "guest"
        val resolvedLocale = localeOverride ?: locale

        suspend fun perform(auth: PlaybackAuthState): HttpResponse =
            browseDelegate.search(
                client = client,
                query = query,
                params = params,
                continuation = continuation,
                useAccountContext = useAccountContext,
                authState = auth,
                locale = resolvedLocale,
                useLoginForBrowse = useLoginForBrowse,
            )

        suspend fun attempt(auth: PlaybackAuthState): HttpResponse = try {
            perform(auth).also { response ->
                val visitorLen = auth.visitorData?.length ?: 0
                val hasVisitorData = !auth.visitorData.isNullOrBlank()
                emitDiagnosticLog(
                    tag = "InnerTube",
                    message = "search mode=$mode client=${client.clientName} hasVisitorData=$hasVisitorData visitorDataLen=$visitorLen status=${response.status.value}",
                    isError = false,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val visitorLen = auth.visitorData?.length ?: 0
            val hasVisitorData = !auth.visitorData.isNullOrBlank()
            emitDiagnosticLog(
                tag = "InnerTube",
                message = "search mode=$mode client=${client.clientName} hasVisitorData=$hasVisitorData visitorDataLen=$visitorLen error=${e::class.simpleName}:${e.message?.take(120)}",
                isError = true,
            )
            throw e
        }

        if (mode == "auth") {
            return http.withAuthRetry(
                endpointPath = "search",
                authStateProvider = ::currentAuthState,
                clientName = client.clientName,
                mode = mode,
            ) { auth -> attempt(auth) }
        }

        return try {
            attempt(initialAuth)
        } catch (e: ClientRequestException) {
            if (e.response.status.value != 403) throw e
            val refreshed = ensureVisitorData(forceRefresh = true)
            if (refreshed.isNullOrBlank()) {
                emitDiagnosticLog(
                    tag = "InnerTube",
                    message = "search mode=$mode client=${client.clientName} 403 visitorData refresh failed",
                    isError = true,
                )
                throw e
            }
            emitDiagnosticLog(
                tag = "InnerTube",
                message = "search mode=$mode client=${client.clientName} 403 refreshed visitorDataLen=${refreshed.length}",
                isError = true,
            )
            attempt(currentAuthState())
        }
    }

    suspend fun browse(
        client: YouTubeClient,
        browseId: String? = null,
        params: String? = null,
        continuation: String? = null,
        setLogin: Boolean = false,
    ): HttpResponse {
        ensureVisitorData()
        val auth = currentAuthState()
        val mode = if ((setLogin || useLoginForBrowse) && !auth.cookie.isNullOrBlank()) "auth" else "guest"
        val visitorLen = auth.visitorData?.length ?: 0
        val hasVisitorData = !auth.visitorData.isNullOrBlank()
        suspend fun perform(state: PlaybackAuthState): HttpResponse =
            try {
                browseDelegate.browse(
                    client = client,
                    browseId = browseId,
                    params = params,
                    continuation = continuation,
                    setLogin = setLogin,
                    authState = state,
                    locale = locale,
                    useLoginForBrowse = useLoginForBrowse,
                ).also { response ->
                    emitDiagnosticLog(
                        tag = "InnerTube",
                        message = "browse mode=$mode client=${client.clientName} browseId=${browseId ?: "-"} hasVisitorData=$hasVisitorData visitorDataLen=$visitorLen status=${response.status.value}",
                        isError = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                emitDiagnosticLog(
                    tag = "InnerTube",
                    message = "browse mode=$mode client=${client.clientName} browseId=${browseId ?: "-"} hasVisitorData=$hasVisitorData visitorDataLen=$visitorLen error=${e::class.simpleName}:${e.message?.take(120)}",
                    isError = true,
                )
                throw e
            }
        return if (mode == "auth") {
            http.withAuthRetry(
                endpointPath = "browse",
                authStateProvider = ::currentAuthState,
                clientName = client.clientName,
                mode = mode,
            ) { state -> perform(state) }
        } else {
            perform(auth)
        }
    }

    suspend fun next(
        client: YouTubeClient,
        videoId: String?,
        playlistId: String?,
        playlistSetVideoId: String?,
        index: Int?,
        params: String?,
        continuation: String? = null,
        watchNextType: String? = null,
        enablePersistentPlaylistPanel: Boolean? = null,
        isAudioOnly: Boolean? = null,
        queueContextParams: String? = null,
    ): HttpResponse {
        ensureVisitorData()
        return browseDelegate.next(
            client = client,
            videoId = videoId,
            playlistId = playlistId,
            playlistSetVideoId = playlistSetVideoId,
            index = index,
            params = params,
            continuation = continuation,
            watchNextType = watchNextType,
            enablePersistentPlaylistPanel = enablePersistentPlaylistPanel,
            isAudioOnly = isAudioOnly,
            queueContextParams = queueContextParams,
            authState = currentAuthState(),
            queueLocale = queueLocale,
        )
    }

    suspend fun getSearchSuggestions(client: YouTubeClient, input: String): HttpResponse {
        ensureVisitorData()
        return browseDelegate.getSearchSuggestions(client, input, currentAuthState(), locale)
    }

    suspend fun getQueue(client: YouTubeClient, videoIds: List<String>?, playlistId: String?) =
        browseDelegate.getQueue(client, videoIds, playlistId, currentAuthState(), locale)

    suspend fun getTranscript(client: YouTubeClient, videoId: String) =
        browseDelegate.getTranscript(client, videoId, currentAuthState(), locale)

    suspend fun getSwJsData() = browseDelegate.getSwJsData()

    // Playback & Telemetry
    suspend fun player(
        client: YouTubeClient,
        videoId: String,
        playlistId: String?,
        signatureTimestamp: Int?,
        poToken: String? = null,
        setLogin: Boolean = true,
        authState: PlaybackAuthState = currentAuthState(),
    ) = playback.player(
        client = client,
        videoId = videoId,
        playlistId = playlistId,
        signatureTimestamp = signatureTimestamp,
        poToken = poToken,
        setLogin = setLogin,
        authState = authState,
        locale = locale,
    )

    suspend fun registerPlayback(
        url: String,
        cpn: String,
        playlistId: String?,
        client: YouTubeClient = YouTubeClient.WEB_REMIX,
        authState: PlaybackAuthState = currentAuthState(),
    ) = playback.registerPlayback(
        url = url,
        cpn = cpn,
        playlistId = playlistId,
        client = client,
        authState = authState,
        locale = locale,
        authStateProvider = authStateProviderFor(authState),
    )

    suspend fun pingAtr(
        url: String,
        cpn: String,
        client: YouTubeClient = YouTubeClient.WEB_REMIX,
        authState: PlaybackAuthState = currentAuthState(),
    ) = playback.pingAtr(
        url = url,
        cpn = cpn,
        client = client,
        authState = authState,
        authStateProvider = authStateProviderFor(authState),
    )

    suspend fun pingWatchtime(
        url: String,
        cpn: String,
        seconds: Long,
        final: Boolean = false,
        client: YouTubeClient = YouTubeClient.WEB_REMIX,
        authState: PlaybackAuthState = currentAuthState(),
    ) = playback.pingWatchtime(
        url = url,
        cpn = cpn,
        seconds = seconds,
        final = final,
        client = client,
        authState = authState,
        locale = locale,
        authStateProvider = authStateProviderFor(authState),
    )

    // Account
    suspend fun accountMenu(client: YouTubeClient) =
        account.accountMenu(client, ::currentAuthState, locale)

    suspend fun accountChannels(client: YouTubeClient) =
        account.accountChannels(client, ::currentAuthState, locale)

    suspend fun resolveUrl(client: YouTubeClient, url: String) =
        account.resolveUrl(client, url, currentAuthState(), locale)

    suspend fun browseChannel(client: YouTubeClient, browseId: String) =
        account.browseChannel(client, browseId, currentAuthState(), locale)

    // Library
    suspend fun likeVideo(client: YouTubeClient, videoId: String) =
        library.likeVideo(client, videoId, currentAuthState(), locale)

    suspend fun unlikeVideo(client: YouTubeClient, videoId: String) =
        library.unlikeVideo(client, videoId, currentAuthState(), locale)

    suspend fun dislikeVideo(client: YouTubeClient, videoId: String) =
        library.dislikeVideo(client, videoId, currentAuthState(), locale)

    suspend fun subscribeChannel(client: YouTubeClient, channelId: String) =
        library.subscribeChannel(client, channelId, currentAuthState(), locale)

    suspend fun unsubscribeChannel(client: YouTubeClient, channelId: String) =
        library.unsubscribeChannel(client, channelId, currentAuthState(), locale)

    suspend fun likePlaylist(client: YouTubeClient, playlistId: String) =
        library.likePlaylist(client, playlistId, currentAuthState(), locale)

    suspend fun unlikePlaylist(client: YouTubeClient, playlistId: String) =
        library.unlikePlaylist(client, playlistId, currentAuthState(), locale)

    suspend fun addToPlaylist(client: YouTubeClient, playlistId: String, videoId: String) =
        library.addToPlaylist(client, playlistId, videoId, currentAuthState(), locale)

    suspend fun addSongsToPlaylist(client: YouTubeClient, playlistId: String, videoIds: List<String>) =
        library.addSongsToPlaylist(client, playlistId, videoIds, currentAuthState(), locale)

    suspend fun addPlaylistToPlaylist(client: YouTubeClient, playlistId: String, addPlaylistId: String) =
        library.addPlaylistToPlaylist(client, playlistId, addPlaylistId, currentAuthState(), locale)

    suspend fun removeFromPlaylist(client: YouTubeClient, playlistId: String, videoId: String, setVideoId: String) =
        library.removeFromPlaylist(client, playlistId, videoId, setVideoId, currentAuthState(), locale)

    suspend fun moveSongPlaylist(
        client: YouTubeClient,
        playlistId: String,
        setVideoId: String,
        successorSetVideoId: String?,
    ) = library.moveSongPlaylist(client, playlistId, setVideoId, successorSetVideoId, currentAuthState(), locale)

    suspend fun createPlaylist(client: YouTubeClient, title: String, videoIds: List<String> = emptyList()) =
        library.createPlaylist(client, title, videoIds, currentAuthState(), locale)

    suspend fun renamePlaylist(client: YouTubeClient, playlistId: String, name: String) =
        library.renamePlaylist(client, playlistId, name, currentAuthState(), locale)

    suspend fun deletePlaylist(client: YouTubeClient, playlistId: String) =
        library.deletePlaylist(client, playlistId, currentAuthState(), locale)

    suspend fun getMediaInfo(videoId: String): Result<MediaInfo> =
        MediaInfoResolver.getMediaInfo(this, videoId)

    private fun authStateProviderFor(fallback: PlaybackAuthState): () -> PlaybackAuthState = {
        val current = currentAuthState()
        if (accountIdentityKey(current) == accountIdentityKey(fallback)) current else fallback
    }
}
