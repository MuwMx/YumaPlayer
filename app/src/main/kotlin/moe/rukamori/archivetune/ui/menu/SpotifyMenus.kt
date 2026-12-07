/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.menu

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import coil3.compose.AsyncImage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.ListThumbnailSize
import moe.rukamori.archivetune.constants.ThumbnailCornerRadius
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyMapper
import moe.rukamori.archivetune.spotify.SpotifyPageTargets
import moe.rukamori.archivetune.spotify.SpotifyPlaybackResolver
import moe.rukamori.archivetune.spotify.SpotifyTracksQueue
import moe.rukamori.archivetune.spotify.auth.SpotifyAuthManager
import moe.rukamori.archivetune.spotify.models.SpotifyAlbum
import moe.rukamori.archivetune.spotify.models.SpotifyArtist
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.sync.SpotifyLibraryMutations
import moe.rukamori.archivetune.spotify.toPlaceholderId
import moe.rukamori.archivetune.ui.component.DefaultDialog
import moe.rukamori.archivetune.ui.component.EditPlaylistDialog
import moe.rukamori.archivetune.ui.component.ItemThumbnail
import moe.rukamori.archivetune.ui.component.ListItem
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.component.MenuSurfaceSection
import moe.rukamori.archivetune.ui.component.NewAction
import moe.rukamori.archivetune.ui.component.NewActionGrid
import moe.rukamori.archivetune.ui.component.NewMenuItem
import moe.rukamori.archivetune.ui.component.YumaPopupSheet
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.ui.utils.ShowMediaInfoContent
import moe.rukamori.archivetune.ui.utils.resize
import moe.rukamori.archivetune.utils.isTrackLiked
import moe.rukamori.archivetune.utils.joinByBullet

private suspend fun <T> spotifyResultWithTokenRetry(
    context: Context,
    block: suspend () -> Result<T>,
): Result<T> {
    val first = block()
    val error = first.exceptionOrNull()
    if ((error as? Spotify.SpotifyException)?.statusCode != 401) return first
    val refreshed = SpotifyAuthManager.get(context).refreshAccessToken()
    return if (refreshed.isSuccess) block() else first
}

internal fun enqueueSpotifyTrack(
    scope: CoroutineScope,
    track: SpotifyTrack,
    database: MusicDatabase,
    playerConnection: PlayerConnection?,
    playNext: Boolean,
) {
    if (playerConnection == null) return
    scope.launch {
        val item = SpotifyPlaybackResolver.resolveToMediaItem(track, database) ?: return@launch
        withContext(Dispatchers.Main) {
            if (playNext) {
                playerConnection.playNext(item)
            } else {
                playerConnection.addToQueue(item)
            }
        }
    }
}

