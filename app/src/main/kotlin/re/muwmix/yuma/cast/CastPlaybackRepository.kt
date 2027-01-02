/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.cast

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

fun interface CastMediaItemResolver {
    fun resolveForCast(mediaItem: MediaItem): MediaItem
}

internal class CastResolvedMediaItemCache(
    resolvedMediaItem: MediaItem? = null,
) {
    private val resolutionMutex = Mutex()

    @Volatile
    private var resolvedMediaItem: MediaItem? = resolvedMediaItem

    suspend fun resolve(
        mediaItem: MediaItem,
        resolver: CastMediaItemResolver,
    ): MediaItem =
        resolvedMediaItem ?: resolutionMutex.withLock {
            resolvedMediaItem ?: resolver.resolveForCast(mediaItem).also { resolvedMediaItem = it }
        }
}

object CastMediaExtras {
    const val KEY_REQUEST_HEADERS = "re.muwmix.yuma.cast.REQUEST_HEADERS"
    const val KEY_USER_AGENT = "re.muwmix.yuma.cast.USER_AGENT"
}

interface CastPlaybackRepository {
    val screenState: StateFlow<CastScreenState>

    fun createPlayer(
        context: Context,
        localPlayer: Player,
        mediaItemResolver: CastMediaItemResolver,
    ): Player

    fun disconnect()

    fun setVolume(volume: Float)
}
