/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.aicontentfilter.AiContentFilterRefreshResult
import moe.rukamori.archivetune.aicontentfilter.AiContentFilterSettings
import moe.rukamori.archivetune.aicontentfilter.AiContentFilterStatus
import moe.rukamori.archivetune.aicontentfilter.AiMarkedArtistsStore
import moe.rukamori.archivetune.aicontentfilter.MarkedAiArtist
import moe.rukamori.archivetune.aicontentfilter.ObserveAiContentFilterUseCase
import moe.rukamori.archivetune.aicontentfilter.RefreshAiContentFilterUseCase
import moe.rukamori.archivetune.aicontentfilter.UpdateAiContentFilterSettingsUseCase
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.lyrics.LyricsHelper
import javax.inject.Inject

@Immutable
data class AiFilterUiState(
    val settings: AiContentFilterSettings = AiContentFilterSettings(enabled = false, includeModerateConfidence = false),
    val status: AiContentFilterStatus = AiContentFilterStatus(blocklistCount = 0, warnlistCount = 0, lastUpdatedEpochMillis = 0L),
    val markedArtists: List<MarkedAiArtist> = emptyList(),
    val isRefreshing: Boolean = false,
)

@HiltViewModel
class ContentSettingsViewModel
    @Inject
    constructor(
        private val lyricsHelper: LyricsHelper,
        private val database: MusicDatabase,
        observeAiContentFilterUseCase: ObserveAiContentFilterUseCase,
        private val refreshAiContentFilterUseCase: RefreshAiContentFilterUseCase,
        private val updateAiContentFilterSettingsUseCase: UpdateAiContentFilterSettingsUseCase,
        private val aiMarkedArtistsStore: AiMarkedArtistsStore,
    ) : ViewModel() {
        private val isRefreshing = MutableStateFlow(false)
        private val _refreshEvents = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
        val refreshEvents: SharedFlow<Boolean> = _refreshEvents.asSharedFlow()

        val aiFilterState: StateFlow<AiFilterUiState> =
            combine(
                observeAiContentFilterUseCase(),
                aiMarkedArtistsStore.markedArtists,
                isRefreshing,
            ) { (settings, status), markedArtists, refreshing ->
                AiFilterUiState(
                    settings = settings,
                    status = status,
                    markedArtists = markedArtists,
                    isRefreshing = refreshing,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = AiFilterUiState(),
            )

        init {
            viewModelScope.launch(Dispatchers.IO) {
                refreshAiContentFilterUseCase(force = false)
            }
        }

        fun setAiFilterEnabled(enabled: Boolean) {
            viewModelScope.launch(Dispatchers.IO) {
                updateAiContentFilterSettingsUseCase.setEnabled(enabled)
                if (enabled) {
                    refreshAiContentFilterUseCase(force = false)
                }
            }
        }

        fun setAiFilterIncludeModerate(enabled: Boolean) {
            viewModelScope.launch(Dispatchers.IO) {
                updateAiContentFilterSettingsUseCase.setIncludeModerateConfidence(enabled)
            }
        }

        fun refreshAiFilterList() {
            if (isRefreshing.value) return
            viewModelScope.launch {
                isRefreshing.value = true
                try {
                    val result = refreshAiContentFilterUseCase(force = true)
                    _refreshEvents.tryEmit(result is AiContentFilterRefreshResult.Success)
                } finally {
                    isRefreshing.value = false
                }
            }
        }

        fun unmarkAiArtist(key: String) {
            viewModelScope.launch(Dispatchers.IO) {
                aiMarkedArtistsStore.unmarkArtist(key)
            }
        }

        fun clearLyricsCache() {
            viewModelScope.launch(Dispatchers.IO) {
                lyricsHelper.clearCache()
                database.query {
                    clearAllLyrics()
                }
            }
        }
    }
