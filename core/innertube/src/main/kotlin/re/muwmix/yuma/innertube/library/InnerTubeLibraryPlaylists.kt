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
import re.muwmix.yuma.innertube.models.body.Action
import re.muwmix.yuma.innertube.models.body.CreatePlaylistBody
import re.muwmix.yuma.innertube.models.body.EditPlaylistBody
import re.muwmix.yuma.innertube.models.body.PlaylistDeleteBody
import re.muwmix.yuma.innertube.network.InnerTubeHttp
import re.muwmix.yuma.innertube.network.PlaybackAuthState

internal class InnerTubeLibraryPlaylists(private val http: InnerTubeHttp) {
    suspend fun addToPlaylist(
        client: YouTubeClient,
        playlistId: String,
        videoId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("browse/edit_playlist") {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                EditPlaylistBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    playlistId = playlistId.removePrefix("VL"),
                    actions =
                        listOf(
                            Action.AddVideoAction(addedVideoId = videoId),
                        ),
                ),
            )
        }
    }

    suspend fun addSongsToPlaylist(
        client: YouTubeClient,
        playlistId: String,
        videoIds: List<String>,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("browse/edit_playlist") {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                EditPlaylistBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    playlistId = playlistId.removePrefix("VL"),
                    actions =
                        videoIds.map { videoId ->
                            Action.AddVideoAction(addedVideoId = videoId)
                        },
                ),
            )
        }
    }

    suspend fun addPlaylistToPlaylist(
        client: YouTubeClient,
        playlistId: String,
        addPlaylistId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("browse/edit_playlist") {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                EditPlaylistBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    playlistId = playlistId.removePrefix("VL"),
                    actions =
                        listOf(
                            Action.AddPlaylistAction(addedFullListId = addPlaylistId),
                        ),
                ),
            )
        }
    }

    suspend fun removeFromPlaylist(
        client: YouTubeClient,
        playlistId: String,
        videoId: String,
        setVideoId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("browse/edit_playlist") {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                EditPlaylistBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    playlistId = playlistId.removePrefix("VL"),
                    actions =
                        listOf(
                            Action.RemoveVideoAction(
                                removedVideoId = videoId,
                                setVideoId = setVideoId,
                            ),
                        ),
                ),
            )
        }
    }

    suspend fun moveSongPlaylist(
        client: YouTubeClient,
        playlistId: String,
        setVideoId: String,
        successorSetVideoId: String?,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("browse/edit_playlist") {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                EditPlaylistBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    playlistId = playlistId,
                    actions =
                        listOf(
                            Action.MoveVideoAction(
                                movedSetVideoIdSuccessor = successorSetVideoId,
                                setVideoId = setVideoId,
                            ),
                        ),
                ),
            )
        }
    }

    suspend fun createPlaylist(
        client: YouTubeClient,
        title: String,
        videoIds: List<String> = emptyList(),
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("playlist/create") {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                CreatePlaylistBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    title = title,
                    videoIds = videoIds,
                ),
            )
        }
    }

    suspend fun renamePlaylist(
        client: YouTubeClient,
        playlistId: String,
        name: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("browse/edit_playlist") {
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                EditPlaylistBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    playlistId = playlistId,
                    actions =
                        listOf(
                            Action.RenamePlaylistAction(
                                playlistName = name,
                            ),
                        ),
                ),
            )
        }
    }

    suspend fun deletePlaylist(
        client: YouTubeClient,
        playlistId: String,
        authState: PlaybackAuthState,
        locale: YouTubeLocale,
    ): HttpResponse = http.withRetry {
        http.client.post("playlist/delete") {
            println("deleting $playlistId")
            with(http) {
                ytClient(client, setLogin = true, authState = authState, locale = locale)
            }
            setBody(
                PlaylistDeleteBody(
                    context = client.toContext(locale, authState.visitorData, authState.dataSyncId),
                    playlistId = playlistId,
                ),
            )
        }
    }
}
