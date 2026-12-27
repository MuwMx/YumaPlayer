/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import re.muwmix.yuma.ui.theme.ArtworkPaletteRepository
import java.util.concurrent.atomic.AtomicLong

private val prewarmGeneration = AtomicLong(0L)

@Composable
internal fun PlayerPaletteExtractor(
    targetUrl: String?,
    trackUrl: String,
    nextUrl: String? = null,
    prevUrl: String? = null,
    onColorsExtracted: (vibrant: Int, darkMuted: Int, gradient: Int) -> Unit,
) {
    val context = LocalContext.current

    LaunchedEffect(targetUrl, trackUrl) {
        if (targetUrl == null) return@LaunchedEffect
        val bundle = ArtworkPaletteRepository.getCached(targetUrl)
            ?: ArtworkPaletteRepository.getOrLoad(context, targetUrl)
            ?: return@LaunchedEffect
        val colors = bundle.extractedColors
        onColorsExtracted(colors.vibrant, colors.darkMuted, colors.gradient)
    }

    LaunchedEffect(targetUrl, nextUrl, prevUrl) {
        val warmUrls = listOfNotNull(nextUrl, prevUrl)
            .filter { it.isNotBlank() && it != targetUrl }
            .distinct()
        if (warmUrls.isEmpty()) return@LaunchedEffect
        if (warmUrls.all { ArtworkPaletteRepository.getCached(it) != null }) return@LaunchedEffect
        val generation = prewarmGeneration.incrementAndGet()
        delay(150)
        ensureActive()
        if (generation != prewarmGeneration.get()) return@LaunchedEffect
        ArtworkPaletteRepository.prewarm(context, warmUrls)
    }
}
