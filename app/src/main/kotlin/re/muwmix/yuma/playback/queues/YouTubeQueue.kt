/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.queues

import androidx.media3.common.MediaItem
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.WatchEndpoint
import re.muwmix.yuma.models.MediaMetadata

class YouTubeQueue(
    internal var endpoint: WatchEndpoint,
    override val preloadItem: MediaMetadata? = null,
    internal val followAutomixPreview: Boolean = false,
    private val expandToFullQueueWhenAutoLoadMoreDisabled: Boolean = false,
) : Queue {
    private var continuation: String? = null

    // Serializes page fetches. The transition-driven pagination and the
    // shuffle expansion loop can both request the next page; without this
    // lock both could read the same continuation and append it twice.
    private val pagingMutex = Mutex()

    override val isAutomaticStream: Boolean
        get() = followAutomixPreview || (endpoint.playlistId?.startsWith("RD") == true)

    override suspend fun getInitialStatus(): Queue.Status {
        val nextResult =
            withContext(IO) {
                YouTube
                    .next(
                        endpoint = endpoint,
                        continuation = continuation,
                        followAutomixPreview = followAutomixPreview,
                    ).getOrThrow()
            }
        endpoint = nextResult.endpoint
        continuation = nextResult.continuation
        return Queue.Status(
            title = nextResult.title,
            items = nextResult.items.map { it.toMediaItem() },
            mediaItemIndex = nextResult.currentIndex ?: 0,
            originRoute = endpoint.playlistId?.let { "online_playlist/$it" },
        )
    }

    override fun hasNextPage(): Boolean = continuation != null

    override fun shouldExpandToFullQueueWhenAutoLoadMoreDisabled(): Boolean = expandToFullQueueWhenAutoLoadMoreDisabled

    override suspend fun nextPage(): List<MediaItem> =
        pagingMutex.withLock {
            val nextResult =
                withContext(IO) {
                    YouTube
                        .next(
                            endpoint = endpoint,
                            continuation = continuation,
                            followAutomixPreview = followAutomixPreview,
                        ).getOrThrow()
                }
            endpoint = nextResult.endpoint
            continuation = nextResult.continuation
            nextResult.items.map { it.toMediaItem() }
        }

    companion object {
        fun playlist(
            endpoint: WatchEndpoint,
            preloadItem: MediaMetadata? = null,
        ) = YouTubeQueue(
            endpoint = endpoint,
            preloadItem = preloadItem,
            expandToFullQueueWhenAutoLoadMoreDisabled = true,
        )

        fun radio(song: MediaMetadata) =
            YouTubeQueue(
                endpoint = WatchEndpoint(videoId = song.id),
                preloadItem = song,
                followAutomixPreview = true,
            )
    }
}
