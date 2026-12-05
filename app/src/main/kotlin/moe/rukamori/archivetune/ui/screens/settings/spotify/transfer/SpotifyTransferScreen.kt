/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.screens.settings.spotify.transfer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.spotify.transfer.SpotifyTransferUiState
import moe.rukamori.archivetune.spotify.transfer.SpotifyTransferViewModel
import moe.rukamori.archivetune.spotify.transfer.TransferCandidate
import moe.rukamori.archivetune.spotify.transfer.TransferMatchStatus
import moe.rukamori.archivetune.spotify.transfer.TransferPhase
import moe.rukamori.archivetune.spotify.transfer.TransferPlaylistOption
import moe.rukamori.archivetune.spotify.transfer.TransferReviewFilter
import moe.rukamori.archivetune.spotify.transfer.TransferSummary
import moe.rukamori.archivetune.spotify.transfer.TransferTrackItem
import moe.rukamori.archivetune.ui.component.YumaChip
import moe.rukamori.archivetune.ui.component.YumaTrackRow
import moe.rukamori.archivetune.ui.component.YumaTrackRowStyle
import moe.rukamori.archivetune.ui.screens.settings.components.YumaSettingsScaffold
import moe.rukamori.archivetune.ui.screens.settings.components.playerAwareBottomInset
import moe.rukamori.archivetune.ui.screens.settings.components.segmentedSettingsItemShape
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.YumaSegmentPosition
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.ui.theme.yumaSegmentPosition
import moe.rukamori.archivetune.ui.utils.backToMain

