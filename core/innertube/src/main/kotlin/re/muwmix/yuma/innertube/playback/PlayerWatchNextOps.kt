/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.innertube.playback

import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import moe.rukamori.archivetune.innertube.InnerTube
import moe.rukamori.archivetune.innertube.models.PlaylistPanelVideoRenderer
import moe.rukamori.archivetune.innertube.models.ServerQueue
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.innertube.models.YouTubeClient.Companion.WEB_REMIX
import moe.rukamori.archivetune.innertube.models.getContinuation
import moe.rukamori.archivetune.innertube.models.response.GetQueueResponse
import moe.rukamori.archivetune.innertube.models.response.NextResponse
import moe.rukamori.archivetune.innertube.pages.NextPage
import moe.rukamori.archivetune.innertube.pages.NextResult

internal object PlayerWatchNextOps {
    const val MAX_GET_QUEUE_SIZE = 1000
    private const val WATCH_NEXT_TYPE_GET_QUEUE = "WATCH_NEXT_TYPE_GET_QUEUE"

    @OptIn(ExperimentalSerializationApi::class)
    private val lenientJson =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            coerceInputValues = true
        }

    suspend fun serverQueue(innerTube: InnerTube): Result<ServerQueue?> {
        if (!innerTube.currentAuthState().hasLoginCookie) {
            return Result.success(null)
        }
        return withContext(Dispatchers.IO) {
            try {
                val rawBody =
                    innerTube
                        .next(
                            client = WEB_REMIX,
                            videoId = null,
                            playlistId = null,
                            playlistSetVideoId = null,
                            index = null,
                            params = null,
                            continuation = null,
                            watchNextType = WATCH_NEXT_TYPE_GET_QUEUE,
                            enablePersistentPlaylistPanel = true,
                            isAudioOnly = true,
                            queueContextParams = "",
                        ).bodyAsText()
                val root = runCatching { lenientJson.parseToJsonElement(rawBody) as? JsonObject }.getOrNull()
                    ?: return@withContext Result.success(null)
                Result.success(parseServerQueue(root))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
        }
    }

    private fun parseServerQueue(root: JsonObject): ServerQueue? {
        val musicQueueRenderer =
            (root["contents"] as? JsonObject)
                ?.let { it["singleColumnMusicWatchNextResultsRenderer"] as? JsonObject }
                ?.let { it["tabbedRenderer"] as? JsonObject }
                ?.let { it["watchNextTabbedResultsRenderer"] as? JsonObject }
                ?.let { it["tabs"] as? JsonArray }
                ?.firstOrNull()
                ?.let { it as? JsonObject }
                ?.let { it["tabRenderer"] as? JsonObject }
                ?.let { it["content"] as? JsonObject }
                ?.let { it["musicQueueRenderer"] as? JsonObject }

        val playlistPanelRenderer =
            (musicQueueRenderer?.get("content") as? JsonObject)
                ?.let { it["playlistPanelRenderer"] as? JsonObject }
                ?: (root["continuationContents"] as? JsonObject)
                    ?.let { it["playlistPanelContinuation"] as? JsonObject }
                ?: return null

        val contents = playlistPanelRenderer["contents"] as? JsonArray ?: return null
        val tracks = ArrayList<SongItem>(contents.size)
        var selectedIndex = 0
        var hasSelected = false

        for (entry in contents) {
            val rendererElement = (entry as? JsonObject)?.get("playlistPanelVideoRenderer") ?: continue
            val renderer =
                runCatching {
                    lenientJson.decodeFromJsonElement<PlaylistPanelVideoRenderer>(rendererElement)
                }.getOrNull() ?: continue
            val song = NextPage.fromPlaylistPanelVideoRenderer(renderer) ?: continue
            if (!hasSelected && renderer.selected) {
                selectedIndex = tracks.size
                hasSelected = true
            }
            tracks.add(song)
        }

        if (tracks.isEmpty()) return null

        val watchedAtEpochSeconds =
            extractTimestampSeconds(playlistPanelRenderer)
                ?: musicQueueRenderer?.let(::extractTimestampSeconds)
                ?: extractTimestampSeconds(root)

        return ServerQueue(
            tracks = tracks,
            currentIndex = selectedIndex.coerceIn(tracks.indices),
            watchedAtEpochSeconds = watchedAtEpochSeconds,
        )
    }

    private fun extractTimestampSeconds(obj: JsonObject): Long? {
        val candidateKeys =
            listOf(
                "watchedAtEpochSeconds",
                "lastPlayedTimeSeconds",
                "lastWatchedTimeSec",
                "timestampSeconds",
                "timestampSec",
            )
        for (key in candidateKeys) {
            val value = obj[key]?.jsonPrimitive?.longOrNull
            if (value != null && value > 0L) return value
        }
        return null
    }

    suspend fun next(
        innerTube: InnerTube,
        endpoint: WatchEndpoint,
        continuation: String? = null,
        followAutomixPreview: Boolean = true,
    ): Result<NextResult> = runCatching {
        val response =
            innerTube
                .next(
                    WEB_REMIX,
                    endpoint.videoId,
                    endpoint.playlistId,
                    endpoint.playlistSetVideoId,
                    endpoint.index,
                    endpoint.params,
                    continuation,
                ).body<NextResponse>()
        val playlistPanelRenderer =
            response.continuationContents?.playlistPanelContinuation
                ?: response.contents.singleColumnMusicWatchNextResultsRenderer
                    ?.tabbedRenderer
                    ?.watchNextTabbedResultsRenderer
                    ?.tabs
                    ?.get(0)
                    ?.tabRenderer
                    ?.content
                    ?.musicQueueRenderer
                    ?.content
                    ?.playlistPanelRenderer!!
        val title =
            response.contents.singleColumnMusicWatchNextResultsRenderer
                ?.tabbedRenderer
                ?.watchNextTabbedResultsRenderer
                ?.tabs
                ?.get(0)
                ?.tabRenderer
                ?.content
                ?.musicQueueRenderer
                ?.header
                ?.musicQueueHeaderRenderer
                ?.subtitle
                ?.runs
                ?.firstOrNull()
                ?.text
        val items =
            playlistPanelRenderer.contents.mapNotNull { content ->
                content.playlistPanelVideoRenderer
                    ?.let(NextPage::fromPlaylistPanelVideoRenderer)
                    ?.let { it to content.playlistPanelVideoRenderer.selected }
            }
        val songs = items.map { it.first }
        val currentIndex = items.indexOfFirst { it.second }.takeIf { it != -1 }

        if (followAutomixPreview) {
            playlistPanelRenderer.contents
                .lastOrNull()
                ?.automixPreviewVideoRenderer
                ?.content
                ?.automixPlaylistVideoRenderer
                ?.navigationEndpoint
                ?.watchPlaylistEndpoint
                ?.let { watchPlaylistEndpoint ->
                    return@runCatching next(innerTube, watchPlaylistEndpoint).getOrThrow().let { result ->
                        result.copy(
                            title = title,
                            items = songs + result.items,
                            lyricsEndpoint =
                                response.contents.singleColumnMusicWatchNextResultsRenderer
                                    ?.tabbedRenderer
                                    ?.watchNextTabbedResultsRenderer
                                    ?.tabs
                                    ?.getOrNull(1)
                                    ?.tabRenderer
                                    ?.endpoint
                                    ?.browseEndpoint,
                            relatedEndpoint =
                                response.contents.singleColumnMusicWatchNextResultsRenderer
                                    ?.tabbedRenderer
                                    ?.watchNextTabbedResultsRenderer
                                    ?.tabs
                                    ?.getOrNull(2)
                                    ?.tabRenderer
                                    ?.endpoint
                                    ?.browseEndpoint,
                            currentIndex = currentIndex,
                            endpoint = watchPlaylistEndpoint,
                        )
                    }
                }
        }
        NextResult(
            title = title,
            items = songs,
            currentIndex = currentIndex,
            lyricsEndpoint =
                response.contents.singleColumnMusicWatchNextResultsRenderer
                    ?.tabbedRenderer
                    ?.watchNextTabbedResultsRenderer
                    ?.tabs
                    ?.getOrNull(1)
                    ?.tabRenderer
                    ?.endpoint
                    ?.browseEndpoint,
            relatedEndpoint =
                response.contents.singleColumnMusicWatchNextResultsRenderer
                    ?.tabbedRenderer
                    ?.watchNextTabbedResultsRenderer
                    ?.tabs
                    ?.getOrNull(2)
                    ?.tabRenderer
                    ?.endpoint
                    ?.browseEndpoint,
            continuation = playlistPanelRenderer.continuations?.getContinuation(),
            endpoint = endpoint,
        )
    }

    suspend fun queue(
        innerTube: InnerTube,
        videoIds: List<String>? = null,
        playlistId: String? = null,
    ): Result<List<SongItem>> = runCatching {
        if (videoIds != null) {
            assert(videoIds.size <= MAX_GET_QUEUE_SIZE)
        }
        innerTube
            .getQueue(WEB_REMIX, videoIds, playlistId)
            .body<GetQueueResponse>()
            .queueDatas
            .mapNotNull {
                it.content.playlistPanelVideoRenderer?.let { renderer ->
                    NextPage.fromPlaylistPanelVideoRenderer(renderer)
                }
            }
    }
}
