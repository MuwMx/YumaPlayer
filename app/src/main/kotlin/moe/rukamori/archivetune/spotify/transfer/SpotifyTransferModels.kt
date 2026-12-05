/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.spotify.transfer

import androidx.compose.runtime.Immutable
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.spotify.models.SpotifyTrack

enum class TransferPhase {
    SelectSource,
    Matching,
    Review,
    Saving,
    Complete,
}

enum class TransferMatchStatus {
    Matched,
    NeedsLook,
    NotFound,
    Skipped,
}

enum class TransferReviewFilter {
    All,
    NeedsLook,
    NotFound,
    Skipped,
}

@Immutable
data class TransferCandidate(
    val id: String,
    val title: String,
    val artistText: String,
    val artists: List<String>,
    val durationSec: Int?,
    val thumbnailUrl: String?,
    val explicit: Boolean,
    val isVideo: Boolean,
    val songItem: SongItem,
)

@Immutable
data class TransferTrackItem(
    val index: Int,
    val spotifyTrack: SpotifyTrack,
    val bestCandidate: TransferCandidate?,
    val alternatives: List<TransferCandidate>,
    val selectedCandidate: TransferCandidate?,
    val status: TransferMatchStatus,
)

@Immutable
data class TransferSummary(
    val playlistName: String,
    val added: Int,
    val duplicates: Int,
    val skipped: Int,
    val notFound: Int,
    val createdPlaylistId: String,
)

@Immutable
data class TransferPlaylistOption(
    val id: String,
    val name: String,
    val trackCount: Int,
    val thumbnailUrl: String?,
    val isLikedSongs: Boolean = false,
)

@Immutable
data class SpotifyTransferUiState(
    val phase: TransferPhase = TransferPhase.SelectSource,
    val playlistUrlInput: String = "",
    val isSpotifyAuthenticated: Boolean = false,
    val isLoadingSources: Boolean = false,
    val userPlaylists: List<TransferPlaylistOption> = emptyList(),
    val likedSongsCount: Int = 0,
    val sourceName: String = "",
    val isFetchingSourceTracks: Boolean = false,
    val totalTracks: Int = 0,
    val processedTracks: Int = 0,
    val matchedCount: Int = 0,
    val needsLookCount: Int = 0,
    val notFoundCount: Int = 0,
    val duplicateCount: Int = 0,
    val items: List<TransferTrackItem> = emptyList(),
    val reviewFilter: TransferReviewFilter = TransferReviewFilter.NeedsLook,
    val reviewItemIndex: Int? = null,
    val manualSearchQuery: String = "",
    val isManualSearching: Boolean = false,
    val manualSearchResults: List<TransferCandidate> = emptyList(),
    val summary: TransferSummary? = null,
    val errorMessage: String? = null,
)
