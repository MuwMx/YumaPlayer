/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package moe.rukamori.archivetune.ui.screens.album

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import moe.rukamori.archivetune.ui.component.glass.GlassState
import moe.rukamori.archivetune.ui.component.glass.glassRoot
import moe.rukamori.archivetune.ui.component.glass.rememberGlassState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.constants.SwipeToSongKey
import moe.rukamori.archivetune.extensions.togglePlayPause
import moe.rukamori.archivetune.spotify.SpotifyMapper
import moe.rukamori.archivetune.spotify.SpotifyPlaybackResolver
import moe.rukamori.archivetune.spotify.SpotifyTracksQueue
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.sync.SpotifyLibraryMutations
import moe.rukamori.archivetune.utils.isTrackLiked
import moe.rukamori.archivetune.ui.component.ExpressivePullToRefreshBox
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.ImmersiveArtworkTokens
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.component.ProvideArtworkSurface
import moe.rukamori.archivetune.ui.component.SwipeToSongBox
import moe.rukamori.archivetune.ui.component.YumaTrackRow
import moe.rukamori.archivetune.ui.component.artworkBackground
import moe.rukamori.archivetune.ui.component.rememberArtworkBackground
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import moe.rukamori.archivetune.ui.menu.SpotifyTrackMenu
import moe.rukamori.archivetune.ui.menu.enqueueSpotifyTrack
import moe.rukamori.archivetune.ui.scaffold.HeaderGlassBackdrop
import moe.rukamori.archivetune.ui.scaffold.rememberHeaderScrollProgress
import moe.rukamori.archivetune.ui.screens.playlist.isResolvedAs
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.utils.rememberPreference
import moe.rukamori.archivetune.spotify.SpotifyAlbumUiState
import moe.rukamori.archivetune.spotify.SpotifyAlbumViewModel

