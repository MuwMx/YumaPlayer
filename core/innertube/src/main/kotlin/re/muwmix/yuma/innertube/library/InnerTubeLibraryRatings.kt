/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.innertube.library

import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import re.muwmix.yuma.innertube.models.YouTubeClient
import re.muwmix.yuma.innertube.models.YouTubeLocale
import re.muwmix.yuma.innertube.models.body.LikeBody
import re.muwmix.yuma.innertube.models.body.SubscribeBody
import re.muwmix.yuma.innertube.network.InnerTubeHttp
import re.muwmix.yuma.innertube.network.PlaybackAuthState

internal class InnerTubeLibraryRatings(private val http: InnerTubeHttp) {
    suspend fun likeVideo(
        client: YouTubeClient,
        videoId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        val response =
            http.client.post("like/like") {
                with(http) {
                    ytClient(client, setLogin = true, authState = authState, locale = locale)
                }
                setBody(
                    LikeBody(
                        context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                        target = LikeBody.Target.VideoTarget(videoId),
                    ),
                )
            }
        with(http) {
            response.ensureNoInnertubeError("likeVideo($videoId)")
        }
    }

    suspend fun unlikeVideo(
        client: YouTubeClient,
        videoId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        val response =
            http.client.post("like/removelike") {
                with(http) {
                    ytClient(client, setLogin = true, authState = authState, locale = locale)
                }
                setBody(
                    LikeBody(
                        context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                        target = LikeBody.Target.VideoTarget(videoId),
                    ),
                )
            }
        with(http) {
            response.ensureNoInnertubeError("unlikeVideo($videoId)")
        }
    }

    suspend fun dislikeVideo(
        client: YouTubeClient,
        videoId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        val response =
            http.client.post("like/dislike") {
                with(http) {
                    ytClient(client, setLogin = true, authState = authState, locale = locale)
                }
                setBody(
                    LikeBody(
                        context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                        target = LikeBody.Target.VideoTarget(videoId),
                    ),
                )
            }
        with(http) {
            response.ensureNoInnertubeError("dislikeVideo($videoId)")
        }
    }

    suspend fun subscribeChannel(
        client: YouTubeClient,
        channelId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("subscription/subscribe") {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                SubscribeBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    channelIds = listOf(channelId),
                ),
            )
        }
    }

    suspend fun unsubscribeChannel(
        client: YouTubeClient,
        channelId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("subscription/unsubscribe") {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                SubscribeBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    channelIds = listOf(channelId),
                ),
            )
        }
    }

    suspend fun likePlaylist(
        client: YouTubeClient,
        playlistId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("like/like") {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                LikeBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    target = LikeBody.Target.PlaylistTarget(playlistId),
                ),
            )
        }
    }

    suspend fun unlikePlaylist(
        client: YouTubeClient,
        playlistId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("like/removelike") {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                LikeBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    target = LikeBody.Target.PlaylistTarget(playlistId),
                ),
            )
        }
    }
}
