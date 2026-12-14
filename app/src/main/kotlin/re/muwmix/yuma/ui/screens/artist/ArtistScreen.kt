/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.artist

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.component.glass.rememberGlassState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AppBarHeight
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.ui.component.HeaderType
import re.muwmix.yuma.ui.screens.album.AlbumErrorContent
import re.muwmix.yuma.ui.component.HideOnScrollFAB
import re.muwmix.yuma.ui.component.IconButton
import re.muwmix.yuma.ui.component.ImmersiveArtworkTokens
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.ProvideArtworkSurface
import re.muwmix.yuma.ui.component.YumaTopBarTitle
import re.muwmix.yuma.ui.component.artworkBackground
import re.muwmix.yuma.ui.component.asScrollContract
import re.muwmix.yuma.ui.component.rememberArtworkBackground
import re.muwmix.yuma.ui.component.rememberRevealSeenState
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.navigation.containerTransformCover
import re.muwmix.yuma.ui.scaffold.HeaderGlassBackdrop
import re.muwmix.yuma.ui.scaffold.rememberHeaderScrollProgress
import re.muwmix.yuma.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: ArtistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val haptics = rememberYumaHaptics()
    val coroutineScope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()

    val loadedArtistPage = viewModel.artistPage
    val libraryArtist by viewModel.libraryArtist.collectAsStateWithLifecycle()
    val loadedLibrarySongs by viewModel.librarySongs.collectAsStateWithLifecycle()
    val loadedLibraryAlbums by viewModel.libraryAlbums.collectAsStateWithLifecycle()
    val blockState by viewModel.blockState.collectAsStateWithLifecycle()
    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)
    val (disableBlur) = rememberPreference(DisableBlurKey, false)

    val lazyListState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showLocal by rememberSaveable { mutableStateOf(false) }

    val uiState =
        rememberArtistUiState(
            loadedArtistPage = loadedArtistPage,
            libraryArtist = libraryArtist,
            loadedLibrarySongs = loadedLibrarySongs,
            loadedLibraryAlbums = loadedLibraryAlbums,
            blockState = blockState,
            showLocal = showLocal,
        )

    val actions =
        rememberArtistActions(
            viewModel = viewModel,
            onShowLocalChange = { showLocal = it },
        )

    ArtistEffects(
        viewModel = viewModel,
        snackbarHostState = snackbarHostState,
        context = context,
        libraryArtist = libraryArtist,
        onShowLocalChange = { showLocal = it },
    )

    val screenWidthDp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val expandedHeight = screenWidthDp * HeaderType.ARTIST.heightRatio
    val systemBarsTopPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val topPadding = systemBarsTopPadding + AppBarHeight

    val fallbackCover = remember(viewModel.artistId) { containerTransformCover("artist-${viewModel.artistId}") }
    val thumbnail = uiState.artistPage?.artist?.thumbnail ?: uiState.libraryArtist?.artist?.thumbnailUrl ?: fallbackCover
    val hasHeader = uiState.showLocal || uiState.artistPage != null
    val hasArtworkBackdrop = hasHeader && !thumbnail.isNullOrBlank()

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

    val showTopBarTitle by remember { derivedStateOf { lazyListState.firstVisibleItemIndex > 0 } }
    val artworkBackground = rememberArtworkBackground(thumbnail)
    val fabGlassState = rememberGlassState()
    val revealSeenState = rememberRevealSeenState()

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .artworkBackground(artworkBackground),
    ) {
        ProvideArtworkSurface(artworkBackground) {
            LazyColumn(
                state = lazyListState,
                contentPadding = contentPadding,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .glassRoot(fabGlassState),
            ) {
                if (uiState.artistPage == null && !uiState.showLocal && viewModel.loadFailed) {
                    item(key = "artist_error") {
                        AlbumErrorContent(
                            isNotFound = false,
                            topPadding = topPadding,
                            onRetry = viewModel::fetchArtistsFromYTM,
                        )
                    }
                } else if (uiState.artistPage == null && !uiState.showLocal) {
                    artistShimmerItem(
                        expandedHeight = expandedHeight,
                        topPadding = topPadding,
                    )
                } else {
                    item(key = ARTIST_KEY_HEADER, contentType = "header") {
                        ArtistHeroContent(
                            artistPage = uiState.artistPage,
                            libraryArtist = uiState.libraryArtist,
                            librarySongs = uiState.librarySongs,
                            libraryAlbums = uiState.libraryAlbums,
                            showLocal = uiState.showLocal,
                            thumbnailUrl = thumbnail,
                            systemBarsTopPadding = systemBarsTopPadding,
                            headerProgress = headerProgress,
                            disableBlur = disableBlur,
                            playerConnection = playerConnection,
                            database = database,
                        )
                    }

                    item(key = ARTIST_KEY_HERO_PAGER, contentType = "hero_pager") {
                        ArtistHeroPagerSection(
                            artistPage = uiState.artistPage,
                            artistName =
                                uiState.artistPage?.artist?.title
                                    ?: uiState.libraryArtist?.artist?.name,
                            playerConnection = playerConnection,
                            onAboutClick = {
                                val aboutIndex =
                                    artistAboutItemIndex(
                                        artistPage = uiState.artistPage,
                                        showLocal = uiState.showLocal,
                                        librarySongs = uiState.librarySongs,
                                        libraryAlbums = uiState.libraryAlbums,
                                        hideExplicit = hideExplicit,
                                    )
                                val maxIndex = (lazyListState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                                coroutineScope.launch {
                                    lazyListState.animateScrollToItem(aboutIndex.coerceIn(0, maxIndex))
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (uiState.showLocal) {
                        artistLibrarySections(
                            artistId = viewModel.artistId,
                            libraryArtist = uiState.libraryArtist,
                            librarySongs = uiState.librarySongs,
                            libraryAlbums = uiState.libraryAlbums,
                            hideExplicit = hideExplicit,
                            navController = navController,
                            playerConnection = playerConnection,
                            mediaMetadata = mediaMetadata,
                            isPlaying = isPlaying,
                            menuState = menuState,
                            haptics = haptics,
                            coroutineScope = coroutineScope,
                            revealSeenState = revealSeenState,
                        )
                    } else {
                        artistOnlineSections(
                            artistPage = uiState.artistPage,
                            artistId = viewModel.artistId,
                            navController = navController,
                            playerConnection = playerConnection,
                            mediaMetadata = mediaMetadata,
                            isPlaying = isPlaying,
                            menuState = menuState,
                            haptics = haptics,
                            coroutineScope = coroutineScope,
                            revealSeenState = revealSeenState,
                        )
                    }

                    val aboutArtistPage = uiState.artistPage
                    val aboutDescription = aboutArtistPage?.description?.takeIf { it.isNotBlank() }
                    val aboutArtistName =
                        aboutArtistPage?.artist?.title ?: uiState.libraryArtist?.artist?.name
                    if (aboutArtistPage != null && aboutDescription != null) {
                        item(key = ARTIST_KEY_ABOUT, contentType = "about") {
                            ArtistAboutSection(
                                description = aboutDescription,
                                artistName = aboutArtistName,
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }

            HeaderGlassBackdrop(
                progress = headerProgress,
                hasCollapsibleHeader = hasArtworkBackdrop,
                glassState = fabGlassState,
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
                title = {
                    YumaTopBarTitle(
                        visible = showTopBarTitle,
                        text = uiState.artistPage?.artist?.title ?: uiState.libraryArtist?.artist?.name ?: "",
                    )
                },
            navigationIcon = {
                TopAppBarBackButton(navController = navController)
            },
            actions = {
                IconButton(
                    onClick = {
                        showArtistOverflowMenu(
                            menuState = menuState,
                            uiState = uiState,
                            onAction = viewModel::onAction,
                        )
                    },
                    onLongClick = {},
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = stringResource(R.string.more_options),
                    )
                }
            },
        )

            HideOnScrollFAB(
                visible = uiState.librarySongs.isNotEmpty() && uiState.libraryArtist?.artist?.isLocal != true,
                scrollContract = lazyListState.asScrollContract(),
                icon = if (showLocal) R.drawable.language else R.drawable.library_music,
                label = if (showLocal) stringResource(R.string.together_online) else stringResource(R.string.filter_library),
                glassState = fabGlassState,
                onClick = {
                    showLocal = showLocal.not()
                    if (!showLocal && uiState.artistPage == null) viewModel.fetchArtistsFromYTM()
                },
            )

            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
                        .align(Alignment.BottomCenter),
            )
        }
    }
}
