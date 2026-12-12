/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.db.entities.LocalItem
import re.muwmix.yuma.db.entities.Playlist
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.WatchEndpoint
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.SimilarRecommendation
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.carousel.HeroCarousel
import re.muwmix.yuma.ui.component.carousel.HeroItem
import re.muwmix.yuma.ui.component.carousel.HeroRollEffects
import re.muwmix.yuma.ui.component.carousel.HeroRollPhase
import re.muwmix.yuma.ui.component.carousel.buildHeroCarouselItems
import re.muwmix.yuma.ui.component.carousel.rememberHeroRollController
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.AlbumMenu
import re.muwmix.yuma.ui.menu.ArtistMenu
import re.muwmix.yuma.ui.menu.PlaylistMenu
import re.muwmix.yuma.ui.menu.SongMenu
import re.muwmix.yuma.ui.menu.YouTubeAlbumMenu
import re.muwmix.yuma.ui.menu.YouTubeArtistMenu
import re.muwmix.yuma.ui.menu.YouTubePlaylistMenu
import re.muwmix.yuma.ui.menu.YouTubeSongMenu
import re.muwmix.yuma.ui.screens.recap.RecapHomeEntrySummary
import re.muwmix.yuma.ui.utils.LocalAppContentObscured
import re.muwmix.yuma.ui.utils.LocalPlayerIsExpanded