@Composable
fun SpotifyAlbumScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: SpotifyAlbumViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val database = playerConnection.service.database
    val syncUtils = playerConnection.service.syncUtils
    val likedKeys by remember(database) {
        database.likedSpotifyTrackKeys().map { it.toSet() }
    }.collectAsStateWithLifecycle(initialValue = emptySet())
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val (disableBlur) = rememberPreference(DisableBlurKey, false)
    val swipeEnabled by rememberPreference(SwipeToSongKey, defaultValue = false)
    val coroutineScope = rememberCoroutineScope()
    val menuState = LocalMenuState.current
    val haptics = rememberYumaHaptics()
    val lazyListState = rememberLazyListState()
    val glassState = rememberGlassState()
    val systemBarsTopPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val successState = uiState as? SpotifyAlbumUiState.Success
    val hasHeader = successState != null
    val albumThumbnailUrl = remember(successState?.album) {
        successState?.album?.let { SpotifyMapper.getAlbumThumbnail(it) }
    }
    val hasArtworkBackdrop = hasHeader && !albumThumbnailUrl.isNullOrBlank()
    val headerProgress = rememberHeaderScrollProgress(
        lazyListState = lazyListState,
        hasCollapsibleHeader = hasArtworkBackdrop,
        collapseDistance = ImmersiveArtworkTokens.BackdropHeight,
        standardThreshold = 48.dp,
    )

    val playerAwareInsets = LocalPlayerAwareWindowInsets.current
    val contentInsets = if (hasArtworkBackdrop) {
        playerAwareInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    } else {
        playerAwareInsets
    }
    val contentPadding = contentInsets.asPaddingValues()

    var resolvingTrackId by remember { mutableStateOf<String?>(null) }
    var preloadJob by remember { mutableStateOf<Job?>(null) }
    val showTopBarTitle by remember { derivedStateOf { lazyListState.firstVisibleItemIndex > 0 } }

    fun playTracks(tracks: List<SpotifyTrack>, startIndex: Int = 0, shuffled: Boolean = false) {
        val album = successState?.album ?: return
        val queueTracks = if (shuffled) tracks.shuffled() else tracks
        if (queueTracks.isEmpty()) return
        val boundedIndex = startIndex.coerceIn(queueTracks.indices)
        val preloadTrack = queueTracks[boundedIndex]

        val requestToken = playerConnection.beginPlayQueueRequest()
        preloadJob?.cancel()
        preloadJob = coroutineScope.launch {
            resolvingTrackId = preloadTrack.id
            try {
                val preloadItem = SpotifyPlaybackResolver.resolveToMetadata(preloadTrack)
                if (!isActive || resolvingTrackId != preloadTrack.id) return@launch
                playerConnection.playQueueIfCurrent(
                    SpotifyTracksQueue(
                        title = album.name,
                        allTracks = queueTracks,
                        startIndex = boundedIndex,
                        preloadItem = preloadItem,
                        totalCount = queueTracks.size,
                        hasCustomOrder = true,
                    ),
                    generation = requestToken,
                )
            } finally {
                if (resolvingTrackId == preloadTrack.id) {
                    resolvingTrackId = null
                }
            }
        }
    }

    val artworkModel = albumThumbnailUrl
    val artworkBackground = rememberArtworkBackground(artworkModel)

    Box(modifier = Modifier.fillMaxSize().artworkBackground(artworkBackground)) {
        ProvideArtworkSurface(artworkBackground) {
            ExpressivePullToRefreshBox(
            isRefreshing = false,
            onRefresh = viewModel::loadAlbum,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = lazyListState,
                contentPadding = contentPadding,
                modifier = Modifier.fillMaxSize().glassRoot(glassState),
            ) {
                when (val state = uiState) {
                    SpotifyAlbumUiState.Loading -> {
                        item(key = "loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center,
                            ) { CircularWavyProgressIndicator() }
                        }
                    }
                    is SpotifyAlbumUiState.Error -> {
                        item(key = "error") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(state.messageResId),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    is SpotifyAlbumUiState.Success -> {
                        item(key = "album_header") {
                            SpotifyAlbumHeader(
                                album = state.album,
                                tracksCount = state.tracks.size,
                                systemBarsTopPadding = systemBarsTopPadding,
                                headerProgress = headerProgress,
                                disableBlur = disableBlur,
                                onPlayAll = { playTracks(state.tracks, startIndex = 0, shuffled = false) },
                                onShuffle = { playTracks(state.tracks, startIndex = 0, shuffled = true) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        itemsIndexed(
                            items = state.tracks,
                            key = { index, track -> "spotify_album_track_${track.id}_$index" },
                            contentType = { _, _ -> "spotify_album_track" },
                        ) { index, track ->
                            val isActive = remember(track, mediaMetadata) { track.isResolvedAs(mediaMetadata) }
                            val isResolving = resolvingTrackId == track.id
                            val isLiked = remember(track, likedKeys) { likedKeys.isTrackLiked(track) }
                            val openTrackMenu = {
                                haptics.longPress()
                                menuState.show {
                                    SpotifyTrackMenu(
                                        track = track,
                                        navController = navController,
                                        onPlay = {
                                            playTracks(state.tracks, startIndex = index, shuffled = false)
                                        },
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            }
                            @Composable
                            fun trackItem() {
                                YumaTrackRow(
                                    title = track.name,
                                    subtitle = track.artists.joinToString { it.name },
                                    thumbnailUrl = SpotifyMapper.getTrackThumbnailMedium(track),
                                    durationMs = track.durationMs.toLong(),
                                    isExplicit = track.explicit,
                                    onClick = {
                                        if (isActive) {
                                            playerConnection.player.togglePlayPause()
                                        } else {
                                            playTracks(state.tracks, startIndex = index, shuffled = false)
                                        }
                                    },
                                    onLongClick = openTrackMenu,
                                    onMenuClick = openTrackMenu,
                                    isLiked = isLiked,
                                    onToggleLike = {
                                        coroutineScope.launch(Dispatchers.IO) {
                                            SpotifyLibraryMutations.toggleTrackLike(track, database, syncUtils)
                                        }
                                    },
                                    albumIndex = track.trackNumber ?: (index + 1),
                                    isActive = isActive || isResolving,
                                    isPlaying = isPlaying && !isResolving,
                                    showSongIconPlaceholder = true,
                                    enabled = resolvingTrackId == null || isActive,
                                    trailingContent =
                                        if (isResolving) {
                                            {
                                                CircularWavyProgressIndicator(modifier = Modifier.size(24.dp))
                                            }
                                        } else {
                                            null
                                        },
                                )
                            }
                            if (swipeEnabled) {
                                SwipeToSongBox(
                                    onPlayNext = {
                                        enqueueSpotifyTrack(coroutineScope, track, database, playerConnection, playNext = true)
                                    },
                                    onAddToQueue = {
                                        enqueueSpotifyTrack(coroutineScope, track, database, playerConnection, playNext = false)
                                    },
                                ) {
                                    trackItem()
                                }
                            } else {
                                trackItem()
                            }
                        }
                    }
                }
            }
        }

        HeaderGlassBackdrop(
            progress = headerProgress,
            hasCollapsibleHeader = hasArtworkBackdrop,
            glassState = glassState,
            alwaysShowFallback = true,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        TopAppBar(
            modifier = Modifier.align(Alignment.TopCenter),
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
            scrollBehavior = null,
            navigationIcon = {
                moe.rukamori.archivetune.ui.component.YumaBackButton(
                    onClick = { navController.navigateUp() },
                    onLongClick = { navController.backToMain() },
                    modifier = Modifier.padding(start = 8.dp),
                )
            },
            title = {
                moe.rukamori.archivetune.ui.component.YumaTopBarTitle(
                    visible = showTopBarTitle && successState != null,
                    text = successState?.album?.name.orEmpty(),
                )
            },
        )
        }
    }
}
