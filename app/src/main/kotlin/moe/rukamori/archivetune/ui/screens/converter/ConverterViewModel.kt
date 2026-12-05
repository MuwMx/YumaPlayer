package moe.rukamori.archivetune.ui.screens.converter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuma.download.PlaylistConverter
import com.yuma.domain.model.AudioQuality
import com.yuma.network.spotify.SpotifyApi
import com.yuma.tidal.matching.TidalTrackMatcher
import com.yuma.tidal.download.TidalDownloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import java.util.concurrent.atomic.AtomicInteger
import moe.rukamori.archivetune.kmp.KmpModule
import moe.rukamori.archivetune.utils.showToast

class ConverterViewModel : ViewModel() {

    private val kmp = KmpModule.getInstance(moe.rukamori.archivetune.App.instance!!)
    private val playlistConverter = kmp.playlistConverter

    private val _uiState = MutableStateFlow(ConverterUiState())
    val uiState = _uiState.asStateFlow()

    var inputUrl = ""
        private set

    fun onUrlChange(url: String) {
        inputUrl = url.trim()
        if (_uiState.value.status == ConverterStatus.RESOLVED) {
            _uiState.value = _uiState.value.copy(status = ConverterStatus.IDLE, resolvedPlaylist = null, trackResults = emptyList())
        }
    }

    fun onPasteFromClipboard(text: String) {
        onUrlChange(text)
    }

    fun resolvePlaylist() {
        if (inputUrl.isBlank()) return

        _uiState.value = _uiState.value.copy(status = ConverterStatus.RESOLVING)

        viewModelScope.launch {
            val result = kmp.spotifyApi.resolveSpotifyUrl(inputUrl)
            result.onSuccess { resolved ->
                val tracks = resolved.tracks.map { t ->
                    TrackResultUi(
                        spotifyTitle = t.title,
                        spotifyArtist = t.artist,
                        status = TrackStatus.PENDING,
                    )
                }
                _uiState.value = _uiState.value.copy(
                    status = ConverterStatus.RESOLVED,
                    resolvedPlaylist = ResolvedPlaylistUi(
                        title = resolved.title,
                        tracks = resolved.tracks,
                        isrcMatchRate = resolved.isrcMatchRate
                    ),
                    trackResults = tracks
                )
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    status = ConverterStatus.FAILED,
                    errorMessage = error.message ?: "Falha ao resolver playlist"
                )
            }
        }
    }

    var selectedQuality: AudioQuality = AudioQuality.HI_RES_LOSSLESS
        private set

    fun onQualityChange(quality: AudioQuality) {
        selectedQuality = quality
    }

    var allowDowngrade = true
        private set

    fun onAllowDowngradeChange(allowed: Boolean) {
        allowDowngrade = allowed
    }

    fun startConversion() {
        _uiState.value = _uiState.value.copy(status = ConverterStatus.MATCHING)

        viewModelScope.launch {
            playlistConverter.convertSpotifyPlaylist(
                spotifyUrl = inputUrl,
                quality = selectedQuality,
                allowDowngrade = allowDowngrade,
                progressCallback = { progress ->
                    updateProgress(progress)
                }
            ).onSuccess { result ->
                _uiState.value = _uiState.value.copy(
                    status = ConverterStatus.COMPLETED,
                    conversionProgress = progress.toUi(progress = result),
                    history = _uiState.value.history + result.toHistory()
                )
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    status = ConverterStatus.FAILED,
                    errorMessage = error.message ?: "Conversão falhou"
                )
            }
        }
    }

    private fun updateProgress(progress: com.yuma.download.PlaylistConverter.ConversionProgress) {
        _uiState.value = _uiState.value.copy(
            status = when (progress.status) {
                com.yuma.download.PlaylistConverter.ConversionStatus.MATCHING -> ConverterStatus.MATCHING
                com.yuma.download.PlaylistConverter.ConversionStatus.DOWNLOADING -> ConverterStatus.DOWNLOADING
                com.yuma.download.PlaylistConverter.ConversionStatus.COMPLETED -> ConverterStatus.COMPLETED
                com.yuma.download.PlaylistConverter.ConversionStatus.FAILED -> ConverterStatus.FAILED
                else -> ConverterStatus.MATCHING
            },
            conversionProgress = progress.toUi()
        )

        // Update individual track results
        // This would need to be enhanced to track individual track status
    }

    fun retry() {
        _uiState.value = _uiState.value.copy(status = ConverterStatus.RESOLVED, errorMessage = null)
        startConversion()
    }

    fun openOutputFolder() {
        // TODO: Implement folder opening
    }

    fun shareResult() {
        // TODO: Implement sharing
    }
}

