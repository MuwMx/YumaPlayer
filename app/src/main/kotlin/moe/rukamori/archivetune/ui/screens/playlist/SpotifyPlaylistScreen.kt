/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.screens.playlist

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.constants.PlaylistSongSortType
import moe.rukamori.archivetune.extensions.togglePlayPause
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playlistcopy.PlaylistCopySource
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyMapper
import moe.rukamori.archivetune.spotify.SpotifyPlaybackResolver
import moe.rukamori.archivetune.spotify.auth.SpotifyAuthManager
import moe.rukamori.archivetune.spotify.SpotifyPlaceholders
import moe.rukamori.archivetune.spotify.spotifyAwareQueue
import moe.rukamori.archivetune.spotify.sync.SpotifyLibraryMutations
import moe.rukamori.archivetune.spotify.toPlaceholderId
import moe.rukamori.archivetune.spotify.toPlaceholderMetadata
import moe.rukamori.archivetune.spotify.SpotifyPlaylistViewModel
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.ui.component.DraggableScrollbar
import moe.rukamori.archivetune.ui.component.ExpressivePullToRefreshBox
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.ImmersiveArtworkTokens
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.component.MenuSurfaceSection
import moe.rukamori.archivetune.ui.component.NewMenuItem
import moe.rukamori.archivetune.ui.component.ProvideArtworkSurface
import moe.rukamori.archivetune.ui.component.YumaDropdownMenu
import moe.rukamori.archivetune.ui.component.YumaDropdownMenuItem
import moe.rukamori.archivetune.ui.component.YumaEmptyState
import moe.rukamori.archivetune.ui.component.YumaMood
import moe.rukamori.archivetune.ui.component.YumaSortPill
import moe.rukamori.archivetune.ui.component.artworkBackground
import moe.rukamori.archivetune.ui.component.rememberArtworkBackground
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import moe.rukamori.archivetune.ui.menu.AddToPlaylistDialog
import moe.rukamori.archivetune.ui.menu.SpotifyTrackMenu
import moe.rukamori.archivetune.ui.scaffold.HeaderHazeBackdrop
import moe.rukamori.archivetune.ui.scaffold.rememberHeaderScrollProgress
import moe.rukamori.archivetune.ui.menu.PlaylistCopyDialog
import moe.rukamori.archivetune.ui.screens.playlist.spotify.SpotifyPlaylistHeader
import moe.rukamori.archivetune.ui.screens.playlist.spotify.spotifyPlaylistTrackRows
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.ui.utils.resize
import moe.rukamori.archivetune.utils.rememberPreference
import timber.log.Timber
import java.text.Collator
import java.util.IdentityHashMap
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyPlaylistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: SpotifyPlaylistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playerConnection = LocalPlayerConnection.current
    val database = playerConnection?.service?.database ?: LocalDatabase.current
    val syncUtils = playerConnection?.service?.syncUtils
    val likedKeys by remember(database) {
        database.likedSpotifyTrackKeys().map { it.toSet() }
    }.collectAsStateWithLifecycle(initialValue = emptySet())
    val scope = rememberCoroutineScope()
    val menuState = LocalMenuState.current
    val haptics = rememberYumaHaptics()
    val isPlaying by playerConnection?.isPlaying?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(false) }
    val mediaMetadata by playerConnection?.mediaMetadata?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf<MediaMetadata?>(null) }
    val playlist = state.playlist
    val tracks = state.tracks
    val lazyListState = rememberLazyListState()
    val hazeState = remember { HazeState() }
    val systemBarsTopPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()

    val showTopBarTitle by remember {
        derivedStateOf { lazyListState.firstVisibleItemIndex > 0 }
    }

    val (disableBlur) = rememberPreference(DisableBlurKey, false)

    val thumbnailUrl =
        remember(playlist) {
            playlist?.let { SpotifyMapper.getPlaylistThumbnail(it)?.resize(544, 544) }
        }

    var isSearching by rememberSaveable { mutableStateOf(false) }
    val hasHeader = !isSearching && playlist != null
    val hasArtworkBackdrop = hasHeader && !thumbnailUrl.isNullOrBlank()
    val headerProgress = rememberHeaderScrollProgress(
        lazyListState = lazyListState,
        hasCollapsibleHeader = hasArtworkBackdrop,
        collapseDistance = ImmersiveArtworkTokens.BackdropHeight,
        standardThreshold = 48.dp,
    )
    val playerAwareInsets = LocalPlayerAwareWindowInsets.current
    val imeInsets = WindowInsets.ime
    val contentInsets = if (hasArtworkBackdrop) {
        playerAwareInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    } else {
        playerAwareInsets
    }
    val contentPadding = contentInsets.union(imeInsets).asPaddingValues()
    var showCopyDialog by rememberSaveable { mutableStateOf(false) }
    var showBatchAddToPlaylistDialog by rememberSaveable { mutableStateOf(false) }
    var selection by rememberSaveable { mutableStateOf(false) }
    var selectedTrackKeys by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var sortType by rememberSaveable { mutableStateOf(PlaylistSongSortType.CUSTOM) }
    var sortDescending by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    val trackKeysByIdentity =
        remember(tracks) {
            val occurrences = HashMap<String, Int>(tracks.size)
            IdentityHashMap<SpotifyTrack, String>(tracks.size).apply {
                tracks.forEach { track ->
                    val occ = occurrences.getOrDefault(track.id, 0)
                    occurrences[track.id] = occ + 1
                    put(track, "spotify_track_${track.id}_$occ")
                }
            }
        }

    fun keyForTrack(index: Int, track: SpotifyTrack): String =
        trackKeysByIdentity[track] ?: "spotify_track_${track.id}_$index"

    val selectedKeySet = remember(selectedTrackKeys) { selectedTrackKeys.toSet() }

    val filteredTracks =
        remember(tracks, query.text) {
            if (query.text.isBlank()) {
                tracks
            } else {
                tracks.filter { track ->
                    track.name.contains(query.text, ignoreCase = true) ||
                        track.artists.any { artist -> artist.name.contains(query.text, ignoreCase = true) } ||
                        track.album?.name?.contains(query.text, ignoreCase = true) == true
                }
            }
        }

    val displayedTracks =
        remember(filteredTracks, sortType, sortDescending) {
            sortSpotifyPlaylistTracks(filteredTracks, sortType, sortDescending)
        }

    val displayedKeys =
        remember(displayedTracks, trackKeysByIdentity) {
            displayedTracks.mapIndexed { index, track -> keyForTrack(index, track) }
        }
    val selectedTracks =
        remember(tracks, selectedKeySet, trackKeysByIdentity) {
            tracks.filterIndexed { index, track ->
                keyForTrack(index, track) in selectedKeySet
            }
        }
    val isAllSelected = displayedKeys.isNotEmpty() && displayedKeys.all { it in selectedKeySet }

    val loadedDurationMs =
        remember(tracks) {
            tracks.sumOf { track -> track.durationMs.toLong() }
        }

    LaunchedEffect(isSearching) {
        if (isSearching) focusRequester.requestFocus()
    }

    if (isSearching && !selection) {
        BackHandler {
            isSearching = false
            query = TextFieldValue()
        }
    }

    BackHandler(enabled = selection) {
        selection = false
        selectedTrackKeys = emptyList()
    }

    fun playPlaylist(
        startIndex: Int = 0,
        shuffled: Boolean = false,
    ) {
        val currentPlaylist = playlist ?: return
        val queueTracks = if (shuffled) tracks.shuffled() else tracks
        if (queueTracks.isEmpty()) return
        val startId = queueTracks[startIndex.coerceIn(queueTracks.indices)].toPlaceholderId() ?: return
        val items = queueTracks.mapNotNull { it.toPlaceholderMetadata() }
        SpotifyPlaceholders.register(items)
        val queueStart = items.indexOfFirst { it.id == startId }.takeIf { it >= 0 } ?: return

        val requestToken = playerConnection?.beginPlayQueueRequest() ?: return
        playerConnection.playQueueIfCurrent(
            spotifyAwareQueue(
                title = currentPlaylist.name,
                items = items,
                startIndex = queueStart,
            ),
            generation = requestToken,
        )
    }

    val artworkBackground = rememberArtworkBackground(thumbnailUrl)

    ExpressivePullToRefreshBox(
        isRefreshing = state.isLoading && tracks.isNotEmpty(),
        onRefresh = viewModel::reload,
        modifier =
            Modifier
                .fillMaxSize()
                .artworkBackground(artworkBackground),
    ) {
        ProvideArtworkSurface(artworkBackground) {
            LazyColumn(
            state = lazyListState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize().hazeSource(hazeState),
        ) {
            if (!isSearching) {
                playlist?.let { currentPlaylist ->
                    item(key = "header") {
                        SpotifyPlaylistHeader(
                            playlist = currentPlaylist,
                            tracksCount = tracks.size,
                            loadedDurationMs = loadedDurationMs,
                            thumbnailUrl = thumbnailUrl,
                            systemBarsTopPadding = systemBarsTopPadding,
                            hasTracks = tracks.isNotEmpty(),
                            isRefreshing = state.isRefreshing,
                            headerProgress = headerProgress,
                            disableBlur = disableBlur,
                            onReload = { viewModel.reload() },
                            onPlay = { playPlaylist() },
                            onShuffle = { playPlaylist(shuffled = true) },
                        )
                    }
                }
                if (tracks.isNotEmpty()) {
                    item(key = "sortHeader", contentType = "sort_header") {
                        SpotifyPlaylistSortHeader(
                            sortType = sortType,
                            sortDescending = sortDescending,
                            onSortTypeChange = { sortType = it },
                            onSortDescendingChange = { sortDescending = it },
                        )
                    }
                }
            }

            if (state.isLoading && tracks.isEmpty()) {
                item(key = "loading") {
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
            }

            state.errorMessage?.let { error ->
                item(key = "error") {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }

            if (!state.isLoading && state.errorMessage == null && filteredTracks.isEmpty()) {
                item(key = "empty") {
                    YumaEmptyState(
                        title =
                            stringResource(
                                if (query.text.isBlank()) {
                                    R.string.spotify_no_tracks
                                } else {
                                    R.string.ai_model_no_results
                                },
                            ),
                        mood = YumaMood.Shrug,
                    )
                }
            }

            spotifyPlaylistTrackRows(
                filteredTracks = displayedTracks,
                mediaMetadata = mediaMetadata,
                isPlaying = isPlaying,
                likedKeys = likedKeys,
                selection = selection,
                selectedTrackKeys = selectedKeySet,
                trackKeyOf = ::keyForTrack,
                onToggleLike = if (syncUtils != null) {
                    { track ->
                        scope.launch(Dispatchers.IO) {
                            SpotifyLibraryMutations.toggleTrackLike(track, database, syncUtils)
                        }
                    }
                } else null,
                onTrackMenuClick = { track ->
                    val trackIndex =
                        tracks.indexOfFirst { item -> item === track }.let { idx ->
                            if (idx >= 0) idx else tracks.indexOf(track)
                        }
                    val occurrence =
                        if (trackIndex > 0) {
                            tracks.subList(0, trackIndex).count { item -> item.id == track.id }
                        } else {
                            0
                        }
                    menuState.show {
                        SpotifyTrackMenu(
                            track = track,
                            navController = navController,
                            onPlay = {
                                val startIndex =
                                    tracks
                                        .indexOfFirst { item -> item.id == track.id }
                                        .takeIf { itemIndex -> itemIndex >= 0 }
                                        ?: 0
                                playPlaylist(startIndex = startIndex)
                            },
                            playlistId = if (state.canModifyTracks) playlist?.id else null,
                            trackOccurrence = occurrence,
                            onRemovedFromPlaylist = { viewModel.reload() },
                            onDismiss = menuState::dismiss,
                        )
                    }
                },
                onTrackLongClick = { track ->
                    haptics.longPress()
                    val trackIndex =
                        tracks.indexOfFirst { item -> item === track }.let { idx ->
                            if (idx >= 0) idx else tracks.indexOf(track)
                        }
                    val key = keyForTrack(trackIndex.coerceAtLeast(0), track)
                    if (!selection) {
                        selection = true
                        selectedTrackKeys = listOf(key)
                    } else {
                        selectedTrackKeys =
                            if (key in selectedKeySet) {
                                selectedTrackKeys - key
                            } else {
                                selectedTrackKeys + key
                            }
                    }
                },
                onTrackClick = { track, index, trackIsActive ->
                    if (selection) {
                        val key = keyForTrack(index, track)
                        selectedTrackKeys =
                            if (key in selectedKeySet) {
                                selectedTrackKeys - key
                            } else {
                                selectedTrackKeys + key
                            }
                    } else if (trackIsActive) {
                        playerConnection?.player?.togglePlayPause()
                    } else {
                        val startIndex =
                            tracks
                                .indexOfFirst { item -> item.id == track.id }
                                .takeIf { itemIndex -> itemIndex >= 0 }
                                ?: index
                        playPlaylist(startIndex = startIndex)
                    }
                },
            )
        }

        DraggableScrollbar(
            modifier =
                Modifier
                    .padding(
                        LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime).asPaddingValues(),
                    ).align(Alignment.CenterEnd),
            scrollState = lazyListState,
            headerItems = if (!isSearching) (if (tracks.isNotEmpty()) 2 else 1) else 0,
        )

        HeaderHazeBackdrop(
            progress = headerProgress,
            hasCollapsibleHeader = hasArtworkBackdrop,
            hazeState = hazeState,
            alwaysShowFallback = true,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        TopAppBar(
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
            title = {
                if (selection) {
                    val selectedCount = selectedTracks.size
                    Text(
                        text = pluralStringResource(R.plurals.n_song, selectedCount, selectedCount),
                        style = MaterialTheme.typography.titleLarge,
                    )
                } else if (isSearching) {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        colors =
                            TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent,
                            ),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                    )
                } else {
                    moe.rukamori.archivetune.ui.component.YumaTopBarTitle(
                        visible = showTopBarTitle,
                        text = playlist?.name ?: stringResource(R.string.spotify_playlists),
                    )
                }
            },
            navigationIcon = {
                if (selection || isSearching) {
                    IconButton(
                        onClick = {
                            if (selection) {
                                selection = false
                                selectedTrackKeys = emptyList()
                            } else {
                                isSearching = false
                                query = TextFieldValue()
                            }
                        },
                        onLongClick = {},
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = null,
                        )
                    }
                } else {
                    moe.rukamori.archivetune.ui.component.YumaBackButton(
                        onClick = { navController.navigateUp() },
                        onLongClick = { navController.backToMain() },
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            },
            actions = {
                if (selection) {
                    IconButton(
                        onClick = {
                            selectedTrackKeys =
                                if (isAllSelected) {
                                    emptyList()
                                } else {
                                    displayedKeys
                                }
                        },
                        onLongClick = {},
                    ) {
                        Icon(
                            painter =
                                painterResource(
                                    if (isAllSelected) R.drawable.deselect else R.drawable.select_all,
                                ),
                            contentDescription = null,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (selectedTracks.isNotEmpty()) {
                                val tracksSnapshot = selectedTracks
                                menuState.show {
                                    SpotifyPlaylistSelectionMenu(
                                        selectedTracks = tracksSnapshot,
                                        playlistId = playlist?.id,
                                        canModifyTracks = state.canModifyTracks,
                                        onAddToPlaylist = {
                                            menuState.dismiss()
                                            showBatchAddToPlaylistDialog = true
                                        },
                                        onReload = { viewModel.reload() },
                                        onClearSelection = {
                                            selection = false
                                            selectedTrackKeys = emptyList()
                                        },
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            }
                        },
                        onLongClick = {},
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.more_vert),
                            contentDescription = null,
                        )
                    }
                } else if (!isSearching) {
                    IconButton(
                        onClick = { isSearching = true },
                        onLongClick = {},
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                        )
                    }
                    IconButton(
                        onClick = { showCopyDialog = true },
                        onLongClick = {},
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.playlist_add),
                            contentDescription = stringResource(R.string.copy_to_playlist),
                        )
                    }
                }
            },
            scrollBehavior = null,
        )

        AddToPlaylistDialog(
            isVisible = showBatchAddToPlaylistDialog,
            onGetSong = {
                selectedTracks.mapNotNull { track ->
                    track.toPlaceholderMetadata()?.also { database.insert(it) }?.id
                }
            },
            spotifyTrackIdsOverride = selectedTracks.mapNotNull { it.id.takeIf { id -> id.isNotBlank() } },
            onDismiss = { showBatchAddToPlaylistDialog = false },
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
                selection = false
                selectedTrackKeys = emptyList()
            },
        )

        if (showCopyDialog) {
            playlist?.let { currentPlaylist ->
                PlaylistCopyDialog(
                    source =
                        PlaylistCopySource.Spotify(
                            playlistId = currentPlaylist.id,
                            name = currentPlaylist.name,
                            thumbnailUrl = SpotifyMapper.getPlaylistThumbnail(currentPlaylist),
                        ),
                    onDismiss = { showCopyDialog = false },
                )
            }
        }
        }
    }
}

