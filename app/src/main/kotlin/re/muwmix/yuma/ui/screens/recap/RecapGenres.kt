// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package re.muwmix.yuma.ui.screens.recap

import android.util.Log
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import re.muwmix.yuma.network.SharedHttpClients
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Immutable
data class GenreShare(
    val name: String,
    val fraction: Float,
    val playTimeMs: Long,
    val thumbnailUrl: String? = null,
)

internal object RecapGenres {
    private const val Tag = "RecapGenres"
    private const val MaxLookupsPerCall = 12

    private val client by lazy {
        SharedHttpClients.newOkHttpClient {
            connectTimeout(8, TimeUnit.SECONDS)
            readTimeout(8, TimeUnit.SECONDS)
        }
    }

    private val mutex = Mutex()
    private val artistGenres = ConcurrentHashMap<String, String>()

    fun keyOf(name: String): String = name.trim().lowercase(Locale.ROOT)

    /**
     * Resolves primary genres for [artists] via the iTunes Search API (artist lookup with
     * top-track fallback), caches results in memory, and aggregates listening time locally
     * without touching Room.
     */
    suspend fun shares(artists: List<RecapArtist>): List<GenreShare> = withContext(Dispatchers.IO) {
        if (artists.isEmpty()) return@withContext emptyList()
        val known = lookUp(artists)
        val totals = LinkedHashMap<String, Long>()
        val covers = HashMap<String, String>()
        for (artist in artists) {
            val genre = known[keyOf(artist.name)] ?: continue
            totals[genre] = (totals[genre] ?: 0L) + artist.playTimeMs
            if (genre !in covers) {
                val cover = artist.thumbnailUrl?.takeIf { it.isNotBlank() }
                    ?: artist.topSong?.thumbnailUrl?.takeIf { it.isNotBlank() }
                if (cover != null) covers[genre] = cover
            }
        }
        val sum = totals.values.sum().takeIf { it > 0L } ?: run {
            Log.d(Tag, "Resolved ${known.size}/${artists.size} artists, 0 genres aggregated")
            return@withContext emptyList()
        }
        val result = totals.entries
            .sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
            .take(10)
            .map { GenreShare(it.key, it.value.toFloat() / sum, it.value, covers[it.key]) }
        Log.d(Tag, "Resolved ${known.size}/${artists.size} artists into ${result.size} genres")
        result
    }

    private suspend fun lookUp(artists: List<RecapArtist>): Map<String, String> = mutex.withLock {
        val result = HashMap<String, String>()
        var asked = 0
        for (artist in artists) {
            val key = keyOf(artist.name)
            if (key.isEmpty()) continue
            val cached = artistGenres[key]
            if (!cached.isNullOrBlank()) {
                result[key] = cached
                continue
            }
            if (asked >= MaxLookupsPerCall) continue
            if (asked > 0) delay(220L)
            asked++
            val fetched = itunesGenre(artist.name, artist.topSong?.title)
            if (!fetched.isNullOrBlank()) {
                artistGenres[key] = fetched
                result[key] = fetched
            }
        }
        result
    }

    private suspend fun itunesGenre(artistName: String, topTrackTitle: String? = null): String? {
        val name = artistName.trim()
        val key = keyOf(name)
        if (key.isEmpty()) return null
        artistGenres[key]?.takeIf { it.isNotBlank() }?.let { return it }

        val encodedArtist = URLEncoder.encode(name, Charsets.UTF_8.name())
        val artistUrl = "https://itunes.apple.com/search?term=$encodedArtist&media=music&entity=musicArtist&limit=5"
        fetchItunesPrimaryGenre(artistUrl, name)?.let { return it }

        val track = topTrackTitle?.trim().orEmpty()
        if (track.isEmpty()) return null
        delay(150L)
        val encodedTrack = URLEncoder.encode("$name $track", Charsets.UTF_8.name())
        val songUrl = "https://itunes.apple.com/search?term=$encodedTrack&media=music&entity=song&limit=5"
        return fetchItunesPrimaryGenre(songUrl, name)
    }

    private fun fetchItunesPrimaryGenre(url: String, artistName: String): String? =
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(Tag, "iTunes HTTP ${response.code} for artist='$artistName'")
                    return@use null
                }
                val body = response.body.string()
                val results = JSONObject(body).optJSONArray("results") ?: return@use null
                val entries = (0 until results.length()).mapNotNull { results.optJSONObject(it) }
                val match = entries.firstOrNull {
                    it.optString("artistName").trim().equals(artistName, ignoreCase = true)
                } ?: entries.firstOrNull()
                match?.optString("primaryGenreName")?.takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            Log.w(Tag, "iTunes lookup failed for artist='$artistName'", e)
            null
        }
}