@Composable
internal fun QuickPicksHeroContent(
    distinctQuickPicks: List<Song>,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    modifier: Modifier = Modifier,
    heroCarouselRichCards: Boolean = true,
    keepListening: List<LocalItem> = emptyList(),
    forgottenFavorites: List<Song> = emptyList(),
    similarRecommendations: List<SimilarRecommendation> = emptyList(),
    accountPlaylists: List<PlaylistItem> = emptyList(),
    activeRecapSummary: RecapHomeEntrySummary? = null,
    onOpenRecap: (Int) -> Unit = {},
    scope: CoroutineScope = rememberCoroutineScope(),
) {
    val haptics = rememberYumaHaptics()
    val animationsDisabled = LocalAnimationsDisabled.current
    val isPlayerExpanded = LocalPlayerIsExpanded.current
    val isAppObscured by LocalAppContentObscured.current

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isLifecycleResumed = event.targetState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
    var isSectionInViewport by remember { mutableStateOf(true) }

    val isCarouselActive = isLifecycleResumed && !isPlayerExpanded && !isAppObscured && isSectionInViewport

    val heroItems = remember(distinctQuickPicks) {
        distinctQuickPicks.map { song ->
            HeroItem(
                id = song.id,
                title = song.song.title,
                artist = song.artists.joinToString(", ") { it.name },
                thumbnailUrl = song.song.thumbnailUrl,
            )
        }
    }
    val displayItems = remember(
        heroCarouselRichCards,
        distinctQuickPicks,
        heroItems.size,
        keepListening,
        forgottenFavorites,
        similarRecommendations,
        accountPlaylists,
        activeRecapSummary,
    ) {
        buildHeroCarouselItems(
            richCardsEnabled = heroCarouselRichCards,
            quickPicks = distinctQuickPicks,
            rollCandidatesCount = heroItems.size,
            keepListening = keepListening,
            forgottenFavorites = forgottenFavorites,
            similarRecommendations = similarRecommendations,
            accountPlaylists = accountPlaylists,
            activeRecapSummary = activeRecapSummary,
        )
    }
    val songMap = remember(distinctQuickPicks) {
        distinctQuickPicks.associateBy { it.id }
    }

    val rollController = rememberHeroRollController()

    HeroRollEffects(
        controller = rollController,
        items = heroItems,
        isCarouselActive = isCarouselActive,
        animationsDisabled = animationsDisabled,
    )

    fun playSong(song: Song, toggleIfCurrent: Boolean = true) {
        if (song.id == mediaMetadata()?.id) {
            if (toggleIfCurrent) {
                playerConnection.player.togglePlayPause()
            } else if (!playerConnection.player.playWhenReady) {
                playerConnection.player.play()
            }
        } else {
            playerConnection.playQueue(
                if (song.song.isLocal) {
                    ListQueue(items = listOf(song.toMediaItem()))
                } else {
                    YouTubeQueue.radio(song.toMediaMetadata())
                }
            )
        }
    }

    fun playTrack(id: String, toggleIfCurrent: Boolean = true) {
        val song = songMap[id] ?: return
        playSong(song, toggleIfCurrent)
    }

    val currentPlayTrack by rememberUpdatedState(::playTrack)

    LaunchedEffect(rollController) {
        var lastHandledToken = rollController.state.completionToken
        snapshotFlow { rollController.state.completionToken }
            .collect { token ->
                if (token > lastHandledToken) {
                    lastHandledToken = token
                    val winner = rollController.state.result
                    if (rollController.state.phase == HeroRollPhase.Landed && winner != null) {
                        currentPlayTrack(winner.id, false)
                    }
                }
            }
    }

    fun showSongMenu(song: Song) {
        haptics.longPress()
        menuState.show {
            SongMenu(
                originalSong = song,
                navController = navController,
                onDismiss = menuState::dismiss,
            )
        }
    }

    fun showTrackMenu(id: String) {
        val song = songMap[id] ?: return
        showSongMenu(song)
    }

    fun onLocalItemClick(item: LocalItem) {
        when (item) {
            is Song -> playSong(item)
            is Album -> navController.navigate("album/${item.id}")
            is Artist -> navController.navigate("artist/${item.id}")
            is Playlist -> navController.navigate("local_playlist/${item.id}")
        }
    }

    fun onLocalItemLongClick(item: LocalItem) {
        when (item) {
            is Song -> showSongMenu(item)
            is Album -> {
                haptics.longPress()
                menuState.show {
                    AlbumMenu(
                        originalAlbum = item,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
                }
            }
            is Artist -> {
                haptics.longPress()
                menuState.show {
                    ArtistMenu(
                        originalArtist = item,
                        coroutineScope = scope,
                        onDismiss = menuState::dismiss,
                    )
                }
            }
            is Playlist -> {
                haptics.longPress()
                menuState.show {
                    PlaylistMenu(
                        playlist = item,
                        coroutineScope = scope,
                        onDismiss = menuState::dismiss,
                    )
                }
            }
        }
    }

    fun onYtItemClick(item: YTItem) {
        when (item) {
            is SongItem -> {
                if (item.id == mediaMetadata()?.id) {
                    playerConnection.player.togglePlayPause()
                } else {
                    playerConnection.playQueue(
                        YouTubeQueue(
                            item.endpoint ?: WatchEndpoint(videoId = item.id),
                            item.toMediaMetadata(),
                        ),
                    )
                }
            }
            is AlbumItem -> navController.navigate("album/${item.id}")
            is ArtistItem -> navController.navigate("artist/${item.id}")
            is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
        }
    }

    fun onYtItemLongClick(item: YTItem) {
        haptics.longPress()
        menuState.show {
            when (item) {
                is SongItem -> YouTubeSongMenu(
                    song = item,
                    navController = navController,
                    onDismiss = menuState::dismiss,
                )
                is AlbumItem -> YouTubeAlbumMenu(
                    albumItem = item,
                    navController = navController,
                    onDismiss = menuState::dismiss,
                )
                is ArtistItem -> YouTubeArtistMenu(
                    artist = item,
                    onDismiss = menuState::dismiss,
                )
                is PlaylistItem -> YouTubePlaylistMenu(
                    playlist = item,
                    coroutineScope = scope,
                    onDismiss = menuState::dismiss,
                )
            }
        }
    }

    fun onPlaylistClick(playlist: PlaylistItem) {
        val playEndpoint = playlist.playEndpoint
        if (playEndpoint != null) {
            playerConnection.playQueue(YouTubeQueue.playlist(playEndpoint))
        } else {
            navController.navigate("online_playlist/${playlist.id}")
        }
    }

    fun onPlaylistLongClick(playlist: PlaylistItem) {
        haptics.longPress()
        menuState.show {
            YouTubePlaylistMenu(
                playlist = playlist,
                coroutineScope = scope,
                onDismiss = menuState::dismiss,
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                val visible = bounds.bottom > 0 && bounds.top < screenHeightPx
                if (isSectionInViewport != visible) {
                    isSectionInViewport = visible
                }
            }
    ) {
        val heroHeight = HomeLayoutConfig.heroCarouselHeight(maxWidth)

        HeroCarousel(
            displayItems = displayItems,
            rollState = rollController.state,
            mediaMetadata = mediaMetadata,
            isPlaying = isPlaying,
            isCarouselActive = isCarouselActive,
            onTrackClick = ::playTrack,
            onTrackLongClick = ::showTrackMenu,
            onLocalItemClick = ::onLocalItemClick,
            onLocalItemLongClick = ::onLocalItemLongClick,
            onYtItemClick = ::onYtItemClick,
            onYtItemLongClick = ::onYtItemLongClick,
            onPlaylistClick = ::onPlaylistClick,
            onPlaylistLongClick = ::onPlaylistLongClick,
            onOpenRecap = onOpenRecap,
            onRoll = { rollController.roll(isCarouselActive, animationsDisabled) },
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight),
        )
    }
}
