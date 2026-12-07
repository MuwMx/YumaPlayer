/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.menu

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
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
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyLibraryRepository
import moe.rukamori.archivetune.spotify.SpotifyMapper
import moe.rukamori.archivetune.spotify.SpotifyPageTargets
import moe.rukamori.archivetune.spotify.SpotifyPlaceholders
import moe.rukamori.archivetune.spotify.SpotifyPlaybackResolver
import moe.rukamori.archivetune.spotify.SpotifyTracksQueue
import moe.rukamori.archivetune.spotify.auth.SpotifyAuthManager
import moe.rukamori.archivetune.spotify.models.SpotifyAlbum
import moe.rukamori.archivetune.spotify.models.SpotifyArtist
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.sync.SpotifyLibraryMutations
import moe.rukamori.archivetune.spotify.toPlaceholderId
import moe.rukamori.archivetune.spotify.toPlaceholderMetadata
import moe.rukamori.archivetune.ui.component.CreatePlaylistSheetContent
import moe.rukamori.archivetune.ui.component.DefaultDialog
import moe.rukamori.archivetune.ui.component.EditPlaylistDialog
import moe.rukamori.archivetune.ui.component.ItemThumbnail
import moe.rukamori.archivetune.ui.component.ListItem
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.component.MenuSurfaceSection
import moe.rukamori.archivetune.ui.component.NewAction
import moe.rukamori.archivetune.ui.component.NewActionGrid
import moe.rukamori.archivetune.ui.component.NewMenuItem
import moe.rukamori.archivetune.ui.component.PlaylistCreateTarget
import moe.rukamori.archivetune.ui.component.YumaChip
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.ui.theme.yumaSegmentPosition
import moe.rukamori.archivetune.ui.utils.ShowMediaInfoContent
import moe.rukamori.archivetune.ui.utils.resize
import moe.rukamori.archivetune.utils.isTrackLiked
import moe.rukamori.archivetune.utils.joinByBullet
import timber.log.Timber

private enum class TrackMenuStep {
    MAIN,
    ADD_TO_PLAYLIST,
    CREATE_PLAYLIST,
}

private enum class AddToPlaylistSort {
    DATE_UPDATED,
    DATE_ADDED,
    NAME,
}

