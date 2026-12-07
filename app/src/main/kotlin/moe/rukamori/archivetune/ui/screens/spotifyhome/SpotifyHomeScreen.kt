/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.spotifyhome

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.LocalMarqueeEnabled
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.scaffold.BindHeaderScroll
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.RecapDismissedYearKey
import moe.rukamori.archivetune.constants.SpotifyAccountAvatarUrlKey
import moe.rukamori.archivetune.constants.SpotifyAccountNameKey
import moe.rukamori.archivetune.spotify.SectionType
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyHomeAction
import moe.rukamori.archivetune.spotify.SpotifyHomeNavigationEvent
import moe.rukamori.archivetune.spotify.SpotifyHomeScreenState
import moe.rukamori.archivetune.spotify.SpotifyHomeViewModel
import moe.rukamori.archivetune.spotify.SpotifyTracksQueue
import moe.rukamori.archivetune.spotify.models.SpotifyAlbum
import moe.rukamori.archivetune.spotify.models.SpotifyImage
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylistTracksRef
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.spotifyAwareQueue
import moe.rukamori.archivetune.spotify.sync.SpotifyLibraryMutations
import moe.rukamori.archivetune.spotify.toPlaceholderMetadata
import moe.rukamori.archivetune.utils.rememberPreference
import moe.rukamori.archivetune.utils.reportException
import moe.rukamori.archivetune.ui.component.ExpressivePullToRefreshBox
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import moe.rukamori.archivetune.ui.menu.SpotifyAlbumMenu
import moe.rukamori.archivetune.ui.menu.SpotifyArtistMenu
import moe.rukamori.archivetune.ui.menu.SpotifyPlaylistMenu
import moe.rukamori.archivetune.ui.menu.SpotifyTrackMenu
import moe.rukamori.archivetune.ui.navigation.ContainerTransformTokens
import moe.rukamori.archivetune.ui.screens.home.HomeSectionHeader
import moe.rukamori.archivetune.ui.screens.recap.RecapHomeEntryCard
import moe.rukamori.archivetune.ui.screens.recap.RecapHomeEntrySummary
import moe.rukamori.archivetune.ui.screens.recap.RecapRepository
import moe.rukamori.archivetune.ui.screens.recap.RecapStoryOverlay
import moe.rukamori.archivetune.ui.screens.recap.RecapTransitionState
import moe.rukamori.archivetune.ui.screens.spotifyhome.HomeStatePane
import moe.rukamori.archivetune.ui.screens.spotifyhome.SpotifyAlbumSectionRow
import moe.rukamori.archivetune.ui.screens.spotifyhome.SpotifyArtistSectionRow
import moe.rukamori.archivetune.ui.screens.spotifyhome.SpotifyPlaylistSectionRow
import moe.rukamori.archivetune.ui.screens.spotifyhome.SpotifyRecentPanel
import moe.rukamori.archivetune.ui.screens.spotifyhome.SpotifyTrackSectionRow
import moe.rukamori.archivetune.ui.screens.spotifyhome.resolveSpotifySectionTitle
import moe.rukamori.archivetune.ui.scaffold.LocalScaffoldHazeState
import java.time.LocalDate

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun SpotifyHomeScreen(
    navController: NavController,
    headerScrollConnection: NestedScrollConnection? = null,
    viewModel: SpotifyHomeViewModel = hiltViewModel(),
    onSwitchToYoutube: () -> Unit = {}
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val database = playerConnection.service.database
    val syncUtils = playerConnection.service.syncUtils
    val likedKeys by remember(database) {
        database.likedSpotifyTrackKeys().map { it.toSet() }
    }.collectAsStateWithLifecycle(initialValue = emptySet())
    val scope = rememberCoroutineScope()
    val menuState = LocalMenuState.current
    val haptics = rememberYumaHaptics()
    val screenState by viewModel.screenState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val hazeState = LocalScaffoldHazeState.current
    val lazyListState = rememberLazyListState()
    val (spotifyAccountName) = rememberPreference(SpotifyAccountNameKey, "")
    val (spotifyAvatarUrl) = rememberPreference(SpotifyAccountAvatarUrlKey, "")
    val currentYear = remember { LocalDate.now().year }
    var dismissedYear by rememberPreference(RecapDismissedYearKey, 0)
    var recapSummary by remember(currentYear) { mutableStateOf<RecapHomeEntrySummary?>(null) }

    LaunchedEffect(database, currentYear, dismissedYear) {
        recapSummary = if (dismissedYear == currentYear) {
            null
        } else {
            RecapRepository.homeEntrySummary(database, currentYear)
        }
    }

    val animationsDisabled = LocalAnimationsDisabled.current
    val isRecapOpen = RecapTransitionState.isOpen
    val recedeScale by animateFloatAsState(
        targetValue = if (isRecapOpen && !animationsDisabled) ContainerTransformTokens.RecedeScale else 1f,
        animationSpec = if (isRecapOpen) ContainerTransformTokens.RecedeSpring else ContainerTransformTokens.ReturnSpec,
        label = "spotifyHomeRecedeScale",
    )
    val recedeAlpha by animateFloatAsState(
        targetValue = if (isRecapOpen && !animationsDisabled) ContainerTransformTokens.RecedeAlpha else 1f,
        animationSpec = if (isRecapOpen) ContainerTransformTokens.RecedeSpring else ContainerTransformTokens.ReturnSpec,
        label = "spotifyHomeRecedeAlpha",
    )
    val onPlayAlbum: (SpotifyAlbum) -> Unit = { album ->
        scope.launch {
            Spotify.album(album.id)
                .onSuccess { fullAlbum ->
                    val items = fullAlbum.tracks?.items.orEmpty().mapNotNull { it.toPlaceholderMetadata() }
                    if (items.isNotEmpty()) {
                        playerConnection.playQueue(spotifyAwareQueue(fullAlbum.name, items))
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    reportException(error)
                }
        }
    }
    val onPlayPlaylist: (SpotifyPlaylist) -> Unit = { playlist ->
        scope.launch {
            Spotify.playlistTracks(playlist.id)
                .onSuccess { page ->
                    val items = page.items.mapNotNull { it.track?.takeUnless(SpotifyTrack::isLocal)?.toPlaceholderMetadata() }
                    if (items.isNotEmpty()) {
                        playerConnection.playQueue(spotifyAwareQueue(playlist.name, items))
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    reportException(error)
                }
        }
    }
    BindHeaderScroll(
        connection = headerScrollConnection,
        lazyListState = lazyListState,
        hasCollapsibleHeader = false,
    )

    LaunchedEffect(viewModel) {
        viewModel.navigationEvents.collect { event ->
            when (event) {
                is SpotifyHomeNavigationEvent.OpenArtist -> navController.navigate("artist/${event.id}")
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (headerScrollConnection != null) {
                    Modifier.nestedScroll(headerScrollConnection)
                } else {
                    Modifier
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = recedeScale
                    scaleY = recedeScale
                    alpha = recedeAlpha
                }
        ) {
        when (val state = screenState) {
            SpotifyHomeScreenState.Loading -> {
                HomeStatePane(
                    iconResId = null,
                    messageResId = null,
                    showLoadingIndicator = true,
                )
            }
            SpotifyHomeScreenState.Empty -> {
                HomeStatePane(
                    iconResId = R.drawable.music_note,
                    messageResId = R.string.no_results_found,
                    actionResId = R.string.retry,
                    onAction = { viewModel.onAction(SpotifyHomeAction.Refresh) },
                )
            }
            is SpotifyHomeScreenState.Error -> {
                if (state.notAuthenticated == true) {
                    HomeStatePane(
                        iconResId = R.drawable.ic_about,
                        messageResId = R.string.spotify_not_connected,
                        actionResId = R.string.home_switch_to_yt,
                        onAction = onSwitchToYoutube,
                    )
                } else {
                    HomeStatePane(
                        iconResId = R.drawable.ic_about,
                        messageResId = state.messageResId,
                        actionResId = R.string.retry,
                        onAction = { viewModel.onAction(SpotifyHomeAction.Refresh) },
                    )
                }
            }
            is SpotifyHomeScreenState.Success -> {
                ExpressivePullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = { viewModel.onAction(SpotifyHomeAction.Refresh) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = lazyListState,
                        contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (hazeState != null) Modifier.hazeSource(hazeState) else Modifier),
                    ) {
                        item(key = "spotify_recent_panel", contentType = "recent_panel") {
                            SpotifyRecentPanel(
                                recentItems = state.recentItems,
                                frequentArtists = state.frequentArtists,
                                onPlaylistClick = { playlist -> navController.navigate("spotify_playlist/${playlist.id}") },
                                onAlbumClick = { album -> navController.navigate("spotify_album/${album.id}") },
                                onArtistClick = { artist -> viewModel.onAction(SpotifyHomeAction.ArtistClick(artist)) },
                                onPlaylistLongClick = { recent ->
                                    haptics.longPress()
                                    val playlist = SpotifyPlaylist(
                                        id = recent.id,
                                        name = recent.title,
                                        images = listOfNotNull(recent.thumbnailUrl?.let { SpotifyImage(url = it) }),
                                        tracks = SpotifyPlaylistTracksRef(total = recent.trackCount),
                                    )
                                    menuState.show {
                                        SpotifyPlaylistMenu(
                                            playlist = playlist,
                                            navController = navController,
                                            onOpen = { navController.navigate("spotify_playlist/${recent.id}") },
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                                onAlbumLongClick = { recent ->
                                    haptics.longPress()
                                    val album = SpotifyAlbum(
                                        id = recent.id,
                                        name = recent.title,
                                        artists = recent.artists,
                                        images = listOfNotNull(recent.thumbnailUrl?.let { SpotifyImage(url = it) }),
                                    )
                                    menuState.show {
                                        SpotifyAlbumMenu(
                                            album = album,
                                            navController = navController,
                                            onOpen = { navController.navigate("spotify_album/${recent.id}") },
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                                onArtistLongClick = { artist ->
                                    haptics.longPress()
                                    menuState.show {
                                        SpotifyArtistMenu(
                                            artist = artist,
                                            navController = navController,
                                            onOpen = { viewModel.onAction(SpotifyHomeAction.ArtistClick(artist)) },
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                                modifier = Modifier.animateItem()
                            )
                        }

                        val activeRecapSummary = if (dismissedYear != currentYear) recapSummary else null
                        if (activeRecapSummary != null) {
                            item(
                                key = "spotify_recap_entry",
                                contentType = "recap_entry",
                            ) {
                                RecapHomeEntryCard(
                                    summary = activeRecapSummary,
                                    avatarUrl = spotifyAvatarUrl.takeIf { it.isNotBlank() },
                                    onOpen = { cardBounds, avatarBounds ->
                                        RecapTransitionState.open(activeRecapSummary.year, cardBounds, avatarBounds)
                                    },
                                    onDismiss = { dismissedYear = currentYear },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }

                        state.sections.forEachIndexed { index, section ->
                            item(
                                key = "spotify_section_title_${section.title}_$index",
                                contentType = "section_header"
                            ) {
                                HomeSectionHeader(
                                    title = resolveSpotifySectionTitle(section),
                                    marqueeEnabled = LocalMarqueeEnabled.current,
                                    modifier = Modifier.animateItem()
                                )
                            }

                            item(
                                key = "spotify_section_content_${section.title}_$index",
                                contentType = "section_content"
                            ) {
                                when (section.type) {
                                    SectionType.TRACKS -> {
                                        SpotifyTrackSectionRow(
                                            tracks = section.tracks,
                                            horizontalItemWidth = 240.dp,
                                            likedKeys = likedKeys,
                                            onToggleLike = { track ->
                                                scope.launch(Dispatchers.IO) {
                                                    SpotifyLibraryMutations.toggleTrackLike(track, database, syncUtils)
                                                }
                                            },
                                            onTrackClick = { track ->
                                                playerConnection.playQueue(
                                                    SpotifyTracksQueue(
                                                        title = section.title,
                                                        initialTracks = section.tracks,
                                                        startIndex = section.tracks.indexOf(track),
                                                        totalCount = section.tracks.size,
                                                        hasCustomOrder = true,
                                                    )
                                                )
                                            },
                                            onTrackLongClick = { track ->
                                                haptics.longPress()
                                                menuState.show {
                                                    SpotifyTrackMenu(
                                                        track = track,
                                                        navController = navController,
                                                        onPlay = {
                                                            playerConnection.playQueue(
                                                                SpotifyTracksQueue(
                                                                    title = section.title,
                                                                    initialTracks = section.tracks,
                                                                    startIndex = section.tracks.indexOf(track),
                                                                    totalCount = section.tracks.size,
                                                                    hasCustomOrder = true,
                                                                )
                                                            )
                                                        },
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                    SectionType.ARTISTS -> {
                                        SpotifyArtistSectionRow(
                                            artists = section.artists,
                                            onArtistClick = { artist -> viewModel.onAction(SpotifyHomeAction.ArtistClick(artist)) },
                                            onArtistLongClick = { artist ->
                                                haptics.longPress()
                                                menuState.show {
                                                    SpotifyArtistMenu(
                                                        artist = artist,
                                                        navController = navController,
                                                        onOpen = { viewModel.onAction(SpotifyHomeAction.ArtistClick(artist)) },
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                    SectionType.ALBUMS -> {
                                        SpotifyAlbumSectionRow(
                                            albums = section.albums,
                                            onAlbumClick = { album -> navController.navigate("spotify_album/${album.id}") },
                                            onPlayAlbum = onPlayAlbum,
                                            onAlbumLongClick = { album ->
                                                haptics.longPress()
                                                menuState.show {
                                                    SpotifyAlbumMenu(
                                                        album = album,
                                                        navController = navController,
                                                        onOpen = { navController.navigate("spotify_album/${album.id}") },
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                    SectionType.PLAYLISTS -> {
                                        SpotifyPlaylistSectionRow(
                                            playlists = section.playlists,
                                            onPlaylistClick = { playlist ->
                                                navController.navigate("spotify_playlist/${playlist.id}")
                                            },
                                            onPlayPlaylist = onPlayPlaylist,
                                            onPlaylistLongClick = { playlist ->
                                                haptics.longPress()
                                                menuState.show {
                                                    SpotifyPlaylistMenu(
                                                        playlist = playlist,
                                                        navController = navController,
                                                        onOpen = { navController.navigate("spotify_playlist/${playlist.id}") },
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                            modifier = Modifier.animateItem()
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

        if (RecapTransitionState.isOpen) {
            RecapStoryOverlay(
                targetYear = RecapTransitionState.targetYear,
                originBounds = RecapTransitionState.originBounds,
                avatarBounds = RecapTransitionState.avatarBounds,
                accountName = spotifyAccountName,
                accountImageUrl = spotifyAvatarUrl.takeIf { it.isNotBlank() },
                onClose = { RecapTransitionState.close() },
            )
        }
    }
}
