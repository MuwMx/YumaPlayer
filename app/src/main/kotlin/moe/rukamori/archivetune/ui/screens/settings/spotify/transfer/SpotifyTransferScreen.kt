/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.screens.settings.spotify.transfer

import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import moe.rukamori.archivetune.ui.component.glass.GlassState
import moe.rukamori.archivetune.ui.component.glass.rememberGlassState
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.spotify.transfer.SpotifyTransferViewModel
import moe.rukamori.archivetune.spotify.transfer.TransferPhase
import moe.rukamori.archivetune.ui.screens.settings.components.YumaSettingsScaffold
import moe.rukamori.archivetune.ui.screens.settings.components.playerAwareBottomInset
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.utils.backToMain

@Composable
fun SpotifyTransferScreen(
    navController: NavController,
    viewModel: SpotifyTransferViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val likedSongsTitle = stringResource(R.string.spotify_liked_songs)
    val glassState = rememberGlassState()
    val listState = key(uiState.phase) { rememberLazyListState() }
    val density = LocalDensity.current
    val thresholdPx = remember(density) { with(density) { 48.dp.toPx() } }

    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.spotify_transfer_title)) },
        onBackClick = {
            if (uiState.phase == TransferPhase.Matching) {
                viewModel.cancelTransfer()
            } else {
                navController.navigateUp()
            }
        },
        onBackLongClick = navController::backToMain,
        scrollable = false,
        glassState = glassState,
        scrollProgress = {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset / thresholdPx).coerceIn(0f, 1f)
            }
        },
    ) { headerPadding ->
        val contentPadding =
            PaddingValues(
                start = SettingsDimensions.ScreenHorizontalPadding,
                end = SettingsDimensions.ScreenHorizontalPadding,
                top = headerPadding.calculateTopPadding() + 8.dp,
                bottom = SettingsDimensions.ScreenBottomPadding + playerAwareBottomInset(),
            )

        when (uiState.phase) {
            TransferPhase.SelectSource -> {
                SelectSourceContent(
                    uiState = uiState,
                    listState = listState,
                    glassState = glassState,
                    contentPadding = contentPadding,
                    onUrlChange = viewModel::onUrlInputChange,
                    onStartFromUrl = viewModel::startFromUrl,
                    onSelectPlaylist = { option ->
                        viewModel.startFromPlaylist(option, likedSongsTitle)
                    },
                )
            }

            TransferPhase.Matching -> {
                MatchingContent(
                    uiState = uiState,
                    listState = listState,
                    glassState = glassState,
                    contentPadding = contentPadding,
                    onCancel = viewModel::cancelTransfer,
                )
            }

            TransferPhase.Review -> {
                ReviewContent(
                    uiState = uiState,
                    listState = listState,
                    glassState = glassState,
                    contentPadding = contentPadding,
                    onFilterChange = viewModel::setReviewFilter,
                    onTrackClick = { item -> viewModel.openReviewItem(item.index) },
                    onSavePlaylist = viewModel::savePlaylist,
                    onCancel = viewModel::cancelTransfer,
                )
            }

            TransferPhase.Saving -> {
                SavingContent(
                    sourceName = uiState.sourceName,
                    contentPadding = contentPadding,
                )
            }

            TransferPhase.Complete -> {
                val summary = uiState.summary
                if (summary != null) {
                    CompleteContent(
                        summary = summary,
                        listState = listState,
                        glassState = glassState,
                        contentPadding = contentPadding,
                        onOpenPlaylist = {
                            navController.navigate("local_playlist/${summary.createdPlaylistId}")
                        },
                        onTransferAnother = viewModel::reset,
                    )
                }
            }
        }

        val reviewIndex = uiState.reviewItemIndex
        val reviewItem = if (reviewIndex != null) uiState.items.getOrNull(reviewIndex) else null
        if (reviewItem != null) {
            ReviewCandidateSheet(
                item = reviewItem,
                searchQuery = uiState.manualSearchQuery,
                isSearching = uiState.isManualSearching,
                searchResults = uiState.manualSearchResults,
                onDismiss = viewModel::dismissReviewItem,
                onSearchQueryChange = viewModel::onManualSearchQueryChange,
                onSearch = viewModel::runManualSearch,
                onPickCandidate = { candidate ->
                    viewModel.pickCandidate(reviewItem.index, candidate)
                },
                onSkip = { viewModel.skipTrack(reviewItem.index) },
            )
        }
    }
}

