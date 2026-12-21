/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.utils

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.constants.DislikedSongIdsKey
import re.muwmix.yuma.db.MusicDatabase
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DislikeStore
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val _dislikedIds = MutableStateFlow<Set<String>>(emptySet())
        val dislikedIds: StateFlow<Set<String>> = _dislikedIds.asStateFlow()
        @Volatile private var cachedExpandedIds: Set<String> = emptySet()
        @Volatile private var databaseRef: MusicDatabase? = null
        @Volatile private var refreshJob: Job? = null
        private val loaded = CompletableDeferred<Set<String>>()

        init {
            scope.launch {
                try {
                    dataStore.data
                        .map { it[DislikedSongIdsKey] ?: emptySet() }
                        .distinctUntilChanged()
                        .collect { ids ->
                            _dislikedIds.value = ids
                            if (!loaded.isCompleted) {
                                loaded.complete(ids)
                            }
                            scheduleExpandedRefresh()
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "DislikeStore: failed to observe DataStore")
                    if (!loaded.isCompleted) {
                        loaded.complete(_dislikedIds.value)
                    }
                }
            }
        }

        suspend fun awaitLoaded(): Set<String> {
            if (!loaded.isCompleted) {
                loaded.await()
            }
            return _dislikedIds.value
        }

        fun isDisliked(songId: String): Boolean =
            songId in _dislikedIds.value || songId in cachedExpandedIds

        fun isDisliked(
            mediaId: String,
            spotifyTrackId: String?,
            resolvedYoutubeId: String? = null,
        ): Boolean =
            _dislikedIds.value.isTrackDisliked(mediaId, spotifyTrackId, resolvedYoutubeId) ||
                cachedExpandedIds.isTrackDisliked(mediaId, spotifyTrackId, resolvedYoutubeId)

        suspend fun loadExpandedDislikedIds(database: MusicDatabase? = null): Set<String> {
            if (database != null) {
                databaseRef = database
            }
            val raw = awaitLoaded()
            val db = database ?: databaseRef
            val expanded = computeExpandedIds(raw, db)
            if (raw == _dislikedIds.value) {
                cachedExpandedIds = expanded
            }
            return expanded
        }

        private suspend fun computeExpandedIds(
            raw: Set<String>,
            database: MusicDatabase?,
        ): Set<String> {
            if (raw.isEmpty()) return emptySet()
            val expanded = LinkedHashSet<String>(raw.size * 2)
            expanded.addAll(raw)
            val spotifyCleanIds = ArrayList<String>()
            val youtubeIds = ArrayList<String>()
            for (id in raw) {
                if (LikeSourceResolver.isSpotifyId(id)) {
                    val clean = LikeSourceResolver.extractCleanSpotifyId(id) ?: continue
                    spotifyCleanIds.add(clean)
                    expanded.add(clean)
                    expanded.add("spotify:$clean")
                    expanded.add("spotify:track:$clean")
                } else {
                    youtubeIds.add(id)
                }
            }
            if (database != null && (spotifyCleanIds.isNotEmpty() || youtubeIds.isNotEmpty())) {
                withContext(Dispatchers.IO) {
                    if (spotifyCleanIds.isNotEmpty()) {
                        database.getSpotifyMatches(spotifyCleanIds).forEach { match ->
                            if (match.youtubeId.isNotBlank()) {
                                expanded.add(match.youtubeId)
                            }
                        }
                    }
                    if (youtubeIds.isNotEmpty()) {
                        database.getSpotifyMatchesByYouTubeIds(youtubeIds).forEach { match ->
                            val clean = LikeSourceResolver.extractCleanSpotifyId(match.spotifyId)
                            if (clean != null) {
                                expanded.add(clean)
                                expanded.add("spotify:$clean")
                                expanded.add("spotify:track:$clean")
                            }
                        }
                    }
                }
            }
            return expanded
        }

        private fun expandLocalIds(songId: String): Set<String> {
            if (!LikeSourceResolver.isSpotifyId(songId)) return setOf(songId)
            val clean = LikeSourceResolver.extractCleanSpotifyId(songId) ?: return setOf(songId)
            return setOf(songId, clean, "spotify:$clean", "spotify:track:$clean")
        }

        private fun scheduleExpandedRefresh() {
            refreshJob?.cancel()
            val db = databaseRef
            refreshJob =
                scope.launch {
                    try {
                        val raw = _dislikedIds.value
                        val expanded = computeExpandedIds(raw, db)
                        if (raw == _dislikedIds.value) {
                            cachedExpandedIds = expanded
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.w(e, "DislikeStore: failed to refresh expanded disliked IDs")
                    }
                }
        }

        internal fun setDislikedOptimistic(songId: String, disliked: Boolean) {
            _dislikedIds.update { current ->
                if (disliked) current + songId else current - songId
            }
            val localForms = expandLocalIds(songId)
            cachedExpandedIds =
                if (disliked) {
                    cachedExpandedIds + localForms
                } else {
                    cachedExpandedIds - localForms
                }
            scheduleExpandedRefresh()
        }

        suspend fun setDisliked(songId: String, disliked: Boolean) {
            Timber.i("DislikeStore: setDisliked songId=%s disliked=%s", songId, disliked)
            setDislikedOptimistic(songId, disliked)
            dataStore.edit { prefs ->
                val current = prefs[DislikedSongIdsKey] ?: emptySet()
                prefs[DislikedSongIdsKey] = if (disliked) current + songId else current - songId
            }
        }
    }

fun Set<String>.isTrackDisliked(
    mediaId: String,
    spotifyTrackId: String? = null,
    resolvedYoutubeId: String? = null,
): Boolean {
    if (isEmpty()) return false
    if (mediaId in this) return true
    if (!resolvedYoutubeId.isNullOrBlank() && resolvedYoutubeId in this) return true
    if (!spotifyTrackId.isNullOrBlank()) {
        if (spotifyTrackId in this) return true
        val cleanSpotify = LikeSourceResolver.extractCleanSpotifyId(spotifyTrackId)
        if (cleanSpotify != null &&
            (cleanSpotify in this || "spotify:$cleanSpotify" in this || "spotify:track:$cleanSpotify" in this)
        ) {
            return true
        }
    }
    if (LikeSourceResolver.isSpotifyId(mediaId)) {
        val cleanMedia = LikeSourceResolver.extractCleanSpotifyId(mediaId)
        if (cleanMedia != null &&
            (cleanMedia in this || "spotify:$cleanMedia" in this || "spotify:track:$cleanMedia" in this)
        ) {
            return true
        }
    }
    return false
}
