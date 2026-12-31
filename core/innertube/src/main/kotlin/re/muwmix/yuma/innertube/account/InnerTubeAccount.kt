/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.innertube.account

import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import kotlinx.serialization.Serializable
import re.muwmix.yuma.innertube.models.Context
import re.muwmix.yuma.innertube.models.YouTubeClient
import re.muwmix.yuma.innertube.models.YouTubeLocale
import re.muwmix.yuma.innertube.models.body.AccountMenuBody
import re.muwmix.yuma.innertube.models.body.AccountsListBody
import re.muwmix.yuma.innertube.models.body.BrowseBody
import re.muwmix.yuma.innertube.network.InnerTubeHttp
import re.muwmix.yuma.innertube.network.PlaybackAuthState

@Serializable
private data class ResolveUrlBody(
    val context: Context,
    val url: String,
)

internal class InnerTubeAccount(private val http: InnerTubeHttp) {
    suspend fun accountMenu(
        client: YouTubeClient,
        authStateProvider: () -> PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse {
        suspend fun perform(authState: PlaybackAuthState): HttpResponse = http.withRetry {
            http.client.post("account/account_menu") {
                with(http) {
                    ytClient(client, setLogin = true, authState = authState, locale = locale)
                }
                setBody(AccountMenuBody(client.toContext(locale, authState.visitorData, authState.dataSyncId)))
            }
        }
        val initial = authStateProvider()
        return if (initial.hasLoginCookie) {
            http.withAuthRetry(
                endpointPath = "account/account_menu",
                authStateProvider = authStateProvider,
                clientName = client.clientName,
                mode = "auth",
                block = ::perform,
            )
        } else {
            perform(initial)
        }
    }

    suspend fun accountChannels(
        client: YouTubeClient,
        authStateProvider: () -> PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse {
        suspend fun perform(authState: PlaybackAuthState): HttpResponse = http.withRetry {
            val delegatedId = authState.delegatedSessionId
            val requestUrl = client.requestApiUrl("account/accounts_list")
            http.client.post(requestUrl) {
                with(http) {
                    ytClient(client, setLogin = true, authState = authState, locale = locale)
                }
                headers {
                    append("X-Goog-AuthUser", "0")
                    if (!delegatedId.isNullOrBlank()) {
                        append("X-Goog-PageId", delegatedId)
                    }
                }
                setBody(AccountsListBody(client.toContext(locale, authState.visitorData, authState.dataSyncId)))
            }
        }
        val initial = authStateProvider()
        return if (initial.hasLoginCookie) {
            http.withAuthRetry(
                endpointPath = "account/accounts_list",
                authStateProvider = authStateProvider,
                clientName = client.clientName,
                mode = "auth",
                block = ::perform,
            )
        } else {
            perform(initial)
        }
    }

    suspend fun resolveUrl(
        client: YouTubeClient,
        url: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post(client.requestApiUrl("navigation/resolve_url")) {
            with(http) {
                ytClient(client, setLogin = false, authState = authState, locale = locale)
            }
            setBody(ResolveUrlBody(client.toContext(locale, authState.visitorData, null), url))
        }
    }

    suspend fun browseChannel(
        client: YouTubeClient,
        browseId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post(client.requestApiUrl("browse")) {
            with(http) {
                ytClient(client, setLogin = false, authState = authState, locale = locale)
            }
            setBody(
                BrowseBody(
                    context = client.toContext(locale, authState.visitorData, null),
                    browseId = browseId,
                    params = null,
                    continuation = null,
                ),
            )
        }
    }
}
