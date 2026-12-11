/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.utils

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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.constants.DislikedSongIdsKey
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

        init {
            scope.launch {
                dataStore.data
                    .map { it[DislikedSongIdsKey] ?: emptySet() }
                    .distinctUntilChanged()
                    .collect { ids ->
                        _dislikedIds.value = ids
                    }
            }
        }

        fun isDisliked(songId: String): Boolean = songId in _dislikedIds.value

        internal fun setDislikedOptimistic(songId: String, disliked: Boolean) {
            _dislikedIds.update { current ->
                if (disliked) current + songId else current - songId
            }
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
