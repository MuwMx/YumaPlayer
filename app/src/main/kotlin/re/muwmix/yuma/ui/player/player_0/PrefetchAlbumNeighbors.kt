/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.error
import coil3.request.placeholder
import coil3.size.Precision
import coil3.size.Scale
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val ImmersiveCoverAspectRatio = 0.75f

internal fun computeCoverTargetSize(
    widthPx: Int,
    fallbackScreenWidthPx: Int,
    aspectRatio: Float = ImmersiveCoverAspectRatio,
): Pair<Int, Int> {
    val safeWidthPx = (if (widthPx > 0) widthPx else fallbackScreenWidthPx).coerceAtLeast(1)
    val safeAspectRatio = aspectRatio.takeIf { it.isFinite() && it > 0f } ?: ImmersiveCoverAspectRatio
    val targetHeightPx = (safeWidthPx / safeAspectRatio).roundToInt().coerceAtLeast(1)
    return safeWidthPx to targetHeightPx
}

internal fun buildCoverImageRequest(
    context: Context,
    url: String?,
    targetWidthPx: Int,
    targetHeightPx: Int,
    holdOverUrl: String? = null,
    placeholderResId: Int? = null,
    errorResId: Int? = placeholderResId,
): ImageRequest = ImageRequest.Builder(context)
    .data(url)
    .size(targetWidthPx, targetHeightPx)
    .scale(Scale.FILL)
    .precision(Precision.INEXACT)
    .apply {
        if (placeholderResId != null) {
            placeholder(placeholderResId)
        }
        if (errorResId != null) {
            error(errorResId)
        }
        if (url != null) {
            memoryCacheKey(url)
            diskCacheKey(url)
        }
        if (holdOverUrl != null && holdOverUrl != url) {
            placeholderMemoryCacheKey(holdOverUrl)
        }
    }
    .build()

@OptIn(FlowPreview::class)
@Composable
internal fun PrefetchAlbumNeighbors(
    carousel: SongCarousel?,
    widthPx: Int = 0,
    aspectRatio: Float = ImmersiveCoverAspectRatio,
    radius: Int = 1,
) {
    if (carousel == null) return
    val context = LocalContext.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val imageLoader = remember(context) { context.imageLoader }
    val fallbackScreenWidthPx = with(density) { configuration.screenWidthDp.dp.roundToPx() }
    val (targetWidthPx, targetHeightPx) = remember(widthPx, fallbackScreenWidthPx, aspectRatio) {
        computeCoverTargetSize(
            widthPx = widthPx,
            fallbackScreenWidthPx = fallbackScreenWidthPx,
            aspectRatio = aspectRatio,
        )
    }

    LaunchedEffect(carousel, imageLoader, radius, targetWidthPx, targetHeightPx) {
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
            .debounce(250L)
            .collect { urls ->
                urls.forEach { url ->
                    val request = buildCoverImageRequest(
                        context = context,
                        url = url,
                        targetWidthPx = targetWidthPx,
                        targetHeightPx = targetHeightPx,
                    )
                    imageLoader.enqueue(request)
                }
            }
    }
}