internal fun SpotifyTrack.isResolvedAs(mediaMetadata: MediaMetadata?): Boolean {
    if (mediaMetadata == null) return false

    mediaMetadata.spotifyTrackId?.let { spotifyTrackId ->
        return id.isNotBlank() && spotifyTrackId == id
    }

    val titleMatches = name.equals(mediaMetadata.title, ignoreCase = true)
    val durationMatches =
        durationMs <= 0 ||
            mediaMetadata.duration <= 0 ||
            abs(durationMs.toLong() - mediaMetadata.duration * 1000L) <= 1_000L
    val albumMatches =
        album?.let { spotifyAlbum ->
            val currentAlbum = mediaMetadata.album ?: return false
            spotifyAlbum.id.isNotBlank() && spotifyAlbum.id == currentAlbum.id ||
                spotifyAlbum.name.equals(currentAlbum.title, ignoreCase = true)
        } ?: true
    val artistMatches =
        artists.isEmpty() ||
            mediaMetadata.artists.isEmpty() ||
            artists.any { spotifyArtist ->
                mediaMetadata.artists.any { artist ->
                    spotifyArtist.name.equals(artist.name, ignoreCase = true)
                }
            }
    val thumbnailMatches =
        SpotifyMapper.getTrackThumbnail(this)?.let { thumbnail ->
            thumbnail == mediaMetadata.thumbnailUrl
        } ?: true

    return titleMatches && durationMatches && albumMatches && artistMatches && thumbnailMatches
}

