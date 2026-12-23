// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.moodandgenres

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.BrowseEndpoint
import re.muwmix.yuma.innertube.pages.BrowseResult
import java.util.concurrent.ConcurrentHashMap

internal const val MoodAndGenresMaxArtworkCount = 3

private val moodAndGenresArtworkCache = ConcurrentHashMap<String, List<String>>()

internal fun buildMoodAndGenresArtworkCacheKey(endpoint: BrowseEndpoint): String =
    "${endpoint.browseId}:${endpoint.params.orEmpty()}"

internal fun cachedMoodAndGenresArtworks(endpoint: BrowseEndpoint): List<String>? =
    moodAndGenresArtworkCache[buildMoodAndGenresArtworkCacheKey(endpoint)]

internal suspend fun loadMoodAndGenresArtworks(endpoint: BrowseEndpoint): List<String> {
    val cacheKey = buildMoodAndGenresArtworkCacheKey(endpoint)
    moodAndGenresArtworkCache[cacheKey]?.let { cached -> return cached }

    val result =
        withContext(Dispatchers.IO) {
            YouTube.browse(endpoint.browseId, endpoint.params).getOrNull()
        }
    val artworks = result?.extractArtworkUrls().orEmpty()
    if (artworks.isNotEmpty()) {
        moodAndGenresArtworkCache[cacheKey] = artworks
    }
    return artworks
}

@Composable
internal fun rememberMoodAndGenresArtworks(endpoint: BrowseEndpoint?): List<String> {
    endpoint ?: return emptyList()

    val cacheKey = buildMoodAndGenresArtworkCacheKey(endpoint)
    return key(cacheKey) {
        var artworks by remember { mutableStateOf(cachedMoodAndGenresArtworks(endpoint).orEmpty()) }
        LaunchedEffect(cacheKey) {
            if (artworks.isEmpty()) {
                artworks = loadMoodAndGenresArtworks(endpoint)
            }
        }
        artworks
    }
}

private fun BrowseResult.extractArtworkUrls(): List<String> {
    val itemArtworks =
        items
            .flatMap { section -> section.items }
            .mapNotNull { item -> item.thumbnail?.takeIf(String::isNotBlank) }
    val fallbackArtwork = thumbnail?.takeIf(String::isNotBlank)
    return (itemArtworks + listOfNotNull(fallbackArtwork))
        .distinct()
        .take(MoodAndGenresMaxArtworkCount)
}
