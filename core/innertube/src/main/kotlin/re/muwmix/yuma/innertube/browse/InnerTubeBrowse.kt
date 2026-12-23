/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.innertube.browse

import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import re.muwmix.yuma.innertube.models.YouTubeClient
import re.muwmix.yuma.innertube.models.YouTubeLocale
import re.muwmix.yuma.innertube.models.body.BrowseBody
import re.muwmix.yuma.innertube.models.body.GetQueueBody
import re.muwmix.yuma.innertube.models.body.GetSearchSuggestionsBody
import re.muwmix.yuma.innertube.models.body.GetTranscriptBody
import re.muwmix.yuma.innertube.models.body.NextBody
import re.muwmix.yuma.innertube.models.body.SearchBody
import re.muwmix.yuma.innertube.network.InnerTubeHttp
import re.muwmix.yuma.innertube.network.PlaybackAuthState
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalEncodingApi::class)
internal class InnerTubeBrowse(private val http: InnerTubeHttp) {
    suspend fun search(
        client: YouTubeClient,
        query: String? = null,
        params: String? = null,
        continuation: String? = null,
        useAccountContext: Boolean = true,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
        useLoginForBrowse: Boolean,
    ): HttpResponse = http.withRetry {
        http.client.post("search") {
            with(http) {
                ytClient(
                    client = client,
                    setLogin = useAccountContext && useLoginForBrowse,
                    authState = authState,
                    includeVisitorData = true,
                    locale = locale,
                )
            }
            setBody(
                SearchBody(
                    context =
                        client.toContext(
                            locale,
                            authState.visitorData,
                            if (useAccountContext && useLoginForBrowse) authState.dataSyncId else null,
                        ),
                    query = query,
                    params = params,
                ),
            )
            parameter("continuation", continuation)
            parameter("ctoken", continuation)
        }
    }

    suspend fun browse(
        client: YouTubeClient,
        browseId: String? = null,
        params: String? = null,
        continuation: String? = null,
        setLogin: Boolean = false,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
        useLoginForBrowse: Boolean,
    ): HttpResponse = http.withRetry {
        http.client.post("browse") {
            with(http) {
                ytClient(
                    client = client,
                    setLogin = setLogin || useLoginForBrowse,
                    authState = authState,
                    locale = locale,
                )
            }
            setBody(
                BrowseBody(
                    context =
                        client.toContext(
                            locale,
                            authState.visitorData,
                            if (setLogin || useLoginForBrowse) authState.dataSyncId else null,
                        ),
                    browseId = browseId,
                    params = params,
                    continuation = continuation,
                ),
            )
        }
    }

    suspend fun next(
        client: YouTubeClient,
        videoId: String? = null,
        playlistId: String? = null,
        playlistSetVideoId: String? = null,
        index: Int? = null,
        params: String? = null,
        continuation: String? = null,
        watchNextType: String? = null,
        enablePersistentPlaylistPanel: Boolean? = null,
        isAudioOnly: Boolean? = null,
        queueContextParams: String? = null,
        authState: PlaybackAuthState,
        queueLocale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post(client.requestApiUrl("next")) {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = queueLocale)
            }
            setBody(
                NextBody(
                    context = client.toContext(queueLocale, authState.visitorData, authState.dataSyncId),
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
                ),
            )
        }
    }

    suspend fun getSearchSuggestions(
        client: YouTubeClient,
        input: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("music/get_search_suggestions") {
            with(http) {
                ytClient(client, authState = authState, locale = locale)
            }
            setBody(
                GetSearchSuggestionsBody(
                    context = client.toContext(locale, authState.visitorData, null),
                    input = input,
                ),
            )
        }
    }

    suspend fun getQueue(
        client: YouTubeClient,
        videoIds: List<String>?,
        playlistId: String?,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("music/get_queue") {
            with(http) {
                ytClient(client, authState = authState, locale = locale)
            }
            setBody(
                GetQueueBody(
                    context = client.toContext(locale, authState.visitorData, null),
                    videoIds = videoIds,
                    playlistId = playlistId,
                ),
            )
        }
    }

    suspend fun getTranscript(
        client: YouTubeClient,
        videoId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("https://music.youtube.com/youtubei/v1/get_transcript") {
            parameter("key", "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX3")
            headers {
                append("Content-Type", "application/json")
            }
            setBody(
                GetTranscriptBody(
                    context = client.toContext(locale, null, null),
                    params =
                        Base64.Default.encode(
                            "\n${11.toChar()}$videoId".encodeToByteArray(),
                        ),
                ),
            )
        }
    }

    suspend fun getSwJsData(): HttpResponse = http.withRetry {
        http.client.get("https://music.youtube.com/sw.js_data")
    }
}