@Composable
fun SpotifyTransferScreen(
    navController: NavController,
    viewModel: SpotifyTransferViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val likedSongsTitle = stringResource(R.string.spotify_liked_songs)
    val hazeState = remember { HazeState() }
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
        hazeState = hazeState,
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
                    hazeState = hazeState,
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
                    hazeState = hazeState,
                    contentPadding = contentPadding,
                    onCancel = viewModel::cancelTransfer,
                )
            }

            TransferPhase.Review -> {
                ReviewContent(
                    uiState = uiState,
                    listState = listState,
                    hazeState = hazeState,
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
                        hazeState = hazeState,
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

@Composable
private fun SelectSourceContent(
    uiState: SpotifyTransferUiState,
    listState: LazyListState,
    hazeState: HazeState,
    contentPadding: PaddingValues,
    onUrlChange: (String) -> Unit,
    onStartFromUrl: () -> Unit,
    onSelectPlaylist: (TransferPlaylistOption) -> Unit,
) {
    val likedSongsTitle = stringResource(R.string.spotify_liked_songs)

    LazyColumn(
        state = listState,
        modifier =
            Modifier
                .fillMaxSize()
                .hazeSource(hazeState),
        contentPadding = contentPadding,
    ) {
        item(key = "link_card", contentType = "link_card") {
            TransferSectionCard(
                title = stringResource(R.string.spotify_transfer_link_title),
                subtitle = stringResource(R.string.spotify_transfer_link_hint),
                iconResId = R.drawable.link,
            ) {
                OutlinedTextField(
                    value = uiState.playlistUrlInput,
                    onValueChange = onUrlChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text(stringResource(R.string.spotify_transfer_link_placeholder))
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onStartFromUrl() }),
                    shape = RoundedCornerShape(SettingsDimensions.GroupCardCornerRadius),
                )

                if (!uiState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = uiState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                TransferActionButton(
                    text = stringResource(R.string.spotify_transfer_start),
                    onClick = onStartFromUrl,
                    enabled = uiState.playlistUrlInput.isNotBlank(),
                    isPrimary = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (uiState.isSpotifyAuthenticated) {
            item(key = "library_spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.height(SettingsDimensions.SectionSpacing))
            }

            item(key = "library_header", contentType = "section_header") {
                Text(
                    text = stringResource(R.string.spotify_transfer_your_library),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }

            item(key = "library_header_gap", contentType = "spacer") {
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (uiState.isLoadingSources) {
                item(key = "loading_sources", contentType = "loader") {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            } else {
                val allOptions =
                    buildList {
                        if (uiState.likedSongsCount > 0) {
                            add(
                                TransferPlaylistOption(
                                    id = "liked_songs",
                                    name = likedSongsTitle,
                                    trackCount = uiState.likedSongsCount,
                                    thumbnailUrl = null,
                                    isLikedSongs = true,
                                ),
                            )
                        }
                        addAll(uiState.userPlaylists)
                    }

                itemsIndexed(
                    items = allOptions,
                    key = { _, option -> option.id },
                    contentType = { _, _ -> "playlist_option" },
                ) { index, option ->
                    Column {
                        PlaylistSourceRow(
                            option = option,
                            index = index,
                            count = allOptions.size,
                            onClick = { onSelectPlaylist(option) },
                        )
                        if (index < allOptions.lastIndex) {
                            Spacer(modifier = Modifier.height(SettingsDimensions.SegmentGap))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistSourceRow(
    option: TransferPlaylistOption,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    val shape = segmentedSettingsItemShape(index, count)
    val position = yumaSegmentPosition(index, count)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .yumaClickable(onClick = onClick)
                .yumaGlassCard(shape = shape, position = position)
                .clip(shape)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (option.thumbnailUrl != null) {
            AsyncImage(
                model = option.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(SettingsDimensions.BadgeCornerRadius)),
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(SettingsDimensions.BadgeCornerRadius))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(if (option.isLikedSongs) R.drawable.favorite else R.drawable.spotify_icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.spotify_transfer_tracks_count, option.trackCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Icon(
            painter = painterResource(R.drawable.ic_arrow_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatchingContent(
    uiState: SpotifyTransferUiState,
    listState: LazyListState,
    hazeState: HazeState,
    contentPadding: PaddingValues,
    onCancel: () -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier =
            Modifier
                .fillMaxSize()
                .hazeSource(hazeState),
        contentPadding = contentPadding,
    ) {
        item(key = "matching_card", contentType = "matching_card") {
            TransferSectionCard(
                title =
                    if (uiState.isFetchingSourceTracks) {
                        stringResource(R.string.spotify_transfer_loading_tracks)
                    } else {
                        stringResource(R.string.spotify_transfer_matching)
                    },
                subtitle = uiState.sourceName.ifBlank { null },
                iconResId = R.drawable.spotify_icon,
            ) {
                if (uiState.isFetchingSourceTracks || uiState.totalTracks == 0) {
                    LinearWavyProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                } else {
                    val progress =
                        (uiState.processedTracks.toFloat() / uiState.totalTracks.toFloat())
                            .coerceIn(0f, 1f)
                    LinearWavyProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.spotify_transfer_progress, uiState.processedTracks, uiState.totalTracks),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatPill(
                        label = stringResource(R.string.spotify_transfer_matched),
                        count = uiState.matchedCount,
                    )
                    StatPill(
                        label = stringResource(R.string.spotify_transfer_needs_look),
                        count = uiState.needsLookCount,
                    )
                    StatPill(
                        label = stringResource(R.string.spotify_transfer_not_found),
                        count = uiState.notFoundCount,
                    )
                    StatPill(
                        label = stringResource(R.string.spotify_transfer_duplicates),
                        count = uiState.duplicateCount,
                    )
                }

                TransferActionButton(
                    text = stringResource(R.string.cancel),
                    onClick = onCancel,
                    isPrimary = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ReviewContent(
    uiState: SpotifyTransferUiState,
    listState: LazyListState,
    hazeState: HazeState,
    contentPadding: PaddingValues,
    onFilterChange: (TransferReviewFilter) -> Unit,
    onTrackClick: (TransferTrackItem) -> Unit,
    onSavePlaylist: () -> Unit,
    onCancel: () -> Unit,
) {
    val skippedCount = remember(uiState.items) { uiState.items.count { it.status == TransferMatchStatus.Skipped } }
    val filteredItems =
        remember(uiState.items, uiState.reviewFilter) {
            when (uiState.reviewFilter) {
                TransferReviewFilter.All -> uiState.items
                TransferReviewFilter.NeedsLook -> uiState.items.filter { it.status == TransferMatchStatus.NeedsLook }
                TransferReviewFilter.NotFound -> uiState.items.filter { it.status == TransferMatchStatus.NotFound }
                TransferReviewFilter.Skipped -> uiState.items.filter { it.status == TransferMatchStatus.Skipped }
            }
        }

    LazyColumn(
        state = listState,
        modifier =
            Modifier
                .fillMaxSize()
                .hazeSource(hazeState),
        contentPadding = contentPadding,
    ) {
        item(key = "review_header_card", contentType = "review_header") {
            TransferSectionCard(
                title = stringResource(R.string.spotify_transfer_review_title),
                subtitle = stringResource(R.string.spotify_transfer_review_subtitle),
                iconResId = R.drawable.playlist_import,
            ) {
                if (!uiState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = uiState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TransferActionButton(
                        text = stringResource(R.string.cancel),
                        onClick = onCancel,
                        isPrimary = false,
                        modifier = Modifier.weight(1f),
                    )
                    TransferActionButton(
                        text = stringResource(R.string.spotify_transfer_create_playlist),
                        onClick = onSavePlaylist,
                        enabled = uiState.matchedCount > 0,
                        isPrimary = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item(key = "review_header_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(SettingsDimensions.SectionSpacing))
        }

        item(key = "review_filters", contentType = "filter_chips") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "filter_needs_look") {
                    YumaChip(
                        label = stringResource(R.string.spotify_transfer_filter_needs_look, uiState.needsLookCount),
                        selected = uiState.reviewFilter == TransferReviewFilter.NeedsLook,
                        onClick = { onFilterChange(TransferReviewFilter.NeedsLook) },
                    )
                }
                item(key = "filter_not_found") {
                    YumaChip(
                        label = stringResource(R.string.spotify_transfer_filter_not_found, uiState.notFoundCount),
                        selected = uiState.reviewFilter == TransferReviewFilter.NotFound,
                        onClick = { onFilterChange(TransferReviewFilter.NotFound) },
                    )
                }
                item(key = "filter_skipped") {
                    YumaChip(
                        label = stringResource(R.string.spotify_transfer_filter_skipped, skippedCount),
                        selected = uiState.reviewFilter == TransferReviewFilter.Skipped,
                        onClick = { onFilterChange(TransferReviewFilter.Skipped) },
                    )
                }
                item(key = "filter_all") {
                    YumaChip(
                        label = stringResource(R.string.spotify_transfer_filter_all, uiState.items.size),
                        selected = uiState.reviewFilter == TransferReviewFilter.All,
                        onClick = { onFilterChange(TransferReviewFilter.All) },
                    )
                }
            }
        }

        item(key = "review_filters_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(SettingsDimensions.SectionSpacing))
        }

        itemsIndexed(
            items = filteredItems,
            key = { _, item -> "track_${item.index}_${item.spotifyTrack.id}" },
            contentType = { _, _ -> "review_track" },
        ) { index, item ->
            val track = item.spotifyTrack
            val subtitle =
                buildString {
                    append(track.artists.joinToString(", ") { it.name })
                    val picked = item.selectedCandidate
                    if (picked != null) {
                        append(" • ")
                        append(picked.title)
                    }
                }
            val statusLabel =
                when (item.status) {
                    TransferMatchStatus.Matched -> stringResource(R.string.spotify_transfer_matched)
                    TransferMatchStatus.NeedsLook -> stringResource(R.string.spotify_transfer_needs_look)
                    TransferMatchStatus.NotFound -> stringResource(R.string.spotify_transfer_not_found)
                    TransferMatchStatus.Skipped -> stringResource(R.string.spotify_transfer_skipped)
                }

            Column {
                YumaTrackRow(
                    title = track.name,
                    subtitle = subtitle,
                    thumbnailUrl = SpotifyTransferViewModel.trackThumbnail(track),
                    durationMs = track.durationMs.toLong(),
                    isExplicit = track.explicit,
                    onClick = { onTrackClick(item) },
                    style = YumaTrackRowStyle.Segmented,
                    segmentIndex = index,
                    segmentCount = filteredItems.size,
                    showLikedIcon = false,
                    showDownloadIcon = false,
                    trailingContent = {
                        Box(
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(SettingsDimensions.BadgeCornerRadius))
                                    .background(
                                        when (item.status) {
                                            TransferMatchStatus.Matched -> MaterialTheme.colorScheme.primaryContainer
                                            TransferMatchStatus.NeedsLook -> MaterialTheme.colorScheme.secondaryContainer
                                            TransferMatchStatus.NotFound -> MaterialTheme.colorScheme.errorContainer
                                            TransferMatchStatus.Skipped -> MaterialTheme.colorScheme.surfaceContainerHighest
                                        },
                                    ).padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color =
                                    when (item.status) {
                                        TransferMatchStatus.Matched -> MaterialTheme.colorScheme.onPrimaryContainer
                                        TransferMatchStatus.NeedsLook -> MaterialTheme.colorScheme.onSecondaryContainer
                                        TransferMatchStatus.NotFound -> MaterialTheme.colorScheme.onErrorContainer
                                        TransferMatchStatus.Skipped -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    },
                )
                if (index < filteredItems.lastIndex) {
                    Spacer(modifier = Modifier.height(SettingsDimensions.SegmentGap))
                }
            }
        }
    }
}

@Composable
private fun SavingContent(
    sourceName: String,
    contentPadding: PaddingValues,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator()
            Text(
                text = stringResource(R.string.spotify_transfer_saving),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (sourceName.isNotBlank()) {
                Text(
                    text = sourceName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompleteContent(
    summary: TransferSummary,
    listState: LazyListState,
    hazeState: HazeState,
    contentPadding: PaddingValues,
    onOpenPlaylist: () -> Unit,
    onTransferAnother: () -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier =
            Modifier
                .fillMaxSize()
                .hazeSource(hazeState),
        contentPadding = contentPadding,
    ) {
        item(key = "complete_card", contentType = "complete_card") {
            TransferSectionCard(
                title = stringResource(R.string.spotify_transfer_complete_title),
                subtitle = summary.playlistName,
                iconResId = R.drawable.check,
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatPill(
                        label = stringResource(R.string.spotify_transfer_added),
                        count = summary.added,
                    )
                    StatPill(
                        label = stringResource(R.string.spotify_transfer_duplicates),
                        count = summary.duplicates,
                    )
                    StatPill(
                        label = stringResource(R.string.spotify_transfer_skipped),
                        count = summary.skipped,
                    )
                    StatPill(
                        label = stringResource(R.string.spotify_transfer_not_found),
                        count = summary.notFound,
                    )
                }

                TransferActionButton(
                    text = stringResource(R.string.spotify_transfer_open_playlist),
                    onClick = onOpenPlaylist,
                    isPrimary = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                TransferActionButton(
                    text = stringResource(R.string.spotify_transfer_another),
                    onClick = onTransferAnother,
                    isPrimary = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun TransferActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPrimary: Boolean = true,
) {
    val shape = RoundedCornerShape(SettingsDimensions.GroupCardCornerRadius)
    val containerColor =
        when {
            !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
            isPrimary -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.secondaryContainer
        }
    val contentColor =
        when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            isPrimary -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSecondaryContainer
        }

    Box(
        modifier =
            modifier
                .height(48.dp)
                .yumaClickable(enabled = enabled, onClick = onClick)
                .clip(shape)
                .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun ReviewCandidateSheet(
    item: TransferTrackItem,
    searchQuery: String,
    isSearching: Boolean,
    searchResults: List<TransferCandidate>,
    onDismiss: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPickCandidate: (TransferCandidate) -> Unit,
    onSkip: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val displayCandidates = searchResults.ifEmpty { item.alternatives }
    val videoTag = stringResource(R.string.spotify_transfer_video_tag)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape =
            RoundedCornerShape(
                topStart = SettingsDimensions.BottomSheetCornerRadius,
                topEnd = SettingsDimensions.BottomSheetCornerRadius,
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.spotifyTrack.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.spotifyTrack.artists.joinToString(", ") { it.name },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = onSkip) {
                    Text(stringResource(R.string.spotify_transfer_skip_track))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.spotify_transfer_search_ytm)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    shape = RoundedCornerShape(SettingsDimensions.GroupCardCornerRadius),
                )
                Button(
                    onClick = onSearch,
                    enabled = searchQuery.isNotBlank() && !isSearching,
                    shape = RoundedCornerShape(SettingsDimensions.GroupCardCornerRadius),
                    modifier = Modifier.height(54.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.search),
                        contentDescription = stringResource(R.string.spotify_transfer_search_ytm),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (isSearching) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (displayCandidates.isEmpty()) {
                Text(
                    text = stringResource(R.string.spotify_transfer_no_candidates),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                Text(
                    text = stringResource(R.string.spotify_transfer_candidates),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                LazyColumn(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(320.dp),
                ) {
                    itemsIndexed(
                        items = displayCandidates,
                        key = { _, candidate -> "cand_${candidate.id}" },
                        contentType = { _, _ -> "candidate_row" },
                    ) { index, candidate ->
                        val subtitle =
                            if (candidate.isVideo) {
                                "${candidate.artistText} • $videoTag"
                            } else {
                                candidate.artistText
                            }
                        Column {
                            YumaTrackRow(
                                title = candidate.title,
                                subtitle = subtitle,
                                thumbnailUrl = candidate.thumbnailUrl,
                                durationMs = (candidate.durationSec ?: 0) * 1000L,
                                isExplicit = candidate.explicit,
                                isSelected = item.selectedCandidate?.id == candidate.id,
                                onClick = { onPickCandidate(candidate) },
                                style = YumaTrackRowStyle.Segmented,
                                segmentIndex = index,
                                segmentCount = displayCandidates.size,
                                showLikedIcon = false,
                                showDownloadIcon = false,
                            )
                            if (index < displayCandidates.lastIndex) {
                                Spacer(modifier = Modifier.height(SettingsDimensions.SegmentGap))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferSectionCard(
    title: String,
    subtitle: String? = null,
    iconResId: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cardShape = segmentedSettingsItemShape(0, 1)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .yumaGlassCard(shape = cardShape, position = YumaSegmentPosition.Single)
                .clip(cardShape),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(SettingsDimensions.BadgeCornerRadius))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(iconResId),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun StatPill(
    label: String,
    count: Int,
) {
    val yumaColors = LocalYumaColors.current
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(SettingsDimensions.BadgeCornerRadius))
                .background(yumaColors.glassBackground)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