private val SPOTIFY_PLAYLIST_SORT_TYPES =
    listOf(
        PlaylistSongSortType.CUSTOM,
        PlaylistSongSortType.NAME,
        PlaylistSongSortType.ARTIST,
        PlaylistSongSortType.CREATE_DATE,
    )

@Composable
private fun SpotifyPlaylistSortHeader(
    sortType: PlaylistSongSortType,
    sortDescending: Boolean,
    onSortTypeChange: (PlaylistSongSortType) -> Unit,
    onSortDescendingChange: (Boolean) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val sortTypeLabelRes = { type: PlaylistSongSortType ->
        when (type) {
            PlaylistSongSortType.CUSTOM -> R.string.sort_by_custom
            PlaylistSongSortType.NAME -> R.string.sort_by_name
            PlaylistSongSortType.ARTIST -> R.string.sort_by_artist
            PlaylistSongSortType.CREATE_DATE -> R.string.sort_by_create_date
            PlaylistSongSortType.PLAY_TIME -> R.string.sort_by_play_time
        }
    }

    Box(modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp)) {
        YumaSortPill(
            sortTypeLabel = stringResource(sortTypeLabelRes(sortType)),
            sortDescending = sortDescending,
            onSortTypeClick = { menuExpanded = true },
            onSortDescendingToggle = { onSortDescendingChange(!sortDescending) },
            showSortDirection = sortType != PlaylistSongSortType.CUSTOM,
        )

        YumaDropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier.widthIn(min = 172.dp),
        ) {
            SPOTIFY_PLAYLIST_SORT_TYPES.forEach { type ->
                YumaDropdownMenuItem(
                    text = stringResource(sortTypeLabelRes(type)),
                    selected = sortType == type,
                    onClick = {
                        onSortTypeChange(type)
                        menuExpanded = false
                    },
                )
            }
        }
    }
}

