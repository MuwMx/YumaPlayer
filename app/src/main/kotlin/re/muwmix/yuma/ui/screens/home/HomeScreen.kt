/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.home.HomeAction
import re.muwmix.yuma.home.HomeScreenState
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.YumaMood
import re.muwmix.yuma.ui.component.rememberRevealSeenState
import re.muwmix.yuma.ui.screens.home.HomeContent
import re.muwmix.yuma.ui.screens.home.HomeStatePane
import re.muwmix.yuma.home.HomeViewModel

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    navController: NavController,
    headerScrollConnection: NestedScrollConnection? = null,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current

    val screenState by viewModel.screenState.collectAsStateWithLifecycle()
    val isPlayingState = playerConnection.isPlaying.collectAsStateWithLifecycle()
    val mediaMetadataState = playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val isPlayingProvider = remember(isPlayingState) { { isPlayingState.value } }
    val mediaMetadataProvider = remember(mediaMetadataState) { { mediaMetadataState.value } }

    val lazyListState = rememberLazyListState()
    val forgottenFavoritesGridState = rememberLazyGridState()
    val revealSeenState = rememberRevealSeenState(autoCompleteFirstPass = false)
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val homeBackStackEntry = remember(lifecycleOwner, navController) {
        lifecycleOwner as? NavBackStackEntry ?: navController.currentBackStackEntry
    }

    LaunchedEffect(homeBackStackEntry) {
        val handle = homeBackStackEntry?.savedStateHandle ?: return@LaunchedEffect
        handle.getStateFlow("scrollToTop", false).collect { shouldScroll ->
            if (shouldScroll) {
                lazyListState.animateScrollToItem(0)
                handle["scrollToTop"] = false
            }
        }
    }

    val successState = screenState as? HomeScreenState.Success
    val uiState = successState?.uiState
    val selectedChip = uiState?.selectedChip
    val currentContinuation by rememberUpdatedState(uiState?.homePage?.continuation)

    LaunchedEffect(Unit) {
        snapshotFlow {
            val layoutInfo = lazyListState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow null
            val total = layoutInfo.totalItemsCount
            currentContinuation?.takeIf { total > 0 && lastVisible >= total - 6 }
        }.distinctUntilChanged().collect { continuation ->
            if (continuation != null) {
                viewModel.onAction(HomeAction.LoadMore(continuation))
            }
        }
    }

    if (selectedChip != null) {
        BackHandler {
            viewModel.onAction(HomeAction.SelectChip(selectedChip))
        }
    }

    LaunchedEffect(uiState?.showCategoryChips, selectedChip) {
        if (uiState?.showCategoryChips == false && selectedChip != null) {
            viewModel.onAction(HomeAction.SelectChip(selectedChip))
        }
    }

    // Attach the shell's floating-header connection inside this screen (Step 2b) so
    // Home's scroll/fling writes Home's own header state and can't leak into another
    // route's header. Bubbling reaches this ancestor Box before any shell connection.
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .then(
                    if (headerScrollConnection != null) {
                        Modifier.nestedScroll(headerScrollConnection)
                    } else {
                        Modifier
                    },
                ),
    ) {
        when (val state = screenState) {
            HomeScreenState.Loading -> {
                HomeStatePane(
                    iconResId = null,
                    messageResId = null,
                    showLoadingIndicator = true,
                )
            }

            HomeScreenState.Empty -> {
                HomeStatePane(
                    iconResId = R.drawable.music_note,
                    messageResId = R.string.no_results_found,
                    actionResId = R.string.retry,
                    onAction = { viewModel.onAction(HomeAction.Refresh) },
                    mood = YumaMood.NoMusic,
                )
            }

            is HomeScreenState.Error -> {
                HomeStatePane(
                    iconResId = R.drawable.ic_about,
                    messageResId = state.messageResId,
                    actionResId = R.string.retry,
                    onAction = { viewModel.onAction(HomeAction.Refresh) },
                    mood =
                        if (state.messageResId == R.string.error_no_internet) {
                            YumaMood.NoInternet
                        } else {
                            YumaMood.Oops
                        },
                )
            }

            is HomeScreenState.Success -> {
                HomeContent(
                    uiState = state.uiState,
                    mediaMetadata = mediaMetadataProvider,
                    isPlaying = isPlayingProvider,
                    navController = navController,
                    playerConnection = playerConnection,
                    menuState = menuState,
                    scope = scope,
                    lazyListState = lazyListState,
                    forgottenFavoritesGridState = forgottenFavoritesGridState,
                    revealSeenState = revealSeenState,
                    onAction = viewModel::onAction,
                    headerScrollConnection = headerScrollConnection,
                )
            }
        }
    }
}
