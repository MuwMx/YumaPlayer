/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.browse

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.GridThumbnailHeight
import re.muwmix.yuma.constants.HomeShelfThumbnailCornerRadius
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.ui.component.IconButton
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.YumaEmptyState
import re.muwmix.yuma.ui.component.YumaMood
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.component.YouTubeGridItem
import re.muwmix.yuma.ui.component.shimmer.GridItemPlaceHolder
import re.muwmix.yuma.ui.component.shimmer.ShimmerHost
import re.muwmix.yuma.ui.menu.YouTubeAlbumMenu
import re.muwmix.yuma.ui.menu.YouTubeArtistMenu
import re.muwmix.yuma.ui.menu.YouTubePlaylistMenu
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.yumaCombinedClickable
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.ui.screens.browse.BrowseViewModel
import re.muwmix.yuma.ui.screens.browse.YouTubeBrowseUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    browseId: String?,
    viewModel: BrowseViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current
    val isPlaying = playerConnection?.isPlaying?.collectAsStateWithLifecycle()?.value ?: false
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        when (val state = uiState) {
            YouTubeBrowseUiState.Loading -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = GridThumbnailHeight + 24.dp),
                    contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(8, key = { "loading-$it" }) {
                        ShimmerHost { GridItemPlaceHolder(fillMaxWidth = true) }
                    }
                }
            }
            is YouTubeBrowseUiState.Success -> {
                val contentItems = state.result.items.flatMap { it.items }.distinctBy { it.id }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = GridThumbnailHeight + 24.dp),
                    contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(contentItems, key = { it.id }) { item ->
                        YouTubeGridItem(
                            item = item,
                            isPlaying = isPlaying,
                            fillMaxWidth = true,
                            thumbnailCornerRadius = HomeShelfThumbnailCornerRadius,
                            coroutineScope = coroutineScope,
                            modifier = Modifier
                                .containerTransformSource(
                                    key =
                                        when (item) {
                                            is AlbumItem -> "album-${item.id}"
                                            is ArtistItem -> "artist-${item.id}"
                                            is PlaylistItem -> "playlist-${item.id}"
                                            else -> null
                                        },
                                    coverUrl = item.thumbnail,
                                )
                                .yumaCombinedClickable(
                                pressedScale = 0.96f,
                                onClick = {
                                    when (item) {
                                        is AlbumItem -> navController.navigate("album/${item.id}")
                                        is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                                        is ArtistItem -> navController.navigate("artist/${item.id}")
                                        else -> Unit
                                    }
                                },
                                onLongClick = {
                                    menuState.show {
                                        when (item) {
                                            is AlbumItem -> YouTubeAlbumMenu(
                                                albumItem = item,
                                                navController = navController,
                                                onDismiss = menuState::dismiss,
                                            )
                                            is PlaylistItem -> YouTubePlaylistMenu(
                                                playlist = item,
                                                coroutineScope = coroutineScope,
                                                onDismiss = menuState::dismiss,
                                            )
                                            is ArtistItem -> YouTubeArtistMenu(
                                                artist = item,
                                                onDismiss = menuState::dismiss,
                                            )
                                            else -> Unit
                                        }
                                    }
                                },
                            ),
                        )
                    }
                }
            }
            YouTubeBrowseUiState.Empty -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(LocalPlayerAwareWindowInsets.current.asPaddingValues()),
                contentAlignment = Alignment.Center,
            ) {
                YumaEmptyState(
                    title = stringResource(R.string.no_results_found),
                    mood = YumaMood.Shrug,
                    action = {
                        YumaButton(
                            onClick = viewModel::retry,
                            variant = YumaButtonVariant.Primary,
                        ) {
                            Text(stringResource(R.string.retry))
                        }
                    },
                )
            }
            is YouTubeBrowseUiState.Error -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(LocalPlayerAwareWindowInsets.current.asPaddingValues())
                    .padding(
                        horizontal = SettingsDimensions.ScreenHorizontalPadding,
                        vertical = SettingsDimensions.ScreenBottomPadding,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                Text(
                    text = stringResource(state.messageResId),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(SettingsDimensions.SectionSpacing))
                YumaButton(
                    onClick = viewModel::retry,
                    variant = YumaButtonVariant.Primary,
                ) {
                    Text(stringResource(R.string.retry))
                }
            }
        }

        TopAppBar(
            title = { Text((uiState as? YouTubeBrowseUiState.Success)?.result?.title.orEmpty()) },
            navigationIcon = {
                re.muwmix.yuma.ui.component.YumaBackButton(
                    onClick = navController::navigateUp,
                    onLongClick = navController::backToMain,
                    modifier = Modifier.padding(start = 8.dp),
                )
            },
            scrollBehavior = scrollBehavior,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}
