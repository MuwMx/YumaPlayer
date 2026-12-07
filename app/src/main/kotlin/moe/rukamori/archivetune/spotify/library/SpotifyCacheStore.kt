/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.library

import android.content.Context
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.constants.SpotifyLibraryPlaylistsCacheKey
import moe.rukamori.archivetune.constants.SpotifyLikedSongsCacheKey
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.reportException
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class CachedPlaylistTracks(
    val revisionId: String? = null,
    val tracks: List<SpotifyTrack> = emptyList(),
    val playlist: SpotifyPlaylist? = null,
)

@Singleton
class SpotifyCacheStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        suspend fun loadPlaylists(): List<SpotifyPlaylist> =
            withContext(Dispatchers.IO) {
                val cached =
                    context.dataStore.data
                        .first()[SpotifyLibraryPlaylistsCacheKey]
                        .orEmpty()
                if (cached.isBlank()) return@withContext emptyList()
                runCatching {
                    spotifyCacheJson.decodeFromString(
                        ListSerializer(SpotifyPlaylist.serializer()),
                        cached,
                    )
                }.getOrElse { error ->
                    reportException(error)
                    context.dataStore.edit { prefs ->
                        prefs.remove(SpotifyLibraryPlaylistsCacheKey)
                    }
                    emptyList()
                }
            }

        suspend fun savePlaylists(playlists: List<SpotifyPlaylist>) {
            withContext(Dispatchers.IO) {
                context.dataStore.edit { prefs ->
                    prefs[SpotifyLibraryPlaylistsCacheKey] =
                        spotifyCacheJson.encodeToString(
                            ListSerializer(SpotifyPlaylist.serializer()),
                            playlists,
                        )
                }
            }
        }

        suspend fun loadLikedSongs(): List<SpotifyTrack> =
            withContext(Dispatchers.IO) {
                val cached =
                    context.dataStore.data
                        .first()[SpotifyLikedSongsCacheKey]
                        .orEmpty()
                if (cached.isBlank()) return@withContext emptyList()
                runCatching {
                    spotifyCacheJson.decodeFromString(
                        ListSerializer(SpotifyTrack.serializer()),
                        cached,
                    )
                }.getOrElse { error ->
                    reportException(error)
                    context.dataStore.edit { prefs ->
                        prefs.remove(SpotifyLikedSongsCacheKey)
                    }
                    emptyList()
                }
            }

        suspend fun saveLikedSongs(tracks: List<SpotifyTrack>) {
            withContext(Dispatchers.IO) {
                context.dataStore.edit { prefs ->
                    prefs[SpotifyLikedSongsCacheKey] =
                        spotifyCacheJson.encodeToString(
                            ListSerializer(SpotifyTrack.serializer()),
                            tracks,
                        )
                }
            }
        }

        suspend fun clearPlaylistsCache() {
            withContext(Dispatchers.IO) {
                context.dataStore.edit { prefs ->
                    prefs.remove(SpotifyLibraryPlaylistsCacheKey)
                }
            }
        }

        suspend fun clearLikedSongsCache() {
            withContext(Dispatchers.IO) {
                context.dataStore.edit { prefs ->
                    prefs.remove(SpotifyLikedSongsCacheKey)
                }
            }
        }

        suspend fun loadPlaylistTracks(playlistId: String): CachedPlaylistTracks? =
            withContext(Dispatchers.IO) {
                val file = playlistCacheFile(playlistId)
                if (!file.exists()) return@withContext null
                runCatching {
                    val raw = file.readText()
                    if (raw.isBlank()) return@runCatching null
                    spotifyCacheJson.decodeFromString(CachedPlaylistTracks.serializer(), raw)
                }.getOrElse { error ->
                    reportException(error)
                    file.delete()
                    null
                }
            }

        suspend fun savePlaylistTracks(
            playlistId: String,
            revisionId: String?,
            tracks: List<SpotifyTrack>,
            playlist: SpotifyPlaylist? = null,
        ) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val dir = playlistCacheDir()
                    if (!dir.exists()) dir.mkdirs()
                    val file = playlistCacheFile(playlistId)
                    val temp = File(dir, "${file.name}.tmp")
                    temp.writeText(
                        spotifyCacheJson.encodeToString(
                            CachedPlaylistTracks.serializer(),
                            CachedPlaylistTracks(
                                revisionId = revisionId,
                                tracks = tracks,
                                playlist = playlist,
                            ),
                        ),
                    )
                    if (!temp.renameTo(file)) {
                        temp.copyTo(file, overwrite = true)
                        temp.delete()
                    }
                }.onFailure { error ->
                    reportException(error)
                }
            }
        }

        private fun playlistCacheDir(): File = File(context.filesDir, PLAYLIST_CACHE_DIR)

        private fun playlistCacheFile(playlistId: String): File {
            val safeId = playlistId.replace(SAFE_ID_REGEX, "_")
            return File(playlistCacheDir(), "$safeId.json")
        }

        companion object {
            private const val PLAYLIST_CACHE_DIR = "spotify_playlist_cache"
            private val SAFE_ID_REGEX = Regex("[^a-zA-Z0-9_-]")
            private val spotifyCacheJson =
                Json {
                    ignoreUnknownKeys = true
                    encodeDefaults = true
                }
        }
    }
