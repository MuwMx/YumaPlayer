/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.screens.account

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.GridThumbnailHeight
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.YouTubeGridItem
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.component.YumaEmptyState
import re.muwmix.yuma.ui.component.YumaMood
import re.muwmix.yuma.ui.component.shimmer.GridItemPlaceHolder
import re.muwmix.yuma.ui.component.shimmer.ShimmerHost
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.YouTubeAlbumMenu
import re.muwmix.yuma.ui.menu.YouTubeArtistMenu
import re.muwmix.yuma.ui.menu.YouTubePlaylistMenu
import re.muwmix.yuma.ui.screens.settings.account.header.ProfileHeroHeader
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.YumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow

@Composable
fun AccountScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: AccountViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val haptics = rememberYumaHaptics()
    val coroutineScope = rememberCoroutineScope()
    val layoutDirection = LocalLayoutDirection.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val profile by viewModel.accountProfile.collectAsStateWithLifecycle()

    val lazyGridState = rememberLazyGridState()
    val tokens = LocalYumaDesignTokens.current
    val cardShape = rememberYumaCardShape(tokens = tokens)
    val pixelCardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val isHeaderInViewport by remember {
        derivedStateOf {
            val visible = lazyGridState.layoutInfo.visibleItemsInfo
            visible.isEmpty() || visible.any { it.index == 0 }
        }
    }

    val playerInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues()

    LazyVerticalGrid(
        state = lazyGridState,
        columns = GridCells.Adaptive(minSize = GridThumbnailHeight + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(if (tokens.pixelCornersEnabled) 8.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(if (tokens.pixelCornersEnabled) 8.dp else 0.dp),
        contentPadding = PaddingValues(
            start = playerInsets.calculateStartPadding(layoutDirection) + if (tokens.pixelCornersEnabled) 8.dp else 0.dp,
            end = playerInsets.calculateEndPadding(layoutDirection) + if (tokens.pixelCornersEnabled) 8.dp else 0.dp,
            top = 0.dp,
            bottom = playerInsets.calculateBottomPadding(),
        ),
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) {
        item(
            key = "account_header",
            contentType = "account_header",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            ProfileHeroHeader(
                avatarUrl = profile.avatarUrl,
                displayName = profile.name.ifBlank { stringResource(R.string.account) },
                handle = profile.handle,
                isLoggedIn = profile.name.isNotBlank(),
                isViewportVisible = isHeaderInViewport,
                onAccountActionClick = { navController.navigate("settings/account") },
            )
        }

        when (val state = uiState) {
            AccountScreenUiState.Loading -> {
                item(
                    key = "account_filter_chips",
                    contentType = "account_filter_chips",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Box(modifier = Modifier.padding(vertical = 12.dp)) {
                        AccountContentTypeChips(
                            selectedType = AccountContentType.PLAYLISTS,
                            onSelectType = {},
                        )
                    }
                }

                items(8, key = { "shimmer_$it" }) {
                    ShimmerHost {
                        GridItemPlaceHolder(fillMaxWidth = true)
                    }
                }
            }

            AccountScreenUiState.Empty -> {
                item(
                    key = "account_empty",
                    contentType = "account_empty",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    YumaEmptyState(
                        title = stringResource(R.string.no_title),
                        mood = YumaMood.Welcome,
                    )
                }
            }

            is AccountScreenUiState.Error -> {
                item(
                    key = "account_error",
                    contentType = "account_error",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    YumaEmptyState(
                        title = state.message ?: stringResource(R.string.error_unknown),
                        mood = YumaMood.Oops,
                    )
                }
            }

            is AccountScreenUiState.Success -> {
                item(
                    key = "account_filter_chips",
                    contentType = "account_filter_chips",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Box(modifier = Modifier.padding(vertical = 12.dp)) {
                        AccountContentTypeChips(
                            selectedType = state.selectedContentType,
                            onSelectType = { viewModel.setSelectedContentType(it) },
                        )
                    }
                }

                when (state.selectedContentType) {
                    AccountContentType.PLAYLISTS -> {
                        items(
                            items = state.playlists.distinctBy { it.id },
                            key = { it.id },
                        ) { item ->
                            AccountGridCard(
                                item = item,
                                transformKey = "playlist-${item.id}",
                                tokens = tokens,
                                cardShape = cardShape,
                                pixelCardBg = pixelCardBg,
                                shadowPad = shadowPad,
                                onClick = { navController.navigate("online_playlist/${item.id}") },
                                onLongClick = {
                                    haptics.longPress()
                                    menuState.show {
                                        YouTubePlaylistMenu(
                                            playlist = item,
                                            coroutineScope = coroutineScope,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                            )
                        }
                    }

                    AccountContentType.ALBUMS -> {
                        items(
                            items = state.albums.distinctBy { it.id },
                            key = { it.id },
                        ) { item ->
                            AccountGridCard(
                                item = item,
                                transformKey = "album-${item.id}",
                                tokens = tokens,
                                cardShape = cardShape,
                                pixelCardBg = pixelCardBg,
                                shadowPad = shadowPad,
                                onClick = { navController.navigate("album/${item.id}") },
                                onLongClick = {
                                    haptics.longPress()
                                    menuState.show {
                                        YouTubeAlbumMenu(
                                            albumItem = item,
                                            navController = navController,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                            )
                        }
                    }

                    AccountContentType.ARTISTS -> {
                        items(
                            items = state.artists.distinctBy { it.id },
                            key = { it.id },
                        ) { item ->
                            AccountGridCard(
                                item = item,
                                transformKey = "artist-${item.id}",
                                tokens = tokens,
                                cardShape = cardShape,
                                pixelCardBg = pixelCardBg,
                                shadowPad = shadowPad,
                                onClick = { navController.navigate("artist/${item.id}") },
                                onLongClick = {
                                    haptics.longPress()
                                    menuState.show {
                                        YouTubeArtistMenu(
                                            artist = item,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountGridCard(
    item: YTItem,
    transformKey: String,
    tokens: YumaDesignTokens,
    cardShape: Shape,
    pixelCardBg: Color,
    shadowPad: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val itemModifier = Modifier
        .then(if (tokens.pixelCornersEnabled) Modifier.padding(end = shadowPad, bottom = shadowPad) else Modifier)
        .containerTransformSource(
            key = transformKey,
            coverUrl = item.thumbnail,
        )
        .combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        )
        .then(
            if (tokens.pixelCornersEnabled) {
                Modifier
                    .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                    .yumaGlassCard(
                        shape = cardShape,
                        backgroundColor = pixelCardBg,
                        position = YumaSegmentPosition.Single,
                    )
                    .padding(8.dp)
            } else {
                Modifier
            },
        )
    if (tokens.pixelCornersEnabled) {
        CompositionLocalProvider(LocalYumaSurfaceColor provides pixelCardBg) {
            YouTubeGridItem(
                item = item,
                fillMaxWidth = true,
                modifier = itemModifier,
            )
        }
    } else {
        YouTubeGridItem(
            item = item,
            fillMaxWidth = true,
            modifier = itemModifier,
        )
    }
}

@Composable
private fun AccountContentTypeChips(
    selectedType: AccountContentType,
    onSelectType: (AccountContentType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chips = listOf(
        AccountContentType.PLAYLISTS to stringResource(R.string.filter_playlists),
        AccountContentType.ALBUMS to stringResource(R.string.filter_albums),
        AccountContentType.ARTISTS to stringResource(R.string.filter_artists),
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Spacer(Modifier.width(4.dp))
        chips.forEach { (type, label) ->
            YumaChip(
                label = label,
                selected = selectedType == type,
                onClick = { onSelectType(type) },
            )
        }
        Spacer(Modifier.width(4.dp))
    }
}