@EntryPoint
@InstallIn(SingletonComponent::class)
private interface SpotifyMenusEntryPoint {
    fun spotifyLibraryRepository(): SpotifyLibraryRepository
}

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
    var playlists by remember { mutableStateOf<List<SpotifyPlaylist>?>(null) }
    var playlistsRefreshKey by remember { mutableIntStateOf(0) }
    var selectedPlaylistIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sortMode by remember { mutableStateOf(AddToPlaylistSort.DATE_UPDATED) }
    var isSearchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSubmittingAdd by remember { mutableStateOf(false) }

    BackHandler(enabled = step != TrackMenuStep.MAIN) {
        step =
            if (step == TrackMenuStep.CREATE_PLAYLIST) {
                TrackMenuStep.ADD_TO_PLAYLIST
            } else {
                TrackMenuStep.MAIN
            }
    }

    LaunchedEffect(step, playlistsRefreshKey) {
        if (step == TrackMenuStep.ADD_TO_PLAYLIST && (playlists == null || playlistsRefreshKey > 0)) {
            val loaded =
                withContext(Dispatchers.IO) {
                    val all =
                        spotifyResultWithTokenRetry(context) {
                            Spotify.myPlaylists(limit = 50)
                        }.getOrNull()?.items.orEmpty()
                    val username = Spotify.username
                    if (username.isNullOrBlank()) {
                        all
                    } else {
                        all.filter { it.owner?.id == null || it.owner?.id == username }
                    }
                }
            playlists = loaded
        }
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
}

            TrackMenuStep.ADD_TO_PLAYLIST -> {
                val yumaColors = LocalYumaColors.current
                val displayedPlaylists =
                    remember(playlists, searchQuery, sortMode) {
                        val base = playlists.orEmpty()
                        val filtered =
                            if (searchQuery.isBlank()) {
                                base
                            } else {
                                base.filter { it.name.contains(searchQuery, ignoreCase = true) }
                            }
                        when (sortMode) {
                            AddToPlaylistSort.DATE_UPDATED -> filtered
                            AddToPlaylistSort.DATE_ADDED -> filtered.asReversed()
                            AddToPlaylistSort.NAME -> filtered.sortedBy { it.name.lowercase() }
                        }
                    }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = { step = TrackMenuStep.MAIN },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_right),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.graphicsLayer(scaleX = -1f),
                            )
                        }
                        Text(
                            text = stringResource(R.string.add_to_playlist),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                isSearchVisible = !isSearchVisible
                                if (!isSearchVisible) searchQuery = ""
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(if (isSearchVisible) R.drawable.close else R.drawable.search),
                                contentDescription = stringResource(R.string.search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { step = TrackMenuStep.CREATE_PLAYLIST },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.add),
                                contentDescription = stringResource(R.string.create_playlist),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    AnimatedVisibility(visible = isSearchVisible) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(text = stringResource(R.string.search)) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors =
                                OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = yumaColors.glassBorder,
                                    focusedContainerColor = yumaColors.glassBackground,
                                    unfocusedContainerColor = yumaColors.glassBackground,
                                ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        YumaChip(
                            label = stringResource(R.string.sort_date_updated),
                            selected = sortMode == AddToPlaylistSort.DATE_UPDATED,
                            onClick = { sortMode = AddToPlaylistSort.DATE_UPDATED },
                        )
                        YumaChip(
                            label = stringResource(R.string.sort_date_added),
                            selected = sortMode == AddToPlaylistSort.DATE_ADDED,
                            onClick = { sortMode = AddToPlaylistSort.DATE_ADDED },
                        )
                        YumaChip(
                            label = stringResource(R.string.sort_by_name),
                            selected = sortMode == AddToPlaylistSort.NAME,
                            onClick = { sortMode = AddToPlaylistSort.NAME },
                        )
                    }

                    val items = playlists
                    when {
                        items == null -> {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height(160.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularWavyProgressIndicator()
                            }
                        }
                        displayedPlaylists.isEmpty() -> {
                            Text(
                                text =
                                    stringResource(
                                        if (searchQuery.isNotBlank()) {
                                            R.string.ai_model_no_results
                                        } else {
                                            R.string.spotify_no_sources
                                        },
                                    ),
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
                                        .heightIn(max = 360.dp),
                            ) {
                                itemsIndexed(
                                    items = displayedPlaylists,
                                    key = { _, target -> target.id },
                                ) { index, target ->
                                    val isSelected = target.id in selectedPlaylistIds
                                    val rowShape =
                                        remember(index, displayedPlaylists.size) {
                                            val large = SettingsDimensions.SegmentedCornerLarge
                                            val small = SettingsDimensions.SegmentedCornerSmall
                                            when {
                                                displayedPlaylists.size <= 1 -> RoundedCornerShape(large)
                                                index == 0 ->
                                                    RoundedCornerShape(
                                                        topStart = large,
                                                        topEnd = large,
                                                        bottomEnd = small,
                                                        bottomStart = small,
                                                    )
                                                index == displayedPlaylists.size - 1 ->
                                                    RoundedCornerShape(
                                                        topStart = small,
                                                        topEnd = small,
                                                        bottomEnd = large,
                                                        bottomStart = large,
                                                    )
                                                else -> RoundedCornerShape(small)
                                            }
                                        }
                                    val position =
                                        remember(index, displayedPlaylists.size) {
                                            yumaSegmentPosition(index, displayedPlaylists.size)
                                        }
                                    val coverShape = RoundedCornerShape(ThumbnailCornerRadius)
                                    val coverUrl = SpotifyMapper.getPlaylistThumbnail(target)?.resize(200, 200)

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .yumaClickable {
                                                    selectedPlaylistIds =
                                                        if (isSelected) {
                                                            selectedPlaylistIds - target.id
                                                        } else {
                                                            selectedPlaylistIds + target.id
                                                        }
                                                }
                                                .yumaGlassCard(
                                                    shape = rowShape,
                                                    backgroundColor =
                                                        if (isSelected) {
                                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                                        } else {
                                                            yumaColors.glassBackground
                                                        },
                                                    borderColor =
                                                        if (isSelected) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            yumaColors.glassBorder
                                                        },
                                                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                                                    position = position,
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
                                                    .size(48.dp)
                                                    .clip(coverShape),
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = target.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                target.tracks?.total?.let { count ->
                                                    Text(
                                                        text = pluralStringResource(R.plurals.n_track, count, count),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.playlist_target_spotify),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier =
                                                Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .then(
                                                        if (isSelected) {
                                                            Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                                                        } else {
                                                            Modifier.border(
                                                                width = 1.5.dp,
                                                                color = yumaColors.glassBorder,
                                                                shape = CircleShape,
                                                            )
                                                        },
                                                    ),
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    painter = painterResource(R.drawable.check),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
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
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .yumaClickable(enabled = !isSubmittingAdd, onClick = onDismiss)
                                    .yumaGlassCard(
                                        shape = CircleShape,
                                        backgroundColor = yumaColors.glassBackground,
                                        borderColor = yumaColors.glassBorder,
                                        strokeWidth = SettingsDimensions.GlassBorderThickness,
                                    )
                                    .clip(CircleShape),
                        ) {
                            Text(
                                text = stringResource(R.string.cancel),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        val canSubmit = selectedPlaylistIds.isNotEmpty() && !isSubmittingAdd
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .yumaClickable(enabled = canSubmit) {
                                        val targetIds = selectedPlaylistIds.toList()
                                        val selectedPlaylists = displayedPlaylists.filter { it.id in selectedPlaylistIds }
                                        isSubmittingAdd = true
                                        scope.launch(Dispatchers.IO) {
                                            var successCount = 0
                                            var lastErrorName: String? = null
                                            targetIds.forEach { targetId ->
                                                val result =
                                                    spotifyResultWithTokenRetry(context) {
                                                        Spotify.addTracksToPlaylist(targetId, listOf(track.id))
                                                    }
                                                if (result.isSuccess) {
                                                    successCount++
                                                } else {
                                                    lastErrorName = result.exceptionOrNull()?.let { it::class.simpleName }
                                                }
                                            }
                                            if (successCount > 0) {
                                                Timber.tag("SpotifySync").i(
                                                    "add_tracks count=1 targets=%d success=%d outcome=ok",
                                                    targetIds.size,
                                                    successCount,
                                                )
                                            } else {
                                                Timber.tag("SpotifySync").w(
                                                    "add_tracks count=1 targets=%d outcome=error error=%s",
                                                    targetIds.size,
                                                    lastErrorName ?: "Unknown",
                                                )
                                            }
                                            withContext(Dispatchers.Main) {
                                                isSubmittingAdd = false
                                                if (successCount > 0) {
                                                    val label =
                                                        selectedPlaylists
                                                            .firstOrNull()
                                                            ?.name
                                                            ?: targetIds.first()
                                                    Toast
                                                        .makeText(
                                                            context,
                                                            context.getString(R.string.added_to_playlist, label),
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
                                        shape = CircleShape,
                                        backgroundColor =
                                            if (canSubmit) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                yumaColors.glassBackground
                                            },
                                        borderColor =
                                            if (canSubmit) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                yumaColors.glassBorder
                                            },
                                        strokeWidth = SettingsDimensions.GlassBorderThickness,
                                    )
                                    .clip(CircleShape),
                        ) {
                            Text(
                                text =
                                    if (selectedPlaylistIds.isNotEmpty()) {
                                        stringResource(R.string.add_count, selectedPlaylistIds.size)
                                    } else {
                                        stringResource(R.string.add)
                                    },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color =
                                    if (canSubmit) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    },
                            )
                        }
                    }
                }
            }

            TrackMenuStep.CREATE_PLAYLIST -> {
                CreatePlaylistSheetContent(
                    defaultTarget = PlaylistCreateTarget.SPOTIFY,
                    showHeaderBack = true,
                    onBack = { step = TrackMenuStep.ADD_TO_PLAYLIST },
                    onCancel = { step = TrackMenuStep.ADD_TO_PLAYLIST },
                    onCreated = { _, createdId ->
                        playlistsRefreshKey++
                        if (!createdId.isNullOrBlank()) {
                            selectedPlaylistIds = selectedPlaylistIds + createdId
                        }
                        step = TrackMenuStep.ADD_TO_PLAYLIST
                    },
                )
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
