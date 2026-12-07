/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.InnerTubeCookieKey
import moe.rukamori.archivetune.constants.SpotifyConnectedKey
import moe.rukamori.archivetune.constants.ThumbnailCornerRadius
import moe.rukamori.archivetune.db.entities.Playlist
import moe.rukamori.archivetune.db.entities.PlaylistEntity
import moe.rukamori.archivetune.innertube.utils.hasYouTubeLoginCookie
import moe.rukamori.archivetune.models.PlaylistSource
import moe.rukamori.archivetune.models.playlistSource
import moe.rukamori.archivetune.playlistcopy.CopyFailure
import moe.rukamori.archivetune.playlistcopy.CopyFailureReason
import moe.rukamori.archivetune.playlistcopy.PlaylistCopyDestination
import moe.rukamori.archivetune.playlistcopy.PlaylistCopyRequest
import moe.rukamori.archivetune.playlistcopy.PlaylistCopySource
import moe.rukamori.archivetune.playlistcopy.PlaylistCopyStage
import moe.rukamori.archivetune.playlistcopy.PlaylistCopyState
import moe.rukamori.archivetune.playlistcopy.PlaylistCopyViewModel
import moe.rukamori.archivetune.ui.component.YumaPopupSheet
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.menu.addtoplaylist.playlistsForAddToPlaylist
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.ui.theme.yumaSegmentPosition
import moe.rukamori.archivetune.utils.rememberPreference

private const val MAX_LISTED_FAILURES = 5

private sealed interface CopyRowItem {
    val key: String

    data class Action(
        override val key: String,
        val label: String,
        val supporting: String? = null,
        val onClick: () -> Unit,
    ) : CopyRowItem

