/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 * Contributors: see git history
 */

package moe.rukamori.archivetune.ui.menu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dagger.hilt.android.EntryPointAccessors
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyMapper
import moe.rukamori.archivetune.spotify.SpotifyPageTargets
import moe.rukamori.archivetune.spotify.SpotifyPlaceholders
import moe.rukamori.archivetune.spotify.SpotifyTracksQueue
import moe.rukamori.archivetune.spotify.models.SpotifyAlbum
import moe.rukamori.archivetune.spotify.models.SpotifyArtist
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.toPlaceholderMetadata
import moe.rukamori.archivetune.ui.component.DefaultDialog
import moe.rukamori.archivetune.ui.component.EditPlaylistDialog
import moe.rukamori.archivetune.ui.component.MenuSurfaceSection
import moe.rukamori.archivetune.ui.component.NewAction
import moe.rukamori.archivetune.ui.component.NewActionGrid
import moe.rukamori.archivetune.ui.component.NewMenuItem
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.utils.joinByBullet
import timber.log.Timber


@Composable
fun SpotifyAlbumMenu(
    album: SpotifyAlbum,
    navController: NavController,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val thumbnailUrl = remember(album) { SpotifyMapper.getAlbumThumbnail(album) }
    val artistsText = remember(album) { album.artists.joinToString { it.name } }

    SpotifyMenuHeader(
        title = album.name,
        subtitle = artistsText.ifBlank { null },
        thumbnailUrl = thumbnailUrl,
        placeholderIconRes = R.drawable.album,
    )

    Spacer(modifier = Modifier.height(12.dp))

    LazyColumn(
        contentPadding = spotifyMenuContentPadding(),
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
        }

        item {
            NewActionGrid(
                actions = buildList {
                    add(
                        NewAction(
                            icon = { MenuActionIcon(R.drawable.album) },
                            text = stringResource(R.string.view_album),
                            onClick = {
                                onDismiss()
                                onOpen()
                            },
                        ),
                    )
                    if (album.id.isNotBlank()) {
                        add(
                            NewAction(
                                icon = { MenuActionIcon(R.drawable.ic_share) },
                                text = stringResource(R.string.share),
                                onClick = {
                                    onDismiss()
                                    shareUrl(context, "https://open.spotify.com/album/${album.id}")
                                },
                            ),
                        )
                    }
                },
            )
        }

        val primaryArtist = album.artists.firstOrNull()
        if (primaryArtist != null) {
            item {
                Spacer(modifier = Modifier.height(12.dp))
            }

            item {
                MenuSurfaceSection {
                    NewMenuItem(
                        headlineContent = { Text(text = stringResource(R.string.view_artist)) },
                        leadingContent = {
                            Icon(
                                painter = painterResource(R.drawable.artist),
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            scope.launch {
                                val ytId = SpotifyPageTargets.artistId(
                                    songId = "",
                                    artistId = primaryArtist.id.orEmpty(),
                                    artistName = primaryArtist.name,
                                    database = database,
                                )
                                if (ytId != null) {
                                    onDismiss()
                                    navController.navigate("artist/$ytId")
                                } else {
                                    Toast.makeText(context, R.string.page_not_found_on_youtube, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        index = 0,
                        count = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun SpotifyPlaylistMenu(
    playlist: SpotifyPlaylist,
    navController: NavController,
    onOpen: () -> Unit,
    onPlaylistChanged: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    val repository =
        remember(context) {
            EntryPointAccessors
                .fromApplication(
                    context.applicationContext,
                    SpotifyMenusEntryPoint::class.java,
                ).spotifyLibraryRepository()
        }
    val thumbnailUrl = remember(playlist) { SpotifyMapper.getPlaylistThumbnail(playlist) }
    val trackCount = playlist.tracks?.total ?: 0
    val countText = if (trackCount > 0) pluralStringResource(R.plurals.n_track, trackCount, trackCount) else null
    val subtitle = joinByBullet(playlist.owner?.displayName, countText).ifBlank { null }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showUnfollowDialog by remember { mutableStateOf(false) }

    val hasPlaylistId = playlist.id.isNotBlank()
    val isOfficialPlaylist =
        playlist.id.startsWith("37i9dQZF1") || playlist.id.startsWith("37i9dQZEVX")
    val canModify = Spotify.isAuthenticated() && hasPlaylistId && !isOfficialPlaylist
    val canRename =
        canModify &&
            (Spotify.username == null || playlist.owner?.id == null || playlist.owner?.id == Spotify.username)

    fun launchPlaylistPlayback(shuffled: Boolean) {
        val conn = playerConnection ?: return
        if (!hasPlaylistId) return
        scope.launch {
            val tracks =
                withContext(Dispatchers.IO) {
                    runCatching { repository.playlistTracks(playlist.id) }.getOrNull().orEmpty()
                }
            if (tracks.isNotEmpty()) {
                val queueTracks = if (shuffled) tracks.shuffled() else tracks
                val preload = queueTracks.firstOrNull()?.toPlaceholderMetadata()
                conn.playQueue(
                    SpotifyTracksQueue(
                        title = playlist.name,
                        allTracks = queueTracks,
                        startIndex = 0,
                        preloadItem = preload,
                        totalCount = queueTracks.size,
                        hasCustomOrder = true,
                    ),
                )
                onDismiss()
            } else {
                Toast.makeText(context, R.string.spotify_playlist_action_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchPlaylistEnqueue(playNext: Boolean) {
        val conn = playerConnection ?: return
        if (!hasPlaylistId) return
        scope.launch {
            val mediaItems =
                withContext(Dispatchers.IO) {
                    val tracks = runCatching { repository.playlistTracks(playlist.id) }.getOrNull().orEmpty()
                    val metadataList = tracks.mapNotNull { it.toPlaceholderMetadata() }
                    if (metadataList.isNotEmpty()) {
                        SpotifyPlaceholders.register(metadataList)
                    }
                    metadataList.map { it.toMediaItem() }
                }
            if (mediaItems.isNotEmpty()) {
                if (playNext) {
                    conn.playNext(mediaItems)
                } else {
                    conn.addToQueue(mediaItems)
                }
                onDismiss()
            } else {
                Toast.makeText(context, R.string.spotify_playlist_action_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (showRenameDialog) {
        EditPlaylistDialog(
            initialName = playlist.name,
            onDismiss = { showRenameDialog = false },
            onSave = { newName ->
                showRenameDialog = false
                scope.launch(Dispatchers.IO) {
                    val result = spotifyResultWithTokenRetry(context) { Spotify.renamePlaylist(playlist.id, newName) }
                    withContext(Dispatchers.Main) {
                        if (result.isSuccess) {
                            Toast.makeText(context, R.string.spotify_playlist_renamed, Toast.LENGTH_SHORT).show()
                            onPlaylistChanged?.invoke()
                            onDismiss()
                        } else {
                            Toast.makeText(context, R.string.spotify_playlist_action_failed, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
        )
    }

    if (showUnfollowDialog) {
        DefaultDialog(
            onDismiss = { showUnfollowDialog = false },
            content = {
                Text(
                    text = stringResource(R.string.unfollow_playlist_confirm, playlist.name),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            },
            buttons = {
                TextButton(
                    onClick = { showUnfollowDialog = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        showUnfollowDialog = false
                        scope.launch(Dispatchers.IO) {
                            val result = spotifyResultWithTokenRetry(context) { Spotify.unfollowPlaylist(playlist.id) }
                            if (result.isSuccess) {
                                Timber.tag("SpotifySync").i("delete_playlist playlistId=%s outcome=ok", playlist.id)
                                runCatching { repository.refreshPlaylists() }
                            } else {
                                val err = result.exceptionOrNull()
                                Timber.tag("SpotifySync").w(
                                    "delete_playlist playlistId=%s outcome=error error=%s",
                                    playlist.id,
                                    err?.let { it::class.simpleName } ?: "Unknown",
                                )
                            }
                            withContext(Dispatchers.Main) {
                                if (result.isSuccess) {
                                    Toast.makeText(context, R.string.spotify_playlist_unfollowed, Toast.LENGTH_SHORT).show()
                                    onPlaylistChanged?.invoke()
                                    onDismiss()
                                } else {
                                    Toast.makeText(context, R.string.spotify_playlist_action_failed, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            },
        )
    }

    SpotifyMenuHeader(
        title = playlist.name,
        subtitle = subtitle,
        thumbnailUrl = thumbnailUrl,
        placeholderIconRes = R.drawable.queue_music,
    )

    Spacer(modifier = Modifier.height(12.dp))

    LazyColumn(
        contentPadding = spotifyMenuContentPadding(),
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (hasPlaylistId) {
            item {
                NewActionGrid(
                    actions = buildList {
                        if (playerConnection != null) {
                            add(
                                NewAction(
                                    icon = { MenuActionIcon(R.drawable.play) },
                                    text = stringResource(R.string.play),
                                    onClick = { launchPlaylistPlayback(shuffled = false) },
                                ),
                            )
                            add(
                                NewAction(
                                    icon = { MenuActionIcon(R.drawable.shuffle) },
                                    text = stringResource(R.string.shuffle),
                                    onClick = { launchPlaylistPlayback(shuffled = true) },
                                ),
                            )
                        }
                        add(
                            NewAction(
                                icon = { MenuActionIcon(R.drawable.ic_share) },
                                text = stringResource(R.string.share),
                                onClick = {
                                    onDismiss()
                                    shareUrl(context, "https://open.spotify.com/playlist/${playlist.id}")
                                },
                            ),
                        )
                    },
                )
            }
        }

        val showQueueActions = playerConnection != null && hasPlaylistId
        val showSyncAction = hasPlaylistId
        val actionCount =
            (if (showQueueActions) 2 else 0) +
                (if (showSyncAction) 1 else 0) +
                (if (canRename) 1 else 0) +
                (if (canModify) 1 else 0)
        if (actionCount > 0) {
            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
            item {
                MenuSurfaceSection {
                    var idx = 0
                    if (showQueueActions) {
                        NewMenuItem(
                            headlineContent = { Text(text = stringResource(R.string.play_next)) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.playlist_play),
                                    contentDescription = null,
                                )
                            },
                            onClick = { launchPlaylistEnqueue(playNext = true) },
                            index = idx++,
                            count = actionCount,
                        )
                        NewMenuItem(
                            headlineContent = { Text(text = stringResource(R.string.add_to_queue)) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.queue_music),
                                    contentDescription = null,
                                )
                            },
                            onClick = { launchPlaylistEnqueue(playNext = false) },
                            index = idx++,
                            count = actionCount,
                        )
                    }
                    if (showSyncAction) {
                        NewMenuItem(
                            headlineContent = { Text(text = stringResource(R.string.sync_playlist)) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.sync),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    repository.refreshPlaylists()
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(context, R.string.playlist_synced, Toast.LENGTH_SHORT).show()
                                        onPlaylistChanged?.invoke()
                                        onDismiss()
                                    }
                                }
                            },
                            index = idx++,
                            count = actionCount,
                        )
                    }
                    if (canRename) {
                        NewMenuItem(
                            headlineContent = { Text(text = stringResource(R.string.rename_playlist)) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.edit),
                                    contentDescription = null,
                                )
                            },
                            onClick = { showRenameDialog = true },
                            index = idx++,
                            count = actionCount,
                        )
                    }
                    if (canModify) {
                        NewMenuItem(
                            headlineContent = {
                                Text(
                                    text =
                                        stringResource(
                                            if (canRename) {
                                                R.string.delete_playlist
                                            } else {
                                                R.string.remove_from_library
                                            },
                                        ),
                                )
                            },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.delete),
                                    contentDescription = null,
                                )
                            },
                            onClick = { showUnfollowDialog = true },
                            index = idx,
                            count = actionCount,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SpotifyArtistMenu(
    artist: SpotifyArtist,
    navController: NavController,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val thumbnailUrl = remember(artist) { SpotifyMapper.getArtistThumbnail(artist) }

    SpotifyMenuHeader(
        title = artist.name,
        subtitle = null,
        thumbnailUrl = thumbnailUrl,
        placeholderIconRes = R.drawable.artist,
        isCircular = true,
    )

    Spacer(modifier = Modifier.height(12.dp))

    LazyColumn(
        contentPadding = spotifyMenuContentPadding(),
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
        }

        item {
            NewActionGrid(
                actions = buildList {
                    add(
                        NewAction(
                            icon = { MenuActionIcon(R.drawable.artist) },
                            text = stringResource(R.string.view_artist),
                            onClick = {
                                onDismiss()
                                onOpen()
                            },
                        ),
                    )
                    if (artist.id.isNotBlank()) {
                        add(
                            NewAction(
                                icon = { MenuActionIcon(R.drawable.ic_share) },
                                text = stringResource(R.string.share),
                                onClick = {
                                    onDismiss()
                                    shareUrl(context, "https://open.spotify.com/artist/${artist.id}")
                                },
                            ),
                        )
                    }
                },
            )
        }
    }
}
