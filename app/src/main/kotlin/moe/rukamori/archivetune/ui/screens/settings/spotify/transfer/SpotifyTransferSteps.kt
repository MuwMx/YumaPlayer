/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 * Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.screens.settings.spotify.transfer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import moe.rukamori.archivetune.ui.component.glass.GlassState
import moe.rukamori.archivetune.ui.component.glass.glassRoot
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.spotify.transfer.SpotifyTransferUiState
import moe.rukamori.archivetune.spotify.transfer.SpotifyTransferViewModel
import moe.rukamori.archivetune.spotify.transfer.TransferMatchStatus
import moe.rukamori.archivetune.spotify.transfer.TransferPlaylistOption
import moe.rukamori.archivetune.spotify.transfer.TransferReviewFilter
import moe.rukamori.archivetune.spotify.transfer.TransferSummary
import moe.rukamori.archivetune.spotify.transfer.TransferTrackItem
import moe.rukamori.archivetune.ui.component.YumaChip
import moe.rukamori.archivetune.ui.component.YumaTrackRow
import moe.rukamori.archivetune.ui.component.YumaTrackRowStyle
import moe.rukamori.archivetune.ui.screens.settings.components.segmentedSettingsItemShape
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.ui.theme.yumaSegmentPosition


@Composable
internal fun SelectSourceContent(
    uiState: SpotifyTransferUiState,
    listState: LazyListState,
    glassState: GlassState,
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
                .glassRoot(glassState),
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
internal fun MatchingContent(
    uiState: SpotifyTransferUiState,
    listState: LazyListState,
    glassState: GlassState,
    contentPadding: PaddingValues,
    onCancel: () -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier =
            Modifier
                .fillMaxSize()
                .glassRoot(glassState),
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
internal fun ReviewContent(
    uiState: SpotifyTransferUiState,
    listState: LazyListState,
    glassState: GlassState,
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
                .glassRoot(glassState),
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
internal fun SavingContent(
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
internal fun CompleteContent(
    summary: TransferSummary,
    listState: LazyListState,
    glassState: GlassState,
    contentPadding: PaddingValues,
    onOpenPlaylist: () -> Unit,
    onTransferAnother: () -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier =
            Modifier
                .fillMaxSize()
                .glassRoot(glassState),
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

