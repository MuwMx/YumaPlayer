/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.spotify

import android.content.Context
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import re.muwmix.yuma.constants.SpotifyProfileArtistsKey
import re.muwmix.yuma.constants.SpotifyProfileCacheTsKey
import re.muwmix.yuma.constants.SpotifyProfileRecentItemsKey
import re.muwmix.yuma.constants.SpotifyProfileTopTracksKey
import re.muwmix.yuma.models.SpotifyRecentItem
import re.muwmix.yuma.spotify.models.SpotifyArtist
import re.muwmix.yuma.spotify.models.SpotifyTrack
import re.muwmix.yuma.utils.dataStore
import javax.inject.Inject
import javax.inject.Singleton

data class SpotifyProfileCachedData(
    val recentItems: List<SpotifyRecentItem> = emptyList(),
    val topTracks: List<SpotifyTrack> = emptyList(),
    val frequentArtists: List<SpotifyArtist> = emptyList(),
    val timestamp: Long = 0L,
)

@Singleton
class SpotifyProfileCache @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

    suspend fun restoreFromDataStore(): SpotifyProfileCachedData {
        val prefs = context.dataStore.data.firstOrNull() ?: return SpotifyProfileCachedData()
        val ts = prefs[SpotifyProfileCacheTsKey] ?: 0L
        val recentItemsJson = prefs[SpotifyProfileRecentItemsKey]
        val topTracksJson = prefs[SpotifyProfileTopTracksKey]
        val artistsJson = prefs[SpotifyProfileArtistsKey]

        val recentItems = recentItemsJson?.let {
            runCatching { json.decodeFromString(ListSerializer(SpotifyRecentItem.serializer()), it) }.getOrNull()
        }.orEmpty()

        val topTracks = topTracksJson?.let {
            runCatching { json.decodeFromString(ListSerializer(SpotifyTrack.serializer()), it) }.getOrNull()
        }.orEmpty()

        val artists = artistsJson?.let {
            runCatching { json.decodeFromString(ListSerializer(SpotifyArtist.serializer()), it) }.getOrNull()
        }.orEmpty()

        return SpotifyProfileCachedData(
            recentItems = recentItems,
            topTracks = topTracks,
            frequentArtists = artists,
            timestamp = ts,
        )
    }

    suspend fun persistToDataStore(
        recentItems: List<SpotifyRecentItem>,
        topTracks: List<SpotifyTrack>,
        frequentArtists: List<SpotifyArtist>,
        overwriteEmpty: Boolean = false,
    ) {
        context.dataStore.edit { prefs ->
            if (overwriteEmpty || recentItems.isNotEmpty() || topTracks.isNotEmpty() || frequentArtists.isNotEmpty()) {
                prefs[SpotifyProfileCacheTsKey] = System.currentTimeMillis()
            }
            if (overwriteEmpty || recentItems.isNotEmpty()) {
                runCatching { prefs[SpotifyProfileRecentItemsKey] = json.encodeToString(ListSerializer(SpotifyRecentItem.serializer()), recentItems) }
            }
            if (overwriteEmpty || topTracks.isNotEmpty()) {
                runCatching { prefs[SpotifyProfileTopTracksKey] = json.encodeToString(ListSerializer(SpotifyTrack.serializer()), topTracks) }
            }
            if (overwriteEmpty || frequentArtists.isNotEmpty()) {
                runCatching { prefs[SpotifyProfileArtistsKey] = json.encodeToString(ListSerializer(SpotifyArtist.serializer()), frequentArtists) }
            }
        }
    }

    companion object {
        fun isStale(cachedAtMs: Long, nowMs: Long, ttlMs: Long): Boolean =
            cachedAtMs <= 0L || nowMs - cachedAtMs >= ttlMs
    }

    suspend fun clearCache() {
        context.dataStore.edit { prefs ->
            prefs.remove(SpotifyProfileRecentItemsKey)
            prefs.remove(SpotifyProfileTopTracksKey)
            prefs.remove(SpotifyProfileArtistsKey)
            prefs.remove(SpotifyProfileCacheTsKey)
        }
    }
}
