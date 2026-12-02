/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.downloads

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.downloads.DownloadSectionUiModel
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.ui.component.EmptyPlaceholder
import moe.rukamori.archivetune.ui.component.YumaCollapsingScaffold
import moe.rukamori.archivetune.ui.component.rememberCollapseProgress
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.viewmodels.DownloadLibraryEvent
import moe.rukamori.archivetune.viewmodels.DownloadLibraryScreenState
import moe.rukamori.archivetune.viewmodels.DownloadLibraryTab
import moe.rukamori.archivetune.viewmodels.DownloadLibraryViewModel

@Composable
fun DownloadLibraryScreen(
    navController: NavController,
    viewModel: DownloadLibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.screenState.collectAsStateWithLifecycle()
    val playerConnection = LocalPlayerConnection.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel, playerConnection) {
        viewModel.events.collect { event ->
            when (event) {
                is DownloadLibraryEvent.Message -> {
                    snackbarHostState.showSnackbar(navController.context.getString(event.messageRes))
                }

                is DownloadLibraryEvent.Navigate -> {
                    navController.navigate(event.route)
                }

                is DownloadLibraryEvent.PlaySong -> {
                    playerConnection?.playQueue(
                        ListQueue(
                            title = event.metadata.title,
                            items = event.queue.map { metadata -> metadata.toMediaItem() },
                            startIndex = event.startIndex,
                        ),
                    )
                }
            }
        }
    }

    DownloadLibraryScreenContent(
        state = state,
        snackbarHostState = snackbarHostState,
        viewModel = viewModel,
        onBack = navController::navigateUp,
        onBackToMain = navController::backToMain,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DownloadLibraryScreenContent(
    state: DownloadLibraryScreenState,
    snackbarHostState: SnackbarHostState,
    viewModel: DownloadLibraryViewModel,
    onBack: () -> Unit,
    onBackToMain: () -> Unit,
) {
    val selectedTab = state.selectedTab()
    val query = state.query()
    val isSearchActive = state.isSearchActive()
    val tabs = remember { DownloadLibraryTab.entries }
    val pagerState = rememberPagerState(initialPage = tabs.indexOf(selectedTab), pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    val downloadedListState = rememberLazyListState()
    val progressListState = rememberLazyListState()
    val activeListState =
        if (pagerState.currentPage == DownloadLibraryTab.PROGRESS.ordinal) {
            progressListState
        } else {
            downloadedListState
        }
    val collapseProgressState = rememberCollapseProgress(activeListState)

    BackHandler(enabled = isSearchActive, onBack = viewModel::closeSearch)

    LaunchedEffect(selectedTab) {
        val targetPage = tabs.indexOf(selectedTab)
        if (pagerState.currentPage != targetPage) pagerState.animateScrollToPage(targetPage)
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page -> viewModel.selectTab(tabs[page]) }
    }

    YumaCollapsingScaffold(
        title = stringResource(R.string.downloads),
        modifier = Modifier.fillMaxSize(),
        onBack = onBack,
        onBackLongClick = onBackToMain,
        progressProvider = { collapseProgressState.value },
        actions = {
            DownloadLibraryActions(
                sort = state.sort,
                onSelectSortField = viewModel::selectSortField,
                onSelectSortOrder = viewModel::selectSortOrder,
                onActivateSearch = viewModel::activateSearch,
            )
        },
        searchBar =
            if (isSearchActive) {
                {
                    DownloadSearchBar(
                        query = query,
                        onQueryChange = viewModel::updateQuery,
                        onSubmitSearch = viewModel::submitSearch,
                        onCloseSearch = viewModel::closeSearch,
                        onClearQuery = viewModel::clearQuery,
                    )
                }
            } else {
                null
            },
        subHeader = {
            DownloadTabs(
                tabs = tabs,
                pagerState = pagerState,
                onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when (state) {
            is DownloadLibraryScreenState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingIndicator()
                }
            }

            is DownloadLibraryScreenState.Error -> {
                EmptyPlaceholder(
                    icon = R.drawable.error,
                    text = stringResource(state.messageRes),
                    modifier = Modifier.padding(innerPadding),
                )
            }

            is DownloadLibraryScreenState.Empty,
            is DownloadLibraryScreenState.Success,
            -> {
                val downloadedSections = (state as? DownloadLibraryScreenState.Success)?.library?.downloadedSections.orEmpty()
                val progressSections = (state as? DownloadLibraryScreenState.Success)?.library?.progressSections.orEmpty()
                DownloadPager(
                    pagerState = pagerState,
                    query = query,
                    downloadedSections = downloadedSections,
                    progressSections = progressSections,
                    downloadedListState = downloadedListState,
                    progressListState = progressListState,
                    contentPadding = innerPadding,
                    viewModel = viewModel,
                )
            }
        }
    }

    state.pendingRemoval?.let { removal ->
        DownloadRemovalConfirmationDialog(
            pendingRemoval = removal,
            onConfirm = viewModel::confirmRemove,
            onDismiss = viewModel::dismissRemoveConfirmation,
        )
    }
}

@Composable
private fun DownloadPager(
    pagerState: PagerState,
    query: String,
    downloadedSections: List<DownloadSectionUiModel>,
    progressSections: List<DownloadSectionUiModel>,
    downloadedListState: LazyListState,
    progressListState: LazyListState,
    contentPadding: PaddingValues,
    viewModel: DownloadLibraryViewModel,
) {
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.Top,
    ) { page ->
        val inProgress = page == DownloadLibraryTab.PROGRESS.ordinal
        DownloadSections(
            sections = if (inProgress) progressSections else downloadedSections,
            inProgress = inProgress,
            query = query,
            listState = if (inProgress) progressListState else downloadedListState,
            contentPadding = contentPadding,
            onOpenEntry = viewModel::open,
            onPauseEntry = viewModel::pause,
            onResumeEntry = viewModel::resume,
            onRemoveEntry = viewModel::remove,
            onRequestRemoveEntry = viewModel::requestRemove,
            onPauseSection = viewModel::pause,
            onResumeSection = viewModel::resume,
            onRemoveSection = viewModel::remove,
            onRequestRemoveSection = viewModel::requestRemove,
        )
    }
}

private fun DownloadLibraryScreenState.selectedTab(): DownloadLibraryTab =
    when (this) {
        is DownloadLibraryScreenState.Loading -> selectedTab
        is DownloadLibraryScreenState.Success -> selectedTab
        is DownloadLibraryScreenState.Empty -> selectedTab
        is DownloadLibraryScreenState.Error -> selectedTab
    }

private fun DownloadLibraryScreenState.query(): String =
    when (this) {
        is DownloadLibraryScreenState.Loading -> query
        is DownloadLibraryScreenState.Success -> query
        is DownloadLibraryScreenState.Empty -> query
        is DownloadLibraryScreenState.Error -> query
    }

private fun DownloadLibraryScreenState.isSearchActive(): Boolean =
    when (this) {
        is DownloadLibraryScreenState.Loading -> isSearchActive
        is DownloadLibraryScreenState.Success -> isSearchActive
        is DownloadLibraryScreenState.Empty -> isSearchActive
        is DownloadLibraryScreenState.Error -> isSearchActive
    }
