/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.spotify.transfer

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import moe.rukamori.archivetune.spotify.mapping.SpotifyEntityMapper
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import javax.inject.Inject

@HiltViewModel
class SpotifyTransferViewModel
    @Inject
    constructor(
        private val session: SpotifyTransferSession,
    ) : ViewModel() {
        val uiState: StateFlow<SpotifyTransferUiState> = session.uiState

        init {
            session.loadUserSourcesIfIdle()
        }

        fun loadUserSources() = session.loadUserSources()

        fun onUrlInputChange(value: String) = session.onUrlInputChange(value)

        fun dismissError() = session.dismissError()

        fun startFromUrl() = session.startFromUrl()

        fun startFromPlaylist(
            option: TransferPlaylistOption,
            likedSongsTitle: String,
        ) = session.startFromPlaylist(option, likedSongsTitle)

        fun cancelTransfer() = session.cancelTransfer()

        fun setReviewFilter(filter: TransferReviewFilter) = session.setReviewFilter(filter)

        fun openReviewItem(index: Int) = session.openReviewItem(index)

        fun dismissReviewItem() = session.dismissReviewItem()

        fun onManualSearchQueryChange(query: String) = session.onManualSearchQueryChange(query)

        fun runManualSearch() = session.runManualSearch()

        fun pickCandidate(
            trackIndex: Int,
            candidate: TransferCandidate,
        ) = session.pickCandidate(trackIndex, candidate)

        fun skipTrack(trackIndex: Int) = session.skipTrack(trackIndex)

        fun savePlaylist() = session.savePlaylist()

        fun reset() = session.reset()

        companion object {
            fun trackThumbnail(track: SpotifyTrack): String? =
                SpotifyEntityMapper.getTrackThumbnail(track)
        }
    }