@Composable
fun SpotifyTrackMenu(
    track: SpotifyTrack,
    navController: NavController,
    onPlay: (() -> Unit)? = null,
    playlistId: String? = null,
    trackOccurrence: Int = 0,
    onRemovedFromPlaylist: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current
    val database = playerConnection?.service?.database ?: LocalDatabase.current
    val syncUtils = playerConnection?.service?.syncUtils
    val scope = rememberCoroutineScope()
    var showAddToSpotifyPlaylistDialog by remember { mutableStateOf(false) }

    if (showAddToSpotifyPlaylistDialog) {
        SpotifyAddToPlaylistDialog(
            track = track,
            onDismiss = {
                showAddToSpotifyPlaylistDialog = false
                onDismiss()
            },
        )
    }

    val likedKeys by remember(database) {
        database.likedSpotifyTrackKeys().map { it.toSet() }
    }.collectAsStateWithLifecycle(initialValue = emptySet())
    val isLiked = remember(track, likedKeys) { likedKeys.isTrackLiked(track) }

    val thumbnailUrl = remember(track) {
        track.album?.images?.firstOrNull()?.url ?: SpotifyMapper.getTrackThumbnailMedium(track)
    }
    val artistsText = remember(track) { track.artists.joinToString { it.name } }

    SpotifyMenuHeader(
        title = track.name,
        subtitle = artistsText.ifBlank { null },
        thumbnailUrl = thumbnailUrl,
        placeholderIconRes = R.drawable.music_note,
        trailingContent = {
            if (syncUtils != null) {
                IconButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            SpotifyLibraryMutations.toggleTrackLike(track, database, syncUtils)
                        }
                    },
                ) {
                    Icon(
                        painter = painterResource(if (isLiked) R.drawable.favorite else R.drawable.favorite_border),
                        tint = if (isLiked) MaterialTheme.colorScheme.error else LocalContentColor.current,
                        contentDescription = null,
                    )
                }
            }
        },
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
                            icon = { MenuActionIcon(R.drawable.play) },
                            text = stringResource(R.string.play),
                            onClick = {
                                onDismiss()
                                if (onPlay != null) {
                                    onPlay()
                                } else if (playerConnection != null) {
                                    scope.launch {
                                        val meta = SpotifyPlaybackResolver.resolveToMetadata(track, database)
                                        if (meta != null) {
                                            playerConnection.playQueue(
                                                SpotifyTracksQueue(
                                                    title = track.name,
                                                    allTracks = listOf(track),
                                                    startIndex = 0,
                                                    preloadItem = meta,
                                                    totalCount = 1,
                                                    hasCustomOrder = true,
                                                ),
                                            )
                                        }
                                    }
                                }
                            },
                        ),
                    )
                    if (playerConnection != null) {
                        add(
                            NewAction(
                                icon = { MenuActionIcon(R.drawable.playlist_play) },
                                text = stringResource(R.string.play_next),
                                onClick = {
                                    onDismiss()
                                    enqueueSpotifyTrack(scope, track, database, playerConnection, playNext = true)
                                },
                            ),
                        )
                        add(
                            NewAction(
                                icon = { MenuActionIcon(R.drawable.queue_music) },
                                text = stringResource(R.string.add_to_queue),
                                onClick = {
                                    onDismiss()
                                    enqueueSpotifyTrack(scope, track, database, playerConnection, playNext = false)
                                },
                            ),
                        )
                        add(
                            NewAction(
                                icon = { MenuActionIcon(R.drawable.radio) },
                                text = stringResource(R.string.start_radio),
                                onClick = {
                                    onDismiss()
                                    scope.launch {
                                        val meta = SpotifyPlaybackResolver.resolveToMetadata(track, database)
                                        if (meta != null) {
                                            withContext(Dispatchers.Main) {
                                                playerConnection.playQueue(YouTubeQueue.radio(meta))
                                            }
                                        }
                                    }
                                },
                            ),
                        )
                    }
                    if (track.id.isNotBlank()) {
                        add(
                            NewAction(
                                icon = { MenuActionIcon(R.drawable.ic_share) },
                                text = stringResource(R.string.share),
                                onClick = {
                                    onDismiss()
                                    shareUrl(context, "https://open.spotify.com/track/${track.id}")
                                },
                            ),
                        )
                    }
                    add(
                        NewAction(
                            icon = { MenuActionIcon(R.drawable.ic_about) },
                            text = stringResource(R.string.details),
                            onClick = {
                                scope.launch {
                                    val meta = SpotifyPlaybackResolver.resolveToMetadata(track, database)
                                    withContext(Dispatchers.Main) {
                                        if (meta != null) {
                                            menuState.show {
                                                ShowMediaInfoContent(
                                                    videoId = meta.id,
                                                    onDismiss = menuState::dismiss,
                                                )
                                            }
                                        } else {
                                            onDismiss()
                                            Toast.makeText(context, R.string.page_not_found_on_youtube, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                        ),
                    )
                },
            )
        }

        val albumId = track.album?.id?.takeIf { it.isNotBlank() }
        val primaryArtist = track.artists.firstOrNull()
        val navCount = (if (albumId != null) 1 else 0) + (if (primaryArtist != null) 1 else 0)
        if (navCount > 0) {
            item {
                Spacer(modifier = Modifier.height(12.dp))
            }

            item {
                MenuSurfaceSection {
                    var idx = 0
                    if (albumId != null) {
                        NewMenuItem(
                            headlineContent = { Text(text = stringResource(R.string.view_album)) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.album),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                onDismiss()
                                navController.navigate("spotify_album/$albumId")
                            },
                            index = idx++,
                            count = navCount,
                        )
                    }
                    if (primaryArtist != null) {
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
                                        songId = track.toPlaceholderId() ?: track.id,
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
                            index = idx,
                            count = navCount,
                        )
                    }
                }
            }
        }

        val canModifySpotify = Spotify.isAuthenticated() && track.id.isNotBlank()
        val isReadOnlyOfficialPlaylist =
            playlistId != null && (playlistId.startsWith("37i9dQZF1") || playlistId.startsWith("37i9dQZEVX"))
        val canRemoveFromPlaylist = canModifySpotify && !playlistId.isNullOrBlank() && !isReadOnlyOfficialPlaylist
        val playlistActionCount = (if (canModifySpotify) 1 else 0) + (if (canRemoveFromPlaylist) 1 else 0)
        if (playlistActionCount > 0) {
            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
            item {
                MenuSurfaceSection {
                    var idx = 0
                    if (canModifySpotify) {
                        NewMenuItem(
                            headlineContent = { Text(text = stringResource(R.string.add_to_spotify_playlist)) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.playlist_add),
                                    contentDescription = null,
                                )
                            },
                            onClick = { showAddToSpotifyPlaylistDialog = true },
                            index = idx++,
                            count = playlistActionCount,
                        )
                    }
                    if (canRemoveFromPlaylist) {
                        NewMenuItem(
                            headlineContent = { Text(text = stringResource(R.string.remove_from_playlist)) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.delete),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                val targetPlaylistId = playlistId ?: return@NewMenuItem
                                scope.launch(Dispatchers.IO) {
                                    val result =
                                        spotifyResultWithTokenRetry(context) {
                                            Spotify.removeTrackFromPlaylist(targetPlaylistId, track.id, trackOccurrence)
                                        }
                                    withContext(Dispatchers.Main) {
                                        if (result.isSuccess) {
                                            onRemovedFromPlaylist?.invoke()
                                            onDismiss()
                                        } else {
                                            Toast.makeText(context, R.string.spotify_playlist_action_failed, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            index = idx,
                            count = playlistActionCount,
                        )
                    }
                }
            }
        }
    }
}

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
    val scope = rememberCoroutineScope()
    val thumbnailUrl = remember(playlist) { SpotifyMapper.getPlaylistThumbnail(playlist) }
    val trackCount = playlist.tracks?.total ?: 0
    val countText = if (trackCount > 0) pluralStringResource(R.plurals.n_track, trackCount, trackCount) else null
    val subtitle = joinByBullet(playlist.owner?.displayName, countText).ifBlank { null }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showUnfollowDialog by remember { mutableStateOf(false) }

    val canModify = Spotify.isAuthenticated() && playlist.id.isNotBlank()
    val canRename =
        canModify &&
            (Spotify.username == null || playlist.owner?.id == null || playlist.owner?.id == Spotify.username)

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

        item {
            NewActionGrid(
                actions = buildList {
                    add(
                        NewAction(
                            icon = { MenuActionIcon(R.drawable.queue_music) },
                            text = stringResource(R.string.view_all),
                            onClick = {
                                onDismiss()
                                onOpen()
                            },
                        ),
                    )
                    if (playlist.id.isNotBlank()) {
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
                    }
                },
            )
        }

        val actionCount = (if (canRename) 1 else 0) + (if (canModify) 1 else 0)
        if (actionCount > 0) {
            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
            item {
                MenuSurfaceSection {
                    var idx = 0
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
                            headlineContent = { Text(text = stringResource(R.string.remove_from_library)) },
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
private fun SpotifyAddToPlaylistDialog(
    track: SpotifyTrack,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val yumaColors = LocalYumaColors.current
    var playlists by remember { mutableStateOf<List<SpotifyPlaylist>?>(null) }

    LaunchedEffect(Unit) {
        val loaded =
            withContext(Dispatchers.IO) {
                val all = spotifyResultWithTokenRetry(context) { Spotify.myPlaylists(limit = 50) }.getOrNull()?.items.orEmpty()
                val username = Spotify.username
                if (username.isNullOrBlank()) all else all.filter { it.owner?.id == null || it.owner?.id == username }
            }
        playlists = loaded
    }

    Dialog(
        onDismissRequest = onDismiss,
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
            onDismiss = onDismiss,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.add_to_spotify_playlist),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                val items = playlists
                when {
                    items == null -> {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularWavyProgressIndicator()
                        }
                    }
                    items.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.spotify_no_sources),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                    else -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 420.dp),
                        ) {
                            items(
                                items = items,
                                key = { target -> target.id },
                            ) { target ->
                                val rowShape = RoundedCornerShape(16.dp)
                                val coverShape = RoundedCornerShape(ThumbnailCornerRadius)
                                val coverUrl = SpotifyMapper.getPlaylistThumbnail(target)?.resize(200, 200)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .yumaClickable {
                                                scope.launch(Dispatchers.IO) {
                                                    val result =
                                                        spotifyResultWithTokenRetry(context) {
                                                            Spotify.addTracksToPlaylist(target.id, listOf(track.id))
                                                        }
                                                    withContext(Dispatchers.Main) {
                                                        if (result.isSuccess) {
                                                            Toast
                                                                .makeText(
                                                                    context,
                                                                    context.getString(R.string.added_to_playlist, target.name),
                                                                    Toast.LENGTH_SHORT,
                                                                ).show()
                                                            onDismiss()
                                                        } else {
                                                            Toast
                                                                .makeText(
                                                                    context,
                                                                    R.string.spotify_playlist_action_failed,
                                                                    Toast.LENGTH_SHORT,
                                                                ).show()
                                                        }
                                                    }
                                                }
                                            }
                                            .yumaGlassCard(
                                                shape = rowShape,
                                                backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                                borderColor = yumaColors.glassBorder,
                                                strokeWidth = SettingsDimensions.GlassBorderThickness,
                                            )
                                            .clip(rowShape)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    AsyncImage(
                                        model = coverUrl,
                                        contentDescription = null,
                                        placeholder = painterResource(R.drawable.queue_music),
                                        error = painterResource(R.drawable.queue_music),
                                        contentScale = ContentScale.Crop,
                                        modifier =
                                            Modifier
                                                .size(ListThumbnailSize)
                                                .clip(coverShape),
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = target.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        target.tracks?.total?.let { count ->
                                            Text(
                                                text = pluralStringResource(R.plurals.n_track, count, count),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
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

@Composable
private fun SpotifyMenuHeader(
    title: String,
    subtitle: String?,
    thumbnailUrl: String?,
    placeholderIconRes: Int,
    isCircular: Boolean = false,
    trailingContent: @Composable () -> Unit = {},
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        ListItem(
            title = title,
            subtitle = subtitle,
            thumbnailContent = {
                ItemThumbnail(
                    thumbnailUrl = thumbnailUrl?.resize(200, 200),
                    isActive = false,
                    isPlaying = false,
                    shape = if (isCircular) CircleShape else RoundedCornerShape(ThumbnailCornerRadius),
                    placeholderIconRes = placeholderIconRes,
                    modifier = Modifier.size(ListThumbnailSize),
                )
            },
            trailingContent = { trailingContent() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        )
    }
}

@Composable
private fun MenuActionIcon(resId: Int) {
    Icon(
        painter = painterResource(resId),
        contentDescription = null,
        modifier = Modifier.size(28.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun spotifyMenuContentPadding(): PaddingValues =
    PaddingValues(
        start = 0.dp,
        top = 0.dp,
        end = 0.dp,
        bottom = 8.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding(),
    )

private fun shareUrl(context: Context, url: String) {
    val intent = Intent().apply {
        action = Intent.ACTION_SEND
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    context.startActivity(Intent.createChooser(intent, null))
}
