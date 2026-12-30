/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.screens.playlist

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.component.glass.rememberGlassState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.constants.PlaylistSongSortType
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playlistcopy.PlaylistCopySource
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.spotify.SpotifyMapper
import re.muwmix.yuma.spotify.SpotifyPlaceholders
import re.muwmix.yuma.spotify.spotifyAwareQueue
import re.muwmix.yuma.spotify.sync.SpotifyLibraryMutations
import re.muwmix.yuma.spotify.toPlaceholderId
import re.muwmix.yuma.spotify.toPlaceholderMetadata
import re.muwmix.yuma.spotify.SpotifyPlaylistViewModel
import re.muwmix.yuma.spotify.models.SpotifyTrack
import re.muwmix.yuma.ui.component.DraggableScrollbar
import re.muwmix.yuma.ui.component.ExpressivePullToRefreshBox
import re.muwmix.yuma.ui.component.IconButton
import re.muwmix.yuma.ui.component.ImmersiveArtworkTokens
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.ProvideArtworkSurface
import re.muwmix.yuma.ui.component.YumaEmptyState
import re.muwmix.yuma.ui.component.YumaMood
import re.muwmix.yuma.ui.component.artworkBackground
import re.muwmix.yuma.ui.component.rememberArtworkBackground
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.AddToPlaylistDialog
import re.muwmix.yuma.ui.menu.SpotifyTrackMenu
import re.muwmix.yuma.ui.scaffold.HeaderGlassBackdrop
import re.muwmix.yuma.ui.scaffold.rememberHeaderScrollProgress
import re.muwmix.yuma.ui.menu.PlaylistCopyDialog
import re.muwmix.yuma.ui.screens.playlist.spotify.SpotifyPlaylistHeader
import re.muwmix.yuma.ui.screens.playlist.spotify.spotifyPlaylistTrackRows
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.ui.utils.resize
import re.muwmix.yuma.utils.rememberPreference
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
    val queueTitle by playerConnection?.queueTitle?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf<String?>(null) }
    val queueOriginRoute by playerConnection?.queueOriginRoute?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf<String?>(null) }
    val playlist = state.playlist
    val tracks = state.tracks
    val lazyListState = rememberLazyListState()
    val glassState = rememberGlassState()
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
        val queueTracks = if (shuffled) displayedTracks.shuffled() else displayedTracks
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
            modifier = Modifier.fillMaxSize().glassRoot(glassState),
        ) {
            if (!isSearching) {
                playlist?.let { currentPlaylist ->
                    item(key = "header") {
                        val isCurrentPlaylist =
                            mediaMetadata?.id != null && (
                                (queueTitle != null && queueTitle == currentPlaylist.name) ||
                                    queueOriginRoute == "spotify_playlist/${currentPlaylist.id}"
                            )
                        SpotifyPlaylistHeader(
                            playlist = currentPlaylist,
                            tracksCount = tracks.size,
                            loadedDurationMs = loadedDurationMs,
                            thumbnailUrl = thumbnailUrl,
                            systemBarsTopPadding = systemBarsTopPadding,
                            hasTracks = tracks.isNotEmpty(),
                            isCollectionPlaying = isCurrentPlaylist && isPlaying,
                            isRefreshing = state.isRefreshing,
                            headerProgress = headerProgress,
                            disableBlur = disableBlur,
                            onReload = { viewModel.reload() },
                            onPlay = {
                                if (isCurrentPlaylist) {
                                    playerConnection?.player?.togglePlayPause()
                                } else {
                                    playPlaylist()
                                }
                            },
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
                        mood = if (query.text.isBlank()) YumaMood.Oops else YumaMood.Search,
                        useAnimatedMascot = true,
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
                                    displayedTracks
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
                            displayedTracks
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

        HeaderGlassBackdrop(
            progress = headerProgress,
            hasCollapsibleHeader = hasArtworkBackdrop,
            glassState = glassState,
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
                        fontFamily = LocalAccentFontFamily.current,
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
                    re.muwmix.yuma.ui.component.YumaTopBarTitle(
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
                    re.muwmix.yuma.ui.component.YumaBackButton(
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
