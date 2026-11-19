/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.playlist.source.PlaylistTrackOrigin
import moe.rukamori.archivetune.playlistcopy.PlaylistCopySource
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.MenuState
import moe.rukamori.archivetune.ui.menu.PlaylistCopyDialog
import moe.rukamori.archivetune.ui.menu.SelectionSongMenu
import moe.rukamori.archivetune.ui.menu.YouTubePlaylistMenu

@Composable
internal fun renderPlaylistDetailTrailingAction(
    uiState: PlaylistDetailUiState,
    playlistId: String,
    menuState: MenuState,
    tracks: List<PlaylistTrack>,
    onStartSelection: () -> Unit = {},
): (@Composable () -> Unit)? {
    return when (uiState.routeKind) {
        is PlaylistRouteKind.Auto -> {
            val moreOptions = stringResource(R.string.more_options)
            val action: @Composable () -> Unit = {
                IconButton(
                    onClick = {
                        val autoSongs =
                            tracks.mapNotNull { track ->
                                (track.origin as? PlaylistTrackOrigin.Auto)?.song
                            }
                        menuState.show {
                            SelectionSongMenu(
                                songSelection = autoSongs,
                                onDismiss = menuState::dismiss,
                                clearAction = {},
                            )
                        }
                    },
                    onLongClick = {},
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_horiz),
                        contentDescription = moreOptions,
                    )
                }
            }
            action
        }

        PlaylistRouteKind.Spotify -> {
            val action: @Composable () -> Unit = {
                SpotifyCopyPlaylistAction(
                    playlistId = playlistId,
                    playlistName = uiState.header?.title,
                    thumbnailUrl = uiState.header?.thumbnailUrl,
                )
            }
            action
        }

        PlaylistRouteKind.Online -> {
            val menuLabel = stringResource(R.string.more_options)
            val coroutineScope = rememberCoroutineScope()
            val action: @Composable () -> Unit = {
                IconButton(
                    onClick = {
                        val playlist = uiState.onlinePlaylistMenuItem ?: return@IconButton
                        val onlineSongs =
                            tracks.mapNotNull { track ->
                                (track.origin as? PlaylistTrackOrigin.Online)?.songItem
                            }
                        menuState.show {
                            YouTubePlaylistMenu(
                                playlist = playlist,
                                songs = onlineSongs,
                                coroutineScope = coroutineScope,
                                onDismiss = menuState::dismiss,
                                selectAction = onStartSelection,
                                canSelect = true,
                            )
                        }
                    },
                    onLongClick = {},
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = menuLabel,
                    )
                }
            }
            action
        }

        PlaylistRouteKind.Local,
        PlaylistRouteKind.Cache,
        is PlaylistRouteKind.Top,
        -> null
    }
}

@Composable
private fun SpotifyCopyPlaylistAction(
    playlistId: String,
    playlistName: String?,
    thumbnailUrl: String?,
) {
    var showCopyDialog by remember { mutableStateOf(false) }
    val copyLabel = stringResource(R.string.copy_to_playlist)
    IconButton(
        onClick = { showCopyDialog = true },
        onLongClick = {},
    ) {
        Icon(
            painter = painterResource(R.drawable.playlist_add),
            contentDescription = copyLabel,
        )
    }
    if (showCopyDialog && playlistName != null) {
        PlaylistCopyDialog(
            source =
                PlaylistCopySource.Spotify(
                    playlistId = playlistId,
                    name = playlistName,
                    thumbnailUrl = thumbnailUrl,
                ),
            onDismiss = { showCopyDialog = false },
        )
    }
}