private fun sortSpotifyPlaylistTracks(
    tracks: List<SpotifyTrack>,
    sortType: PlaylistSongSortType,
    sortDescending: Boolean,
): List<SpotifyTrack> {
    if (tracks.isEmpty() || sortType == PlaylistSongSortType.CUSTOM) return tracks
    val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
    val comparator =
        Comparator<Pair<Int, SpotifyTrack>> { (indexA, trackA), (indexB, trackB) ->
            val cmp =
                when (sortType) {
                    PlaylistSongSortType.NAME -> {
                        val c = collator.compare(trackA.name, trackB.name)
                        if (sortDescending) -c else c
                    }
                    PlaylistSongSortType.ARTIST -> {
                        val artistA = trackA.artists.joinToString(", ") { it.name }
                        val artistB = trackB.artists.joinToString(", ") { it.name }
                        val c = collator.compare(artistA, artistB)
                        if (sortDescending) -c else c
                    }
                    PlaylistSongSortType.CREATE_DATE -> {
                        val dateA = trackA.album?.releaseDate?.takeIf { it.isNotBlank() }
                        val dateB = trackB.album?.releaseDate?.takeIf { it.isNotBlank() }
                        when {
                            dateA == null && dateB == null -> 0
                            dateA == null -> 1
                            dateB == null -> -1
                            else -> {
                                val c = dateA.compareTo(dateB)
                                if (sortDescending) -c else c
                            }
                        }
                    }
                    else -> 0
                }
            if (cmp != 0) cmp else indexA.compareTo(indexB)
        }
    return tracks
        .mapIndexed { index, track -> index to track }
        .sortedWith(comparator)
        .map { it.second }
}

