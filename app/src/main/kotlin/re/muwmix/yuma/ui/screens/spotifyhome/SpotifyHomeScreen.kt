/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.spotifyhome

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.LocalMarqueeEnabled
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.scaffold.BindHeaderScroll
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.RecapDismissedYearKey
import re.muwmix.yuma.constants.SpotifyAccountAvatarUrlKey
import re.muwmix.yuma.constants.SpotifyAccountNameKey
import re.muwmix.yuma.spotify.SectionType
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.spotify.SpotifyHomeAction
import re.muwmix.yuma.spotify.SpotifyHomeNavigationEvent
import re.muwmix.yuma.spotify.SpotifyHomeScreenState
import re.muwmix.yuma.spotify.SpotifyHomeViewModel
import re.muwmix.yuma.spotify.SpotifyTracksQueue
import re.muwmix.yuma.spotify.models.SpotifyAlbum
import re.muwmix.yuma.spotify.models.SpotifyImage
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.spotify.models.SpotifyPlaylistTracksRef
import re.muwmix.yuma.spotify.models.SpotifyTrack
import re.muwmix.yuma.spotify.spotifyAwareQueue
import re.muwmix.yuma.spotify.toPlaceholderMetadata
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.utils.reportException
import re.muwmix.yuma.ui.component.ExpressivePullToRefreshBox
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.YumaMood
import re.muwmix.yuma.ui.component.rememberRevealSeenState
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.SpotifyAlbumMenu
import re.muwmix.yuma.ui.menu.SpotifyArtistMenu
import re.muwmix.yuma.ui.menu.SpotifyPlaylistMenu
import re.muwmix.yuma.ui.menu.SpotifyTrackMenu
import re.muwmix.yuma.ui.navigation.ContainerTransformTokens
import re.muwmix.yuma.ui.screens.home.HomeFeedMaxWidth
import re.muwmix.yuma.ui.screens.home.HomeSectionHeader
import re.muwmix.yuma.ui.screens.recap.RecapHomeEntryCard
import re.muwmix.yuma.ui.screens.recap.RecapRepository
import re.muwmix.yuma.ui.screens.recap.RecapStoryOverlay
import re.muwmix.yuma.ui.screens.recap.RecapTransitionState
import re.muwmix.yuma.ui.screens.spotifyhome.HomeStatePane
import re.muwmix.yuma.ui.screens.spotifyhome.SpotifyAlbumSectionRow
import re.muwmix.yuma.ui.screens.spotifyhome.SpotifyArtistSectionRow
import re.muwmix.yuma.ui.screens.spotifyhome.SpotifyPlaylistSectionRow
import re.muwmix.yuma.ui.screens.spotifyhome.SpotifyRecentPanel
import re.muwmix.yuma.ui.screens.spotifyhome.SpotifyTrackCardSectionRow
import re.muwmix.yuma.ui.screens.spotifyhome.SpotifyTrackSectionRow
import re.muwmix.yuma.ui.screens.spotifyhome.resolveSpotifySectionTitle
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
    val scope = rememberCoroutineScope()
    val menuState = LocalMenuState.current
    val haptics = rememberYumaHaptics()
    val screenState by viewModel.screenState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isPlayingState = playerConnection.isPlaying.collectAsStateWithLifecycle()
    val mediaMetadataState = playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val queueTitleState = playerConnection.queueTitle.collectAsStateWithLifecycle()
    val queueOriginRouteState = playerConnection.queueOriginRoute.collectAsStateWithLifecycle()
    val isPlayingProvider = remember(isPlayingState) { { isPlayingState.value } }
    val mediaMetadataProvider = remember(mediaMetadataState) { { mediaMetadataState.value } }
    val queueTitleProvider = remember(queueTitleState) { { queueTitleState.value } }
    val queueOriginRouteProvider = remember(queueOriginRouteState) { { queueOriginRouteState.value } }
    val lazyListState = rememberLazyListState()
    val revealSeenState = rememberRevealSeenState()
    val (spotifyAccountName) = rememberPreference(SpotifyAccountNameKey, "")
    val (spotifyAvatarUrl) = rememberPreference(SpotifyAccountAvatarUrlKey, "")
    val currentYear = remember { LocalDate.now().year }
    var dismissedYear by rememberPreference(RecapDismissedYearKey, 0)
    var recapSummary by remember(database, currentYear, dismissedYear, spotifyAccountName) {
        mutableStateOf(
            if (dismissedYear == currentYear) {
                null
            } else {
                RecapRepository.cachedHomeEntrySummary(database, currentYear, spotifyAccountName)
            }
        )
    }

    LaunchedEffect(database, currentYear, dismissedYear, spotifyAccountName) {
        recapSummary = if (dismissedYear == currentYear) {
            null
        } else {
            RecapRepository.homeEntrySummary(database, currentYear, spotifyAccountName)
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

    BoxWithConstraints(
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
        val widthFactor = if (maxWidth * 0.475f >= 320.dp) 0.475f else 0.9f
        val horizontalTrackItemWidth = maxWidth.coerceAtMost(HomeFeedMaxWidth) * widthFactor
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
                    mood = YumaMood.NoMusic,
                )
            }
            is SpotifyHomeScreenState.Error -> {
                if (state.notAuthenticated == true) {
                    HomeStatePane(
                        iconResId = R.drawable.ic_about,
                        messageResId = R.string.spotify_not_connected,
                        actionResId = R.string.home_switch_to_yt,
                        onAction = onSwitchToYoutube,
                        mood = YumaMood.Oops,
                    )
                } else {
                    HomeStatePane(
                        iconResId = R.drawable.ic_about,
                        messageResId = state.messageResId,
                        actionResId = R.string.retry,
                        onAction = { viewModel.onAction(SpotifyHomeAction.Refresh) },
                        mood =
                            if (state.messageResId == R.string.error_no_internet) {
                                YumaMood.NoInternet
                            } else {
                                YumaMood.Oops
                            },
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
                        modifier = Modifier.fillMaxSize(),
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
                                    onClick = if (section.title == "spotify_quick_picks") {
                                        { navController.navigate("history") }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.animateItem()
                                )
                            }

                            item(
                                key = "spotify_section_content_${section.title}_$index",
                                contentType = "section_content"
                            ) {
                                val onTrackClick: (SpotifyTrack) -> Unit = { track ->
                                    playerConnection.playQueue(
                                        SpotifyTracksQueue(
                                            title = section.title,
                                            initialTracks = section.tracks,
                                            startIndex = section.tracks.indexOf(track),
                                            totalCount = section.tracks.size,
                                            hasCustomOrder = true,
                                        )
                                    )
                                }
                                val onTrackLongClick: (SpotifyTrack) -> Unit = { track ->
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
                                }
                                when (section.type) {
                                    SectionType.TRACKS -> {
                                        SpotifyTrackSectionRow(
                                            tracks = section.tracks,
                                            horizontalItemWidth = horizontalTrackItemWidth,
                                            widthFactor = widthFactor,
                                            isPlayingProvider = isPlayingProvider,
                                            mediaMetadataProvider = mediaMetadataProvider,
                                            onTrackClick = onTrackClick,
                                            onTrackLongClick = onTrackLongClick,
                                            revealSeenState = revealSeenState,
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                    SectionType.TRACK_CARDS -> {
                                        SpotifyTrackCardSectionRow(
                                            tracks = section.tracks,
                                            isPlayingProvider = isPlayingProvider,
                                            mediaMetadataProvider = mediaMetadataProvider,
                                            onTrackClick = onTrackClick,
                                            onTrackLongClick = onTrackLongClick,
                                            revealSeenState = revealSeenState,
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
                                            revealSeenState = revealSeenState,
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                    SectionType.ALBUMS -> {
                                        SpotifyAlbumSectionRow(
                                            albums = section.albums,
                                            onAlbumClick = { album -> navController.navigate("spotify_album/${album.id}") },
                                            onPlayAlbum = onPlayAlbum,
                                            isPlayingProvider = isPlayingProvider,
                                            mediaMetadataProvider = mediaMetadataProvider,
                                            queueTitleProvider = queueTitleProvider,
                                            queueOriginRouteProvider = queueOriginRouteProvider,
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
                                            revealSeenState = revealSeenState,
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
                                            isPlayingProvider = isPlayingProvider,
                                            mediaMetadataProvider = mediaMetadataProvider,
                                            queueTitleProvider = queueTitleProvider,
                                            queueOriginRouteProvider = queueOriginRouteProvider,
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
                                            revealSeenState = revealSeenState,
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
