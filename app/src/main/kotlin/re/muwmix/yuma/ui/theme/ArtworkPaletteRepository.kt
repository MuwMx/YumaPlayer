/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.theme

import android.content.ComponentCallbacks2
import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.toArgb
import coil3.imageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap

const val PALETTE_FETCH_RESIZE_PX = 256
const val PALETTE_DECODE_SIZE_PX = 112
const val PALETTE_CACHE_MAX_SIZE = 96
const val PALETTE_TRIM_BACKGROUND_SIZE = 32

fun paletteCacheKey(url: String): String = "palette:$url"

@Immutable
data class ArtworkPaletteBundle(
    val seedColor: Int,
    val extractedColors: ExtractedColors,
)

object ArtworkPaletteRepository {
    private val cache = LruCache<String, ArtworkPaletteBundle>(PALETTE_CACHE_MAX_SIZE)
    private val inFlight = ConcurrentHashMap<String, Deferred<ArtworkPaletteBundle?>>()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun getCached(url: String): ArtworkPaletteBundle? {
        val normalizedUrl = url.trim()
        if (normalizedUrl.isEmpty()) return null
        return cache.get(normalizedUrl)
    }

    suspend fun getOrLoad(
        context: Context,
        url: String,
    ): ArtworkPaletteBundle? {
        val normalizedUrl = url.trim()
        if (normalizedUrl.isEmpty()) return null
        cache.get(normalizedUrl)?.let { return it }

        val existing = inFlight[normalizedUrl]
        if (existing != null) {
            return existing.await()
        }

        val appContext = context.applicationContext
        val newDeferred = repoScope.async(start = CoroutineStart.LAZY) {
            loadInternal(appContext, normalizedUrl)
        }
        val active = inFlight.putIfAbsent(normalizedUrl, newDeferred) ?: newDeferred
        if (active === newDeferred) {
            newDeferred.invokeOnCompletion {
                inFlight.remove(normalizedUrl, newDeferred)
            }
            newDeferred.start()
        }
        return active.await()
    }

    fun prewarm(
        context: Context,
        urls: Collection<String>,
    ) {
        val appContext = context.applicationContext
        for (rawUrl in urls) {
            val normalizedUrl = rawUrl.trim()
            if (normalizedUrl.isEmpty()) continue
            if (cache.get(normalizedUrl) != null || inFlight.containsKey(normalizedUrl)) continue
            repoScope.launch {
                getOrLoad(appContext, normalizedUrl)
            }
        }
    }

    fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            cache.trimToSize(PALETTE_TRIM_BACKGROUND_SIZE)
        }
    }

    private suspend fun loadInternal(
        appContext: Context,
        url: String,
    ): ArtworkPaletteBundle? {
        cache.get(url)?.let { return it }

        val key = paletteCacheKey(url)
        val request = ImageRequest.Builder(appContext)
            .data(url)
            .size(PALETTE_DECODE_SIZE_PX, PALETTE_DECODE_SIZE_PX)
            .memoryCacheKey(key)
            .diskCacheKey(key)
            .allowHardware(false)
            .build()

        val bitmap = withContext(Dispatchers.IO) {
            val result = try {
                appContext.imageLoader.execute(request)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Palette image load failed for url=%s", url)
                return@withContext null
            }

            when (result) {
                is SuccessResult -> runCatching { result.image.toBitmap() }
                    .onFailure { Timber.w(it, "Palette bitmap conversion failed for url=%s", url) }
                    .getOrNull()
                is ErrorResult -> {
                    Timber.w(result.throwable, "Palette image error for url=%s", url)
                    null
                }
            }
        } ?: return null

        val bundle = withContext(Dispatchers.Default) {
            val seedColor = extractSeedColor(bitmap, cacheKey = url)
            val extractedColors = PlayerColorExtractor.extractColorsFromSeed(seedColor)
            ArtworkPaletteBundle(
                seedColor = seedColor.toArgb(),
                extractedColors = extractedColors,
            )
        }

        cache.put(url, bundle)
        return bundle
    }
}