@Composable
private fun SpotifyPlaylistSelectionMenu(
    selectedTracks: List<SpotifyTrack>,
    playlistId: String?,
    canModifyTracks: Boolean,
    onAddToPlaylist: () -> Unit,
    onReload: () -> Unit,
    onClearSelection: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val database = playerConnection?.service?.database ?: LocalDatabase.current
    val scope = rememberCoroutineScope()

    val canRemoveFromPlaylist =
        canModifyTracks &&
            !playlistId.isNullOrBlank() &&
            Spotify.isAuthenticated() &&
            selectedTracks.any { it.id.isNotBlank() }
    val itemCount = (if (playerConnection != null) 2 else 0) + 1 + (if (canRemoveFromPlaylist) 1 else 0)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        MenuSurfaceSection {
            var idx = 0
            if (playerConnection != null) {
                NewMenuItem(
                    headlineContent = { Text(text = stringResource(R.string.play_next)) },
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.playlist_play),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDismiss()
                        onClearSelection()
                        scope.launch {
                            val items =
                                withContext(Dispatchers.IO) {
                                    selectedTracks.mapNotNull { track ->
                                        SpotifyPlaybackResolver.resolveToMediaItem(track, database)
                                    }
                                }
                            if (items.isNotEmpty()) {
                                withContext(Dispatchers.Main) {
                                    playerConnection.playNext(items)
                                }
                            }
                        }
                    },
                    index = idx++,
                    count = itemCount,
                )
                NewMenuItem(
                    headlineContent = { Text(text = stringResource(R.string.add_to_queue)) },
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.queue_music),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDismiss()
                        onClearSelection()
                        scope.launch {
                            val items =
                                withContext(Dispatchers.IO) {
                                    selectedTracks.mapNotNull { track ->
                                        SpotifyPlaybackResolver.resolveToMediaItem(track, database)
                                    }
                                }
                            if (items.isNotEmpty()) {
                                withContext(Dispatchers.Main) {
                                    playerConnection.addToQueue(items)
                                }
                            }
                        }
                    },
                    index = idx++,
                    count = itemCount,
                )
            }
            NewMenuItem(
                headlineContent = { Text(text = stringResource(R.string.add_to_playlist)) },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.playlist_add),
                        contentDescription = null,
                    )
                },
                onClick = onAddToPlaylist,
                index = idx++,
                count = itemCount,
            )
            if (canRemoveFromPlaylist) {
                NewMenuItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.remove_from_playlist),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.delete),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        val targetPlaylistId = playlistId
                        val refs =
                            selectedTracks.mapNotNull { track ->
                                track.id.takeIf { it.isNotBlank() }?.let { id ->
                                    Spotify.PlaylistItemRef(uri = id, uid = "")
                                }
                            }
                        if (refs.isEmpty()) return@NewMenuItem
                        scope.launch(Dispatchers.IO) {
                            val first = Spotify.removeTracksFromPlaylist(targetPlaylistId, refs)
                            val result =
                                if ((first.exceptionOrNull() as? Spotify.SpotifyException)?.statusCode == 401 &&
                                    SpotifyAuthManager.get(context).refreshAccessToken().isSuccess
                                ) {
                                    Spotify.removeTracksFromPlaylist(targetPlaylistId, refs)
                                } else {
                                    first
                                }
                            if (result.isSuccess) {
                                Timber.tag("SpotifySync").i("remove_tracks count=%d outcome=ok", refs.size)
                            } else {
                                val err = result.exceptionOrNull()
                                Timber.tag("SpotifySync").w(
                                    "remove_tracks count=%d outcome=error error=%s",
                                    refs.size,
                                    err?.let { it::class.simpleName } ?: "Unknown",
                                )
                            }
                            withContext(Dispatchers.Main) {
                                if (result.isSuccess) {
                                    onClearSelection()
                                    onDismiss()
                                    onReload()
                                } else {
                                    Toast.makeText(context, R.string.spotify_playlist_action_failed, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    index = idx,
                    count = itemCount,
                )
            }
        }
    }
}
