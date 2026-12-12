/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.aicontentfilter

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.constants.AiMarkedArtistEntriesKey
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiMarkedArtistsStore
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val json = Json { ignoreUnknownKeys = true }
        private val persistMutex = Mutex()

        private val _markedArtists = MutableStateFlow<List<MarkedAiArtist>>(emptyList())
        val markedArtists: StateFlow<List<MarkedAiArtist>> = _markedArtists.asStateFlow()

        @Volatile
        private var markedIds: Set<String> = emptySet()

        @Volatile
        private var markedNames: Set<String> = emptySet()

        init {
            scope.launch {
                dataStore.data
                    .map { prefs -> decodeEntries(prefs[AiMarkedArtistEntriesKey].orEmpty()) }
                    .distinctUntilChanged()
                    .collect { artists ->
                        updateInMemory(artists)
                    }
            }
        }

        fun isArtistMarked(
            artistId: String?,
            artistName: String,
        ): Boolean {
            val cleanId = artistId?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanId != null && cleanId in markedIds) {
                return true
            }
            val normalizedName = normalizeChannelKey(artistName) ?: artistName.trim().lowercase()
            return normalizedName.isNotEmpty() && normalizedName in markedNames
        }

        fun markArtistAsync(
            artistId: String?,
            artistName: String,
        ) {
            val entry = buildEntry(artistId, artistName) ?: return
            applyOptimisticAdd(entry)
            scope.launch {
                persistAdd(entry)
            }
        }

        suspend fun markArtist(
            artistId: String?,
            artistName: String,
        ) {
            val entry = buildEntry(artistId, artistName) ?: return
            applyOptimisticAdd(entry)
            persistAdd(entry)
        }

        fun unmarkArtistAsync(
            artistId: String?,
            artistName: String,
        ) {
            applyOptimisticRemoveByArtist(artistId, artistName)
            scope.launch {
                persistRemoveByArtist(artistId, artistName)
            }
        }

        suspend fun unmarkArtist(key: String) {
            val cleanKey = key.trim()
            if (cleanKey.isEmpty()) return
            val updated = _markedArtists.value.filterNot { it.key == cleanKey }
            updateInMemory(updated)
            persistMutex.withLock {
                dataStore.edit { prefs ->
                    val current = decodeEntries(prefs[AiMarkedArtistEntriesKey].orEmpty())
                    prefs[AiMarkedArtistEntriesKey] = encodeEntries(current.filterNot { it.key == cleanKey })
                }
            }
        }

        suspend fun unmarkArtist(
            artistId: String?,
            artistName: String,
        ) {
            applyOptimisticRemoveByArtist(artistId, artistName)
            persistRemoveByArtist(artistId, artistName)
        }

        private suspend fun persistAdd(entry: MarkedAiArtist) {
            persistMutex.withLock {
                dataStore.edit { prefs ->
                    val current = decodeEntries(prefs[AiMarkedArtistEntriesKey].orEmpty())
                    val filtered = current.filterNot { it.key == entry.key }
                    prefs[AiMarkedArtistEntriesKey] = encodeEntries(filtered + entry)
                }
            }
        }

        private suspend fun persistRemoveByArtist(
            artistId: String?,
            artistName: String,
        ) {
            persistMutex.withLock {
                dataStore.edit { prefs ->
                    val current = decodeEntries(prefs[AiMarkedArtistEntriesKey].orEmpty())
                    prefs[AiMarkedArtistEntriesKey] = encodeEntries(filterOutArtist(current, artistId, artistName))
                }
            }
        }

        private fun applyOptimisticAdd(entry: MarkedAiArtist) {
            val current = _markedArtists.value.filterNot { it.key == entry.key }
            updateInMemory(current + entry)
        }

        private fun applyOptimisticRemoveByArtist(
            artistId: String?,
            artistName: String,
        ) {
            updateInMemory(filterOutArtist(_markedArtists.value, artistId, artistName))
        }

        private fun filterOutArtist(
            entries: List<MarkedAiArtist>,
            artistId: String?,
            artistName: String,
        ): List<MarkedAiArtist> {
            val cleanId = artistId?.trim()?.takeIf { it.isNotEmpty() }
            val normalizedName = normalizeChannelKey(artistName) ?: artistName.trim().lowercase()
            return entries.filterNot { existing ->
                val idMatches = cleanId != null && existing.artistId == cleanId
                val existingName = normalizeChannelKey(existing.artistName) ?: existing.artistName.trim().lowercase()
                val nameMatches = normalizedName.isNotEmpty() && existingName == normalizedName
                idMatches || nameMatches
            }
        }

        private fun updateInMemory(artists: List<MarkedAiArtist>) {
            val ids = HashSet<String>(artists.size)
            val names = HashSet<String>(artists.size)
            for (artist in artists) {
                artist.artistId?.trim()?.takeIf { it.isNotEmpty() }?.let(ids::add)
                val normalized = normalizeChannelKey(artist.artistName) ?: artist.artistName.trim().lowercase()
                if (normalized.isNotEmpty()) {
                    names.add(normalized)
                }
            }
            markedIds = ids
            markedNames = names
            _markedArtists.value = artists
        }

        private fun buildEntry(
            artistId: String?,
            artistName: String,
        ): MarkedAiArtist? {
            val cleanId = artistId?.trim()?.takeIf { it.isNotEmpty() }
            val cleanName = artistName.trim()
            if (cleanId == null && cleanName.isEmpty()) return null
            val key =
                if (cleanId != null) {
                    "id:$cleanId"
                } else {
                    "name:${normalizeChannelKey(cleanName) ?: cleanName.lowercase()}"
                }
            return MarkedAiArtist(
                key = key,
                artistId = cleanId,
                artistName = cleanName.ifEmpty { cleanId.orEmpty() },
            )
        }

        private fun decodeEntries(rawSet: Set<String>): List<MarkedAiArtist> =
            rawSet
                .mapNotNull { raw ->
                    try {
                        json.decodeFromString<MarkedAiArtist>(raw)
                    } catch (e: Exception) {
                        Timber.w(e, "Failed to decode MarkedAiArtist entry")
                        null
                    }
                }.sortedBy { it.artistName.lowercase() }

        private fun encodeEntries(entries: List<MarkedAiArtist>): Set<String> =
            entries.map { entry -> json.encodeToString(entry) }.toSet()
    }