// UI State Classes
data class ConverterUiState(
    val status: ConverterStatus = ConverterStatus.IDLE,
    val inputUrl: String = "",
    val resolvedPlaylist: ResolvedPlaylistUi? = null,
    val selectedQuality: AudioQuality = AudioQuality.HI_RES_LOSSLESS,
    val allowDowngrade: Boolean = true,
    val conversionProgress: ConversionProgressUi? = null,
    val trackResults: List<TrackResultUi> = emptyList(),
    val history: List<HistoryItem> = emptyList(),
    val errorMessage: String? = null,
)

enum class ConverterStatus {
    IDLE, RESOLVING, RESOLVED, MATCHING, DOWNLOADING, COMPLETED, FAILED
}

data class ResolvedPlaylistUi(
    val title: String,
    val tracks: List<com.yuma.network.spotify.SpotifyApi.SpotifyFormattedTrack>,
    val isrcMatchRate: Int,
)

data class TrackResultUi(
    val spotifyTitle: String,
    val spotifyArtist: String,
    val status: TrackStatus = TrackStatus.PENDING,
    val tidalMatch: TidalMatchUi? = null,
    val errorMessage: String? = null,
)

enum class TrackStatus {
    PENDING, MATCHING, MATCHED, DOWNLOADING, DOWNLOADED, FAILED, SKIPPED
}

data class TidalMatchUi(
    val confidence: Float,
    val quality: AudioQuality,
)

data class ConversionProgressUi(
    val totalTracks: Int,
    val processedTracks: Int,
    val matchedTracks: Int,
    val downloadedTracks: Int,
    val failedTracks: Int,
    val overallProgress: Float,
    val matchRate: Float,
    val downloadRate: Float,
    val currentTrack: String? = null,
)

data class HistoryItem(
    val conversionId: String,
    val playlistTitle: String,
    val totalTracks: Int,
    val matchedTracks: Int,
    val downloadedTracks: Int,
    val failedTracks: Int,
    val matchRate: Float,
    val downloadRate: Float,
    val outputFolder: String,
    val durationMs: Long,
    val timestamp: Long = System.currentTimeMillis(),
)

extension com.yuma.download.PlaylistConverter.ConversionProgress {
    fun toUi(): ConverterViewModel.ConversionProgressUi {
        return ConverterViewModel.ConversionProgressUi(
            totalTracks = totalTracks,
            processedTracks = processedTracks,
            matchedTracks = matchedTracks,
            downloadedTracks = downloadedTracks,
            failedTracks = failedTracks,
            overallProgress = overallProgress,
            matchRate = matchRate,
            downloadRate = downloadRate,
            currentTrack = currentTrack,
        )
    }
}

extension com.yuma.download.PlaylistConverter.ConversionResult {
    fun toUi(progress: ConversionProgressUi): ConversionProgressUi = progress

    fun toHistory(): HistoryItem {
        return HistoryItem(
            conversionId = conversionId,
            playlistTitle = playlistTitle,
            totalTracks = totalTracks,
            matchedTracks = matchedTracks,
            downloadedTracks = downloadedTracks,
            failedTracks = failedTracks,
            matchRate = matchRate,
            downloadRate = downloadRate,
            outputFolder = outputFolder,
            durationMs = durationMs,
        )
    }
}

extension AudioQuality {
    val displayName: String
        get() = when (this) {
            AudioQuality.LOW -> "Baixa (AAC 128)"
            AudioQuality.HIGH -> "Alta (AAC 256)"
            AudioQuality.LOSSLESS -> "Lossless (FLAC 16/44)"
            AudioQuality.HI_RES_LOSSLESS -> "Hi-Res (FLAC 24/96+)"
        }
}