    data class Existing(
        val playlist: Playlist,
    ) : CopyRowItem {
        override val key: String = "existing:${playlist.id}"
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlaylistCopyDialog(
    source: PlaylistCopySource,
    onDismiss: () -> Unit,
    viewModel: PlaylistCopyViewModel = hiltViewModel(),
) {
    val manager = viewModel.manager
    val state by manager.state.collectAsStateWithLifecycle()
    val database = LocalDatabase.current
    val playlists by database.playlistsByCreateDateAsc().collectAsStateWithLifecycle(initialValue = emptyList())
    val (cookie) = rememberPreference(InnerTubeCookieKey, "")
    val (spotifyConnected) = rememberPreference(SpotifyConnectedKey, false)
    val isLoggedIn = remember(cookie) { hasYouTubeLoginCookie(cookie) }
    val targets = remember(playlists, isLoggedIn, source) { copyTargets(playlists, isLoggedIn, source) }
    val editableCopy =
        (source as? PlaylistCopySource.Spotify)?.let { spotify ->
            playlists.firstOrNull { it.playlist.spotifySourceId == spotify.playlistId }
        }

    LaunchedEffect(Unit) {
        if (manager.state.value is PlaylistCopyState.Success || manager.state.value is PlaylistCopyState.Failure) {
            manager.dismiss()
        }
    }

    val close = {
        manager.dismiss()
        onDismiss()
    }

    Dialog(
        onDismissRequest = close,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.setDimAmount(0f)
        }

        YumaPopupSheet(
            visible = true,
            onDismiss = close,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            val yumaColors = LocalYumaColors.current
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.playlist_add),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.copy_to_playlist),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = close,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = stringResource(R.string.close_dialog),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                when (val current = state) {
                    PlaylistCopyState.Idle -> {
                        val editableLabel =
                            stringResource(
                                if (editableCopy == null) R.string.make_editable_copy else R.string.update_editable_copy,
                            )
                        val editableSupporting = stringResource(R.string.editable_copy_description)
                        val newPersonalLabel = stringResource(R.string.copy_new_personal)
                        val newYouTubeLabel = stringResource(R.string.copy_new_youtube)
                        val newSpotifyLabel = stringResource(R.string.copy_new_spotify)

                        val rows =
                            buildList {
                                if (source is PlaylistCopySource.Spotify) {
                                    add(
                                        CopyRowItem.Action(
                                            key = "action:editable_copy",
                                            label = editableLabel,
                                            supporting = editableSupporting,
                                            onClick = { manager.startEditableCopy(source) },
                                        ),
                                    )
                                }
                                add(
                                    CopyRowItem.Action(
                                        key = "action:new_personal",
                                        label = newPersonalLabel,
                                        onClick = {
                                            manager.start(
                                                PlaylistCopyRequest(source, PlaylistCopyDestination.NewPersonal(source.name)),
                                            )
                                        },
                                    ),
                                )
                                if (isLoggedIn) {
                                    add(
                                        CopyRowItem.Action(
                                            key = "action:new_youtube",
                                            label = newYouTubeLabel,
                                            onClick = {
                                                manager.start(
                                                    PlaylistCopyRequest(source, PlaylistCopyDestination.NewYouTube(source.name)),
                                                )
                                            },
                                        ),
                                    )
                                }
                                if (spotifyConnected) {
                                    add(
                                        CopyRowItem.Action(
                                            key = "action:new_spotify",
                                            label = newSpotifyLabel,
                                            onClick = {
                                                manager.start(
                                                    PlaylistCopyRequest(source, PlaylistCopyDestination.NewSpotify(source.name)),
                                                )
                                            },
                                        ),
                                    )
                                }
                                targets.forEach { target ->
                                    add(CopyRowItem.Existing(target))
                                }
                            }

                        Text(
                            text = stringResource(R.string.copy_choose_target),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp),
                        ) {
                            itemsIndexed(
                                items = rows,
                                key = { _, item -> item.key },
                            ) { index, item ->
                                val rowShape =
                                    remember(index, rows.size) {
                                        segmentedRowShape(index, rows.size)
                                    }
                                val position =
                                    remember(index, rows.size) {
                                        yumaSegmentPosition(index, rows.size)
                                    }
                                val coverShape = RoundedCornerShape(ThumbnailCornerRadius)

                                when (item) {
                                    is CopyRowItem.Action -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .yumaClickable(onClick = item.onClick)
                                                    .yumaGlassCard(
                                                        shape = rowShape,
                                                        backgroundColor = yumaColors.glassBackground,
                                                        borderColor = yumaColors.glassBorder,
                                                        strokeWidth = SettingsDimensions.GlassBorderThickness,
                                                        position = position,
                                                    )
                                                    .clip(rowShape)
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier =
                                                    Modifier
                                                        .size(48.dp)
                                                        .clip(coverShape)
                                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.add),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                )
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = item.label,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                item.supporting?.let { supporting ->
                                                    Text(
                                                        text = supporting,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    is CopyRowItem.Existing -> {
                                        val target = item.playlist
                                        val thumbnailUrl = target.thumbnails.firstOrNull() ?: target.playlist.thumbnailUrl
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .yumaClickable {
                                                        manager.start(
                                                            PlaylistCopyRequest(source, PlaylistCopyDestination.Existing(target.id)),
                                                        )
                                                    }
                                                    .yumaGlassCard(
                                                        shape = rowShape,
                                                        backgroundColor = yumaColors.glassBackground,
                                                        borderColor = yumaColors.glassBorder,
                                                        strokeWidth = SettingsDimensions.GlassBorderThickness,
                                                        position = position,
                                                    )
                                                    .clip(rowShape)
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                        ) {
                                            AsyncImage(
                                                model = thumbnailUrl,
                                                contentDescription = null,
                                                placeholder = painterResource(R.drawable.queue_music),
                                                error = painterResource(R.drawable.queue_music),
                                                contentScale = ContentScale.Crop,
                                                modifier =
                                                    Modifier
                                                        .size(48.dp)
                                                        .clip(coverShape),
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = target.playlist.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(
                                                        text = pluralStringResource(R.plurals.n_song, target.songCount, target.songCount),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    ) {
                                                        Text(
                                                            text = target.playlist.sourceLabel(),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is PlaylistCopyState.Running -> {
                        val progress = current.progress
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                        ) {
                            CircularWavyProgressIndicator()
                            Text(
                                text =
                                    when (progress.stage) {
                                        PlaylistCopyStage.READING -> stringResource(R.string.copy_reading)
                                        PlaylistCopyStage.MATCHING ->
                                            stringResource(R.string.copy_matching, progress.completed, progress.total)
                                        PlaylistCopyStage.WRITING -> stringResource(R.string.copy_writing)
                                    },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    is PlaylistCopyState.Success -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = pluralStringResource(R.plurals.copy_complete, current.result.added, current.result.added),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FailureList(current.result.failed)
                        }
                    }

                    is PlaylistCopyState.Failure -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.copy_failed),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                            FailureList(current.failed)
                        }
                    }
                }

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (val current = state) {
                        is PlaylistCopyState.Success -> {
                            val hasRetryable = current.result.failed.any { it.reason != CopyFailureReason.LOCAL_FILE }
                            if (hasRetryable) {
                                CopySheetFooterButton(
                                    text = stringResource(R.string.copy_retry_missing),
                                    isPrimary = true,
                                    onClick = manager::retry,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            CopySheetFooterButton(
                                text = stringResource(R.string.close_dialog),
                                isPrimary = !hasRetryable,
                                onClick = close,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        is PlaylistCopyState.Failure -> {
                            CopySheetFooterButton(
                                text = stringResource(R.string.retry),
                                isPrimary = true,
                                onClick = manager::retry,
                                modifier = Modifier.weight(1f),
                            )
                            CopySheetFooterButton(
                                text = stringResource(R.string.close_dialog),
                                isPrimary = false,
                                onClick = close,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        is PlaylistCopyState.Running, PlaylistCopyState.Idle -> {
                            CopySheetFooterButton(
                                text = stringResource(R.string.cancel_button),
                                isPrimary = false,
                                onClick = close,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun segmentedRowShape(
    index: Int,
    total: Int,
): RoundedCornerShape {
    val large = SettingsDimensions.SegmentedCornerLarge
    val small = SettingsDimensions.SegmentedCornerSmall
    return when {
        total <= 1 -> RoundedCornerShape(large)
        index == 0 ->
            RoundedCornerShape(
                topStart = large,
                topEnd = large,
                bottomEnd = small,
                bottomStart = small,
            )
        index == total - 1 ->
            RoundedCornerShape(
                topStart = small,
                topEnd = small,
                bottomEnd = large,
                bottomStart = large,
            )
        else -> RoundedCornerShape(small)
    }
}

@Composable
private fun CopySheetFooterButton(
    text: String,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val yumaColors = LocalYumaColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .height(46.dp)
                .yumaClickable(onClick = onClick)
                .yumaGlassCard(
                    shape = CircleShape,
                    backgroundColor =
                        if (isPrimary) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            yumaColors.glassBackground
                        },
                    borderColor =
                        if (isPrimary) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            yumaColors.glassBorder
                        },
                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                )
                .clip(CircleShape),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium,
            color =
                if (isPrimary) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun PlaylistEntity.toCopySource(): PlaylistCopySource =
    when (playlistSource()) {
        PlaylistSource.SPOTIFY -> PlaylistCopySource.Spotify(spotifyId.orEmpty(), name, thumbnailUrl)
        PlaylistSource.YOUTUBE -> PlaylistCopySource.YouTube(browseId.orEmpty(), name, thumbnailUrl)
        PlaylistSource.PERSONAL -> PlaylistCopySource.Personal(id, name, thumbnailUrl)
    }

private val PlaylistCopySource.name: String
    get() =
        when (this) {
            is PlaylistCopySource.Spotify -> name
            is PlaylistCopySource.YouTube -> name
            is PlaylistCopySource.Personal -> name
        }

internal fun copyTargets(
    playlists: List<Playlist>,
    isLoggedIn: Boolean,
    source: PlaylistCopySource,
): List<Playlist> =
    playlistsForAddToPlaylist(playlists).filter { playlist ->
        val isSource =
            when (source) {
                is PlaylistCopySource.Personal -> playlist.id == source.playlistId
                is PlaylistCopySource.YouTube -> playlist.playlist.browseId == source.browseId
                is PlaylistCopySource.Spotify -> false
            }
        !isSource &&
            when (playlist.playlist.playlistSource()) {
                PlaylistSource.PERSONAL -> true
                PlaylistSource.YOUTUBE -> isLoggedIn && playlist.playlist.isEditable
                PlaylistSource.SPOTIFY -> false
            }
    }

@Composable
private fun PlaylistEntity.sourceLabel(): String =
    stringResource(
        when (playlistSource()) {
            PlaylistSource.SPOTIFY -> R.string.spotify_integration
            PlaylistSource.YOUTUBE -> R.string.youtube_synced
            PlaylistSource.PERSONAL -> R.string.personal_label
        },
    )

@Composable
private fun FailureList(failed: List<CopyFailure>) {
    if (failed.isEmpty()) return
    Text(
        text = pluralStringResource(R.plurals.copy_missing, failed.size, failed.size),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
    failed.take(MAX_LISTED_FAILURES).forEach { failure ->
        val reason =
            stringResource(
                when (failure.reason) {
                    CopyFailureReason.NO_MATCH -> R.string.copy_reason_no_match
                    CopyFailureReason.SEARCH_FAILED -> R.string.copy_reason_search_failed
                    CopyFailureReason.LOCAL_FILE -> R.string.copy_reason_local_file
                },
            )
        Text(
            text = stringResource(R.string.copy_failure_item, failure.title, failure.artist, reason),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
