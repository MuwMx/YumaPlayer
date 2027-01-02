/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.RecapDismissedYearKey
import re.muwmix.yuma.constants.SpotifyAccountAvatarUrlKey
import re.muwmix.yuma.constants.SpotifyAccountNameKey
import re.muwmix.yuma.home.HomeAction
import re.muwmix.yuma.home.HomeUiState
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.ui.component.ExpressivePullToRefreshBox
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.RevealSeenState
import re.muwmix.yuma.ui.component.carousel.LocalHeroScrollProgress
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.ui.scaffold.BindHeaderScroll
import re.muwmix.yuma.ui.screens.recap.RecapHomeEntryCard
import re.muwmix.yuma.ui.screens.recap.RecapRepository
import re.muwmix.yuma.ui.screens.recap.RecapStoryOverlay
import re.muwmix.yuma.ui.screens.recap.RecapTransitionState
import re.muwmix.yuma.ui.utils.SnapLayoutInfoProvider
import re.muwmix.yuma.utils.rememberPreference

@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
internal fun HomeContent(
    uiState: HomeUiState,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    scope: CoroutineScope,
    lazyListState: LazyListState,
    forgottenFavoritesGridState: LazyGridState,
    revealSeenState: RevealSeenState,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    headerScrollConnection: NestedScrollConnection? = null,
) {
    val db = LocalDatabase.current
    val recapYear = remember { RecapRepository.resolveHomeEntryYear() }
    var dismissedYear by rememberPreference(RecapDismissedYearKey, 0)
    val (spotifyAvatarUrl) = rememberPreference(SpotifyAccountAvatarUrlKey, "")
    val (spotifyAccountName) = rememberPreference(SpotifyAccountNameKey, "")
    val effectiveRecapAvatar = uiState.accountImageUrl?.takeIf { it.isNotBlank() }
        ?: spotifyAvatarUrl.takeIf { it.isNotBlank() }
    val effectiveRecapName = uiState.accountName.takeIf { it.isNotBlank() } ?: spotifyAccountName
    var recapSummary by remember(db, recapYear, dismissedYear, effectiveRecapName) {
        mutableStateOf(
            if (recapYear == null || dismissedYear == recapYear) {
                null
            } else {
                RecapRepository.cachedHomeEntrySummary(db, recapYear, effectiveRecapName)
            }
        )
    }

    LaunchedEffect(revealSeenState) {
        revealSeenState.completeFirstPass()
    }

    LaunchedEffect(db, recapYear, dismissedYear, effectiveRecapName) {
        recapSummary = if (recapYear == null || dismissedYear == recapYear) {
            null
        } else {
            RecapRepository.homeEntrySummary(db, recapYear, effectiveRecapName)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        ExpressivePullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { onAction(HomeAction.Refresh) },
            modifier = Modifier.fillMaxSize(),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val forgottenItemWidthFactor = if (maxWidth * 0.475f >= 320.dp) 0.475f else 0.9f
                val forgottenItemWidth = maxWidth.coerceAtMost(HomeFeedMaxWidth) * forgottenItemWidthFactor
                val forgottenSnapLayoutInfoProvider =
                    remember(forgottenFavoritesGridState, forgottenItemWidthFactor) {
                        SnapLayoutInfoProvider(
                            lazyGridState = forgottenFavoritesGridState,
                            positionInLayout = { layoutSize, itemSize ->
                                layoutSize * forgottenItemWidthFactor / 2f - itemSize / 2f
                            },
                        )
                    }

                val mediaContext =
                    remember(mediaMetadata, isPlaying, navController, playerConnection, menuState, scope, revealSeenState) {
                        HomeFeedMediaContext(
                            mediaMetadata = mediaMetadata,
                            isPlaying = isPlaying,
                            navController = navController,
                            playerConnection = playerConnection,
                            menuState = menuState,
                            scope = scope,
                            revealSeenState = revealSeenState,
                        )
                    }

                val isFilterActive = uiState.selectedChip != null
                val insetsPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues()
                val isHeroMode = uiState.quickPicksDisplayMode == re.muwmix.yuma.constants.QuickPicksDisplayMode.HERO
                val isHeroPresent = isHeroMode && !isFilterActive && uiState.quickPicks.isNotEmpty()

                val headerScrollProgress = BindHeaderScroll(
                    connection = headerScrollConnection,
                    lazyListState = lazyListState,
                    hasCollapsibleHeader = isHeroPresent,
                    collapseDistance = 360.dp,
                    standardThreshold = 48.dp,
                )

                LazyColumn(
                    state = lazyListState,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = insetsPadding.calculateLeftPadding(LocalLayoutDirection.current),
                        top = if (isHeroPresent) 0.dp else insetsPadding.calculateTopPadding(),
                        end = insetsPadding.calculateRightPadding(LocalLayoutDirection.current),
                        bottom = insetsPadding.calculateBottomPadding(),
                    ),
                    modifier = Modifier
                        .widthIn(max = HomeFeedMaxWidth)
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                ) {
                    if (!isHeroPresent) {
                        homeCategoryChipsSection(
                            uiState = uiState,
                            onAction = onAction,
                        )
                    }

                    val activeRecapSummary = if (!isFilterActive && recapYear != null && dismissedYear != recapYear) recapSummary else null
                    if (!isHeroPresent && activeRecapSummary != null && recapYear != null) {
                        item(
                            key = "home_recap_entry",
                            contentType = "recap_entry",
                        ) {
                            RecapHomeEntryCard(
                                summary = activeRecapSummary,
                                avatarUrl = effectiveRecapAvatar,
                                onOpen = { cardBounds, avatarBounds ->
                                    RecapTransitionState.open(activeRecapSummary.year, cardBounds, avatarBounds)
                                },
                                onDismiss = { dismissedYear = recapYear },
                                modifier = homeShelfAnimateItem(revealSeenState.isFirstPass),
                            )
                        }
                    }

                    if (!isFilterActive && uiState.quickPicks.isNotEmpty()) {
                        item(
                            key = "home_quick_picks",
                            contentType = "quick_picks",
                        ) {
                            CompositionLocalProvider(LocalHeroScrollProgress provides headerScrollProgress) {
                                QuickPicksSection(
                                    quickPicks = uiState.quickPicks,
                                    mediaMetadata = mediaMetadata,
                                    isPlaying = isPlaying,
                                    displayMode = uiState.quickPicksDisplayMode,
                                    navController = navController,
                                    playerConnection = playerConnection,
                                    menuState = menuState,
                                    modifier = homeShelfAnimateItem(revealSeenState.isFirstPass),
                                    heroCarouselRichCards = uiState.heroCarouselRichCards,
                                    keepListening = uiState.keepListening,
                                    forgottenFavorites = uiState.forgottenFavorites,
                                    similarRecommendations = uiState.similarRecommendations,
                                    accountPlaylists = uiState.accountPlaylists,
                                    activeRecapSummary = activeRecapSummary,
                                    onOpenRecap = { year ->
                                        RecapTransitionState.open(year, Rect.Zero, Rect.Zero)
                                    },
                                    scope = scope,
                                )
                            }
                        }
                    }

                    if (isHeroPresent) {
                        homeCategoryChipsSection(
                            uiState = uiState,
                            onAction = onAction,
                        )
                    }

                    if (isHeroPresent && activeRecapSummary != null && recapYear != null) {
                        sectionSpacer("recap_entry")
                        item(
                            key = "home_recap_entry",
                            contentType = "recap_entry",
                        ) {
                            RecapHomeEntryCard(
                                summary = activeRecapSummary,
                                avatarUrl = effectiveRecapAvatar,
                                onOpen = { cardBounds, avatarBounds ->
                                    RecapTransitionState.open(activeRecapSummary.year, cardBounds, avatarBounds)
                                },
                                onDismiss = { dismissedYear = recapYear },
                                modifier = homeShelfAnimateItem(revealSeenState.isFirstPass),
                            )
                        }
                    }

                    if (!isFilterActive) {
                        if (uiState.speedDialItems.isNotEmpty()) {
                            sectionSpacer("speed_dial")
                            item(
                                key = "home_speed_dial_header",
                                contentType = "section_header",
                            ) {
                                HomeSectionHeader(
                                    title = stringResource(R.string.speed_dial),
                                    modifier = homeShelfAnimateItem(revealSeenState.isFirstPass),
                                )
                            }
                            item(
                                key = "home_speed_dial",
                                contentType = "speed_dial",
                            ) {
                                SpeedDialSection(
                                    speedDialItems = uiState.speedDialItems,
                                    mediaMetadata = mediaMetadata,
                                    isPlaying = isPlaying,
                                    navController = navController,
                                    playerConnection = playerConnection,
                                    menuState = menuState,
                                    scope = scope,
                                    modifier = homeShelfAnimateItem(revealSeenState.isFirstPass),
                                )
                            }
                        }

                        if (uiState.keepListening.isNotEmpty()) {
                            sectionSpacer("keep_listening")
                            item(
                                key = "home_keep_listening_header",
                                contentType = "section_header",
                            ) {
                                HomeSectionHeader(
                                    title = stringResource(R.string.keep_listening),
                                    modifier = homeShelfAnimateItem(revealSeenState.isFirstPass),
                                )
                            }
                            item(
                                key = "home_keep_listening",
                                contentType = "media_shelf",
                            ) {
                                KeepListeningSection(
                                    keepListening = uiState.keepListening,
                                    mediaMetadata = mediaMetadata,
                                    isPlaying = isPlaying,
                                    navController = navController,
                                    playerConnection = playerConnection,
                                    menuState = menuState,
                                    scope = scope,
                                    revealSeenState = revealSeenState,
                                    modifier = homeShelfAnimateItem(revealSeenState.isFirstPass),
                                )
                            }
                        }

                        homeCommunitySection(
                            uiState = uiState,
                            mediaContext = mediaContext,
                        )

                        if (uiState.accountPlaylists.isNotEmpty()) {
                            sectionSpacer("account_playlists")
                            item(
                                key = "home_account_playlists",
                                contentType = "media_shelf",
                            ) {
                                Column(modifier = homeShelfAnimateItem(revealSeenState.isFirstPass)) {
                                    AccountPlaylistsTitle(
                                        accountName = uiState.accountName,
                                        accountImageUrl = uiState.accountImageUrl,
                                        onClick = { navController.navigate("account") },
                                    )
                                    AccountPlaylistsSection(
                                        accountPlaylists = uiState.accountPlaylists,
                                        mediaMetadata = mediaMetadata,
                                        isPlaying = isPlaying,
                                        navController = navController,
                                        playerConnection = playerConnection,
                                        menuState = menuState,
                                        scope = scope,
                                        revealSeenState = revealSeenState,
                                    )
                                }
                            }
                        }

                        homeForgottenFavoritesSection(
                            uiState = uiState,
                            mediaContext = mediaContext,
                            forgottenItemWidth = forgottenItemWidth,
                            forgottenFavoritesGridState = forgottenFavoritesGridState,
                            forgottenSnapLayoutInfoProvider = forgottenSnapLayoutInfoProvider,
                        )

                        homeSimilarRecommendationsSection(
                            uiState = uiState,
                            mediaContext = mediaContext,
                        )
                    }

                    homeRemoteSections(
                        uiState = uiState,
                        mediaContext = mediaContext,
                    )

                    homeLoadingMoreItem(
                        isLoadingMore = uiState.isLoadingMore,
                    )
                }
            }
        }

        if (RecapTransitionState.isOpen) {
            RecapStoryOverlay(
                targetYear = RecapTransitionState.targetYear,
                originBounds = RecapTransitionState.originBounds,
                avatarBounds = RecapTransitionState.avatarBounds,
                accountName = effectiveRecapName,
                accountImageUrl = effectiveRecapAvatar,
                onClose = { RecapTransitionState.close() },
            )
        }
    }
}
