/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.artist

import android.util.LruCache
import re.muwmix.yuma.innertube.pages.ArtistPage

internal object ArtistPageCache {
    const val TTL_MS = 5 * 60 * 1000L
    private const val MAX_ENTRIES = 30

    data class CacheEntry(
        val rawPage: ArtistPage,
        val cachedAtMs: Long,
    )

    private val cache = LruCache<String, CacheEntry>(MAX_ENTRIES)

    fun get(artistId: String): CacheEntry? = cache.get(artistId)

    fun put(
        artistId: String,
        rawPage: ArtistPage,
    ) {
        cache.put(artistId, CacheEntry(rawPage = rawPage, cachedAtMs = System.currentTimeMillis()))
    }

    fun isFresh(entry: CacheEntry): Boolean {
        val ageMs = System.currentTimeMillis() - entry.cachedAtMs
        return ageMs in 0 until TTL_MS
    }

    fun clear() {
        cache.evictAll()
    }
}
