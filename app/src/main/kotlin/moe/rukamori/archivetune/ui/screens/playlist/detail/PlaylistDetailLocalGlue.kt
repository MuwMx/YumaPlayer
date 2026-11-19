/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.LikeSource
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.MenuState
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistDownloadStateHolder
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistSuggestionsSection

internal class LocalPlaylistGlue(
    val editable: Boolean,
    val liked: Boolean,
    val playlistName: String?,
    val dialogState: LocalPlaylistDetailDialogState,
    val onPickCover: () -> Unit,
    val onDeletePlaylist: () -> Unit,
)

@Composable
internal fun rememberLocalPlaylistGlue(
    uiState: PlaylistDetailUiState,
    onCoverPicked: (String?) -> Unit,
    onDeletePlaylist: () -> Unit,
): LocalPlaylistGlue? {
    val editable = uiState.editable
    if (uiState.routeKind !is PlaylistRouteKind.Local || editable == null) return null
    val dialogState = LocalPlaylistDetailDialogState.remember()
    val pickCoverLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            onCoverPicked(uri?.toString())
        }
    return LocalPlaylistGlue(
        editable = editable,
        liked = uiState.localLiked,
        playlistName = uiState.localPlaylistName,
        dialogState = dialogState,
        onPickCover = { pickCoverLauncher.launch(arrayOf("image/*")) },
        onDeletePlaylist = onDeletePlaylist,
    )
}

internal fun LazyListScope.localPlaylistSuggestionsItem(show: Boolean) {
    if (!show) return
    item(key = PLAYLIST_DETAIL_KEY_SUGGESTIONS, contentType = CONTENT_TYPE_PLAYLIST_DETAIL_SUGGESTIONS) {
        PlaylistSuggestionsSection(
            modifier = Modifier.padding(vertical = 16.dp),
        )
    }
}

@Composable
internal fun LocalPlaylistHeroActionsOrUnified(
    uiState: PlaylistDetailUiState,
    onIntent: (PlaylistDetailUiIntent) -> Unit,
    localGlue: LocalPlaylistGlue?,
    playerConnection: PlayerConnection,
    downloadHolder: PlaylistDownloadStateHolder,
    title: String,
    visibleTracks: List<PlaylistTrack>,
) {
    if (localGlue == null) {
        PlaylistDetailHeroActionsHost(
            uiState = uiState,
            onIntent = onIntent,
            playerConnection = playerConnection,
            downloadHolder = downloadHolder,
            title = title,
            tracks = visibleTracks,
        )
        return
    }
    PlaylistDetailHeroActionsHost(
        uiState = uiState,
        onIntent = onIntent,
        playerConnection = playerConnection,
        downloadHolder = downloadHolder,
        title = title,
        tracks = visibleTracks,
        leadingAction =
            localPlaylistHeroLeadingAction(
                editable = localGlue.editable,
                liked = localGlue.liked,
                onDelete = { localGlue.dialogState.showDelete = true },
                onToggleLike = { onIntent(PlaylistDetailUiIntent.ToggleLocalLike) },
            ),
        localOnRemoveDownloads = {
            onIntent(PlaylistDetailUiIntent.RemoveLocalDownloads(localGlue.editable))
        },
    )
}

internal fun localPlaylistLikeSourceHint(browseId: String?): LikeSource? =
    if (browseId?.startsWith("spotify:") == true) {
        LikeSource.SPOTIFY
    } else {
        null
    }

@Composable
internal fun localPlaylistTrailingAndDialogsOrUnified(
    uiState: PlaylistDetailUiState,
    playlistId: String,
    onIntent: (PlaylistDetailUiIntent) -> Unit,
    menuState: MenuState,
    tracks: List<PlaylistTrack>,
    localGlue: LocalPlaylistGlue?,
    onStartSelection: () -> Unit = {},
): (@Composable () -> Unit)? {
    if (localGlue != null) {
        LocalPlaylistDetailDialogsHost(
            dialogState = localGlue.dialogState,
            playlistName = localGlue.playlistName,
            editable = localGlue.editable,
            onRename = { name -> onIntent(PlaylistDetailUiIntent.RenamePlaylist(name)) },
            onDeletePlaylist = localGlue.onDeletePlaylist,
            onPickCover = localGlue.onPickCover,
        )
        if (localGlue.editable) {
            val editLabel = stringResource(R.string.edit)
            return {
                IconButton(
                    onClick = { localGlue.dialogState.showEditChooser = true },
                    onLongClick = {},
                ) {
                    Icon(
                        painter = painterResource(R.drawable.edit),
                        contentDescription = editLabel,
                    )
                }
            }
        }
        val syncLabel = stringResource(R.string.sync_playlist)
        return {
            IconButton(
                onClick = { onIntent(PlaylistDetailUiIntent.Refresh) },
                onLongClick = {},
            ) {
                Icon(
                    painter = painterResource(R.drawable.sync),
                    contentDescription = syncLabel,
                )
            }
        }
    }
    return renderPlaylistDetailTrailingAction(
        uiState = uiState,
        playlistId = playlistId,
        menuState = menuState,
        tracks = tracks,
        onStartSelection = onStartSelection,
    )
}
