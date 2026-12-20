/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import re.muwmix.yuma.canvas.CanvasSource
import re.muwmix.yuma.canvas.models.CanvasArtwork
import re.muwmix.yuma.constants.ArchiveTuneCanvasKey
import re.muwmix.yuma.constants.CanvasSourceKey
import re.muwmix.yuma.ui.player.CanvasArtworkPlaybackCache
import re.muwmix.yuma.ui.player.resolveCanvasArtworkForPlayback
import re.muwmix.yuma.utils.rememberLowDataModeActive
import re.muwmix.yuma.utils.rememberPreference
import timber.log.Timber

private const val CanvasNetworkLookupDebounceMs = 350L

@Stable
class PlayerCanvasState internal constructor(
    val isCanvasEnabled: Boolean,
    artwork: CanvasArtwork?,
) {
    var artwork by mutableStateOf(artwork)
        internal set

    val primaryUrl: String?
        get() = artwork?.preferredAnimationUrl

    val fallbackUrl: String?
        get() = artwork?.let { it.videoUrl.takeIf { url -> url != it.preferredAnimationUrl } }
}

internal fun hasCanvasMetadata(songTitle: String?, artistName: String?): Boolean =
    !songTitle.isNullOrBlank() || !artistName.isNullOrBlank()

@Composable
fun rememberPlayerCanvasState(
    mediaId: String?,
    songTitle: String?,
    artistName: String?,
    suppressCanvas: Boolean = false,
): PlayerCanvasState {
    val (isCanvasEnabled) = rememberPreference(ArchiveTuneCanvasKey, defaultValue = true)
    val isLowDataModeBlocked = rememberLowDataModeActive()
    val (canvasSourcePreference) = rememberPreference(CanvasSourceKey, defaultValue = CanvasSource.ALL.name)
    val canvasSource = remember(canvasSourcePreference) { CanvasSource.fromPreference(canvasSourcePreference) }
    val effectiveCanvasEnabled = isCanvasEnabled && !suppressCanvas
    val canvasState = remember(mediaId, effectiveCanvasEnabled, canvasSource) {
        PlayerCanvasState(effectiveCanvasEnabled, null)
    }

    val hasMetadata = hasCanvasMetadata(songTitle, artistName)
    val currentTitle by rememberUpdatedState(songTitle)
    val currentArtist by rememberUpdatedState(artistName)

    LaunchedEffect(isCanvasEnabled, suppressCanvas, canvasSource, mediaId, hasMetadata, isLowDataModeBlocked) {
        Timber.tag("PlayerCanvas").d("Lookup trigger: isCanvasEnabled=$isCanvasEnabled, suppressCanvas=$suppressCanvas, source=$canvasSource, mediaId=$mediaId, title=$currentTitle, artist=$currentArtist")
        if (suppressCanvas) {
            canvasState.artwork = null
            Timber.tag("PlayerCanvas").d("Canvas suppressed by higher-priority YouTube video")
            return@LaunchedEffect
        }
        if (!isCanvasEnabled) {
            canvasState.artwork = null
            Timber.tag("PlayerCanvas").d("Canvas is disabled in settings (archiveTuneCanvas = false)")
            return@LaunchedEffect
        }
        if (mediaId.isNullOrBlank()) {
            canvasState.artwork = null
            Timber.tag("PlayerCanvas").d("mediaId is null or blank, skipping lookup")
            return@LaunchedEffect
        }
        if (canvasState.artwork != null && canvasSource.accepts(canvasState.artwork?.source)) {
            return@LaunchedEffect
        }

        val cached =
            withContext(Dispatchers.IO) {
                CanvasArtworkPlaybackCache.get(mediaId = mediaId, source = canvasSource)
            }
        if (cached != null) {
            Timber.tag("PlayerCanvas").d("Cache hit for $mediaId: primaryUrl=${cached.preferredAnimationUrl}, fallbackUrl=${cached.videoUrl}")
            canvasState.artwork = cached
            return@LaunchedEffect
        }

        if (!hasMetadata) {
            canvasState.artwork = null
            Timber.tag("PlayerCanvas").d("Metadata missing for $mediaId, waiting for metadata...")
            return@LaunchedEffect
        }

        canvasState.artwork = null
        if (!isLowDataModeBlocked) {
            delay(CanvasNetworkLookupDebounceMs)
        }
        Timber.tag("PlayerCanvas").d("Cache miss, resolving for '$currentTitle' by '$currentArtist' (mediaId=$mediaId, source=$canvasSource, allowNetwork=${!isLowDataModeBlocked})...")
        val resolved =
            resolveCanvasArtworkForPlayback(
                mediaId = mediaId,
                songTitleRaw = currentTitle ?: "",
                artistNameRaw = currentArtist ?: "",
                storefront = "us",
                requireVertical = false,
                allowNetwork = !isLowDataModeBlocked,
                source = canvasSource,
            )
        Timber.tag("PlayerCanvas").i("Resolved result for $mediaId: ${if (resolved != null) "primaryUrl=${resolved.preferredAnimationUrl}, videoUrl=${resolved.videoUrl}" else "null"}")
        canvasState.artwork = resolved
    }

    return canvasState
}
