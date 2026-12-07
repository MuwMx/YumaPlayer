/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.menu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyMapper
import moe.rukamori.archivetune.spotify.SpotifyPageTargets
import moe.rukamori.archivetune.spotify.SpotifyPlaybackResolver
import moe.rukamori.archivetune.spotify.SpotifyTracksQueue
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.sync.SpotifyLibraryMutations
import moe.rukamori.archivetune.spotify.toPlaceholderId
import moe.rukamori.archivetune.spotify.toPlaceholderMetadata
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.component.MenuSurfaceSection
import moe.rukamori.archivetune.ui.component.NewAction
import moe.rukamori.archivetune.ui.component.NewActionGrid
import moe.rukamori.archivetune.ui.component.NewMenuItem
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.utils.ShowMediaInfoContent
import moe.rukamori.archivetune.utils.isTrackLiked
import timber.log.Timber


private enum class TrackMenuStep {
    MAIN,
    ADD_TO_PLAYLIST,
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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

    var step by remember { mutableStateOf(TrackMenuStep.MAIN) }

    BackHandler(enabled = step != TrackMenuStep.MAIN) {
        step = TrackMenuStep.MAIN
    }

    val likedKeys by remember(database) {
        database.likedSpotifyTrackKeys().map { it.toSet() }
    }.collectAsStateWithLifecycle(initialValue = emptySet())
    val isLiked = remember(track, likedKeys) { likedKeys.isTrackLiked(track) }

    val thumbnailUrl = remember(track) {
        track.album?.images?.firstOrNull()?.url ?: SpotifyMapper.getTrackThumbnailMedium(track)
    }
    val artistsText = remember(track) { track.artists.joinToString { it.name } }

    AnimatedContent(
        targetState = step,
        modifier =
            Modifier
                .fillMaxWidth()
                .animateContentSize(),
        transitionSpec = {
            val isForward = targetState.ordinal > initialState.ordinal
            if (isForward) {
                (slideInHorizontally { it } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 3 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { it } + fadeOut())
            }
        },
        label = "spotifyTrackMenuStep",
    ) { currentStep ->
        when (currentStep) {
            TrackMenuStep.MAIN -> {
                Column(modifier = Modifier.fillMaxWidth()) {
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
        val playlistActionCount = 1 + (if (canRemoveFromPlaylist) 1 else 0)
        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
        item {
            MenuSurfaceSection {
                var idx = 0
                NewMenuItem(
                    headlineContent = { Text(text = stringResource(R.string.add_to_playlist)) },
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.playlist_add),
                            contentDescription = null,
                        )
                    },
                    trailingContent = {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_right),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = { step = TrackMenuStep.ADD_TO_PLAYLIST },
                    index = idx++,
                    count = playlistActionCount,
                )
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
                            val targetPlaylistId = playlistId
                            scope.launch(Dispatchers.IO) {
                                val result =
                                    spotifyResultWithTokenRetry(context) {
                                        Spotify.removeTrackFromPlaylist(targetPlaylistId, track.id, trackOccurrence)
                                    }
                                if (result.isSuccess) {
                                    Timber.tag("SpotifySync").i("remove_tracks count=1 outcome=ok")
                                } else {
                                    val err = result.exceptionOrNull()
                                    Timber.tag("SpotifySync").w(
                                        "remove_tracks count=1 outcome=error error=%s",
                                        err?.let { it::class.simpleName } ?: "Unknown",
                                    )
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

            TrackMenuStep.ADD_TO_PLAYLIST -> {
                UnifiedAddToPlaylistSheetContent(
                    showBackButton = true,
                    onBack = { step = TrackMenuStep.MAIN },
                    allowSyncing = true,
                    onGetSong = {
                        listOfNotNull(
                            track.toPlaceholderMetadata()?.also { database.insert(it) }?.id,
                        )
                    },
                    spotifyTrackIdsOverride = listOfNotNull(track.id.takeIf { it.isNotBlank() }),
                    onDismiss = onDismiss,
                    onAddComplete = { songCount, playlistNames ->
                        val message =
                            when {
                                songCount == 1 && playlistNames.size == 1 ->
                                    context.getString(R.string.added_to_playlist, playlistNames.first())
                                songCount > 1 && playlistNames.size == 1 ->
                                    context.getString(R.string.added_n_songs_to_playlist, songCount, playlistNames.first())
                                songCount == 1 ->
                                    context.getString(R.string.added_to_n_playlists, playlistNames.size)
                                else ->
                                    context.getString(R.string.added_n_songs_to_n_playlists, songCount, playlistNames.size)
                            }
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }
}
