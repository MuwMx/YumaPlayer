/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

@Composable
internal fun PrefetchAlbumNeighbors(
    carousel: SongCarousel?,
    radius: Int = 1,
) {
    if (carousel == null) return
    val context = LocalContext.current
    val imageLoader = remember(context) { context.imageLoader }

    LaunchedEffect(carousel, imageLoader, radius) {
        snapshotFlow {
            val currentStep = carousel.step
            carousel.slots
                .asSequence()
                .filter { abs(it.step - currentStep) in 1..radius }
                .sortedBy { abs(it.step - currentStep) }
                .mapNotNull { it.artworkUri?.trim()?.takeIf(String::isNotBlank) }
                .distinct()
                .toList()
        }
            .distinctUntilChanged()
            .collect { urls ->
                urls.forEach { url ->
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .memoryCacheKey(url)
                        .diskCacheKey(url)
                        .build()
                    imageLoader.enqueue(request)
                }
            }
    }
}
