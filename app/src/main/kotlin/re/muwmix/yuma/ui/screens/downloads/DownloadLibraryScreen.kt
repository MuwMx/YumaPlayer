/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.downloads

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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.downloads.DownloadSectionUiModel
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.YumaCollapsingScaffold
import re.muwmix.yuma.ui.component.YumaEmptyState
import re.muwmix.yuma.ui.component.YumaMood
import re.muwmix.yuma.ui.component.rememberCollapseProgress
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.menu.SelectionSongMenu
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.viewmodels.DownloadLibraryEvent
import re.muwmix.yuma.viewmodels.DownloadLibraryScreenState
import re.muwmix.yuma.viewmodels.DownloadLibraryTab
import re.muwmix.yuma.viewmodels.DownloadLibraryViewModel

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
    val menuState = LocalMenuState.current
    val haptics = rememberYumaHaptics()
    val downloadedListState = rememberLazyListState()
    val progressListState = rememberLazyListState()
    val isProgressTab = pagerState.currentPage == DownloadLibraryTab.PROGRESS.ordinal
    val activeListState =
        if (isProgressTab) {
            progressListState
        } else {
            downloadedListState
        }
    val collapseProgressState = rememberCollapseProgress(activeListState)

    val downloadedSections = (state as? DownloadLibraryScreenState.Success)?.library?.downloadedSections.orEmpty()
    val progressSections = (state as? DownloadLibraryScreenState.Success)?.library?.progressSections.orEmpty()
    val activeSections = if (isProgressTab) progressSections else downloadedSections
    val visibleSongs = remember(activeSections) { collectVisibleSongs(activeSections) }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedSongIds by remember { mutableStateOf(emptySet<String>()) }

    val selectedSongs =
        remember(visibleSongs, selectedSongIds) {
            visibleSongs.filter { it.id in selectedSongIds }
        }
    val selectedCount = selectedSongs.size
    val allSelected = visibleSongs.isNotEmpty() && selectedCount == visibleSongs.size

    val clearSelection = {
        selectionMode = false
        selectedSongIds = emptySet()
    }
    val toggleSongSelection = { song: Song ->
        val nextIds =
            if (song.id in selectedSongIds) {
                selectedSongIds - song.id
            } else {
                selectedSongIds + song.id
            }
        selectedSongIds = nextIds
        if (nextIds.isEmpty()) {
            selectionMode = false
        }
    }
    val enterSelection = { song: Song ->
        haptics.longPress()
        if (!selectionMode) {
            selectionMode = true
            selectedSongIds = setOf(song.id)
        } else {
            toggleSongSelection(song)
        }
    }
    val toggleSelectAll = {
        if (allSelected) {
            clearSelection()
        } else {
            selectedSongIds = visibleSongs.mapTo(mutableSetOf()) { it.id }
        }
    }

    BackHandler(enabled = selectionMode || isSearchActive) {
        if (selectionMode) {
            clearSelection()
        } else {
            viewModel.closeSearch()
        }
    }

    LaunchedEffect(selectedTab) {
        val targetPage = tabs.indexOf(selectedTab)
        if (pagerState.currentPage != targetPage) pagerState.animateScrollToPage(targetPage)
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page -> viewModel.selectTab(tabs[page]) }
    }
    LaunchedEffect(pagerState.currentPage) {
        if (selectionMode) clearSelection()
    }

    YumaCollapsingScaffold(
        title =
            if (selectionMode) {
                pluralStringResource(R.plurals.n_song, selectedCount, selectedCount)
            } else {
                stringResource(R.string.downloads)
            },
        modifier = Modifier.fillMaxSize(),
        onBack = if (selectionMode) clearSelection else onBack,
        onBackLongClick = if (selectionMode) null else onBackToMain,
        progressProvider = { collapseProgressState.value },
        actions = {
            if (selectionMode) {
                IconButton(onClick = toggleSelectAll) {
                    Icon(
                        painter =
                            painterResource(
                                if (allSelected) R.drawable.deselect else R.drawable.select_all,
                            ),
                        contentDescription = null,
                    )
                }
                IconButton(
                    onClick = {
                        menuState.show {
                            SelectionSongMenu(
                                songSelection = selectedSongs,
                                onDismiss = menuState::dismiss,
                                clearAction = clearSelection,
                            )
                        }
                    },
                    enabled = selectedSongs.isNotEmpty(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = stringResource(R.string.more_options),
                    )
                }
            } else {
                if (visibleSongs.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            selectionMode = true
                            selectedSongIds = emptySet()
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.select_all),
                            contentDescription = null,
                        )
                    }
                }
                DownloadLibraryActions(
                    sort = state.sort,
                    onSelectSortField = viewModel::selectSortField,
                    onSelectSortOrder = viewModel::selectSortOrder,
                    onActivateSearch = viewModel::activateSearch,
                )
            }
        },
        searchBar =
            if (isSearchActive && !selectionMode) {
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
                YumaEmptyState(
                    title = stringResource(state.messageRes),
                    mood = YumaMood.Oops,
                    modifier = Modifier.padding(innerPadding),
                )
            }

            is DownloadLibraryScreenState.Empty,
            is DownloadLibraryScreenState.Success,
            -> {
                DownloadPager(
                    pagerState = pagerState,
                    query = query,
                    downloadedSections = downloadedSections,
                    progressSections = progressSections,
                    downloadedListState = downloadedListState,
                    progressListState = progressListState,
                    contentPadding = innerPadding,
                    selectionMode = selectionMode,
                    selectedSongIds = selectedSongIds,
                    onToggleSongSelection = toggleSongSelection,
                    onEnterSelection = enterSelection,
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
    selectionMode: Boolean,
    selectedSongIds: Set<String>,
    onToggleSongSelection: (Song) -> Unit,
    onEnterSelection: (Song) -> Unit,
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
            selectionMode = selectionMode,
            selectedSongIds = selectedSongIds,
            onToggleSongSelection = onToggleSongSelection,
            onEnterSelection = onEnterSelection,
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

private fun collectVisibleSongs(sections: List<DownloadSectionUiModel>): List<Song> {
    val seenIds = mutableSetOf<String>()
    val result = mutableListOf<Song>()
    fun addIfNew(song: Song?) {
        if (song != null && seenIds.add(song.id)) {
            result.add(song)
        }
    }
    sections.forEach { section ->
        section.entries.forEach { entry ->
            addIfNew(entry.song)
            entry.children.forEach { child ->
                addIfNew(child.song)
            }
        }
    }
    return result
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
