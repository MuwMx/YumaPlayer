/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistDownloadStateHolder
import moe.rukamori.archivetune.ui.settings.SettingsAnimations
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.ui.utils.HeaderDownloadItem
import moe.rukamori.archivetune.ui.utils.HeaderDownloadState
import moe.rukamori.archivetune.ui.utils.sendAddMissingDownloads

@Composable
internal fun PlaylistDetailHeroActionsHost(
    uiState: PlaylistDetailUiState,
    onIntent: (PlaylistDetailUiIntent) -> Unit,
    playerConnection: PlayerConnection,
    downloadHolder: PlaylistDownloadStateHolder,
    title: String,
    tracks: List<PlaylistTrack>,
    modifier: Modifier = Modifier,
    leadingAction: (@Composable () -> Unit)? = null,
    localOnRemoveDownloads: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var showRemoveDownloadDialog by remember { mutableStateOf(false) }
    if (showRemoveDownloadDialog) {
        PlaylistDetailRemoveDownloadDialog(
            playlistName = title,
            songIds = tracks.map { it.id },
            onDismiss = { showRemoveDownloadDialog = false },
            onConfirm = localOnRemoveDownloads,
        )
    }

    val routeKind = uiState.routeKind
    val spotifyLeadingAction: (@Composable () -> Unit)? =
        if (routeKind is PlaylistRouteKind.Spotify) {
            { PlaylistDetailHeroSyncButton(onReload = { onIntent(PlaylistDetailUiIntent.Refresh) }) }
        } else {
            null
        }

    val onlineLeadingAction: (@Composable () -> Unit)? =
        if (routeKind is PlaylistRouteKind.Online) {
            onlinePlaylistLeadingAction(
                isLikedPlaylist = uiState.isOnlineLikedPlaylist,
                isBookmarked = uiState.isOnlineBookmarked,
                hasRadio = uiState.onlineEndpoints.radioEndpoint != null,
                onToggleBookmark = { onIntent(PlaylistDetailUiIntent.ToggleOnlineBookmark) },
                onPlayRadio = { onPlaylistDetailRadio(uiState.onlineEndpoints, playerConnection) },
            )
        } else {
            null
        }

    val currentDownloadState by downloadHolder.state.collectAsStateWithLifecycle()

    PlaylistDetailHeroActions(
        modifier = modifier,
        capabilities = uiState.capabilities,
        downloadState = currentDownloadState.downloadState,
        playbackEnabled =
            tracks.isNotEmpty() ||
                !(routeKind is PlaylistRouteKind.Spotify || routeKind is PlaylistRouteKind.Cache),
        dimDisabled = routeKind is PlaylistRouteKind.Cache,
        onPlay = {
            onPlaylistDetailPlay(
                routeKind = routeKind,
                onlineEndpoints = uiState.onlineEndpoints,
                playerConnection = playerConnection,
                title = title,
                tracks = tracks,
            )
        },
        onShuffle = {
            onPlaylistDetailShuffle(
                routeKind = routeKind,
                onlineEndpoints = uiState.onlineEndpoints,
                playerConnection = playerConnection,
                title = title,
                tracks = tracks,
            )
        },
        onDownload = {
            when (currentDownloadState.downloadState) {
                HeaderDownloadState.Completed -> showRemoveDownloadDialog = true
                else -> {
                    downloadHolder.setDismissed(false)
                    sendAddMissingDownloads(
                        context = context,
                        songs =
                            tracks.map { track ->
                                HeaderDownloadItem(
                                    id = track.id,
                                    title = track.title,
                                )
                            },
                        downloads = currentDownloadState.downloads,
                    )
                }
            }
        },
        onAddToQueue = {
            onPlaylistDetailAddToQueue(
                playerConnection = playerConnection,
                tracks = tracks,
            )
        },
        leadingAction = spotifyLeadingAction ?: onlineLeadingAction ?: leadingAction,
    )
}

@Composable
private fun PlaylistDetailHeroSyncButton(onReload: () -> Unit) {
    val syncLabel = stringResource(R.string.spotify_reload_playlist)
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .yumaClickable(
                    pressedScale = SettingsAnimations.PressScale,
                    onClick = onReload,
                ).yumaGlassCard(
                    shape = CircleShape,
                    backgroundColor = LocalYumaColors.current.glassBackground,
                ).clip(CircleShape)
                .semantics(mergeDescendants = true) {
                    contentDescription = syncLabel
                    role = Role.Button
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.sync),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
        )
    }
}
