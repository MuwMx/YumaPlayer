/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.OnlineSearchEngine
import re.muwmix.yuma.constants.SpotifyConnectedKey
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_ALBUM
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_ARTIST
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_COMMUNITY_PLAYLIST
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_FEATURED_PLAYLIST
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_SONG
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_VIDEO
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.innertube.pages.SearchSummary
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.spotify.SpotifyPlaceholders
import re.muwmix.yuma.spotify.spotifyAwareQueue
import re.muwmix.yuma.spotify.toPlaceholderId
import re.muwmix.yuma.spotify.toPlaceholderMetadata
import re.muwmix.yuma.spotify.models.SpotifyAlbum
import re.muwmix.yuma.spotify.models.SpotifyArtist
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.spotify.models.SpotifyTrack
import re.muwmix.yuma.ui.component.EmptyPlaceholder
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.shimmer.ListItemPlaceHolder
import re.muwmix.yuma.ui.component.shimmer.ShimmerHost
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.SpotifyAlbumMenu
import re.muwmix.yuma.ui.menu.SpotifyArtistMenu
import re.muwmix.yuma.ui.menu.SpotifyPlaylistMenu
import re.muwmix.yuma.ui.menu.SpotifyTrackMenu
import re.muwmix.yuma.ui.screens.search.OnlineSearchViewModel
import re.muwmix.yuma.utils.rememberPreference

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OnlineSearchResult(
    navController: NavController,
    viewModel: OnlineSearchViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val haptics = rememberYumaHaptics()
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()

    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val searchFilter by viewModel.filter.collectAsStateWithLifecycle()
    val searchSort by viewModel.sort.collectAsStateWithLifecycle()
    val searchEngine by viewModel.searchEngine.collectAsStateWithLifecycle()
    val spotifyConnected by rememberPreference(SpotifyConnectedKey, false)
    val isSpotifyAuthenticated = spotifyConnected && Spotify.isAuthenticated()
    val spotifyResult by viewModel.spotifyResult.collectAsStateWithLifecycle()
    val isSpotifyLoading by viewModel.isSpotifyLoading.collectAsStateWithLifecycle()
    val searchSummary = viewModel.summaryPage

    LaunchedEffect(viewModel) {
        viewModel.openArtistEvents.collect { artistId ->
            navController.navigate("artist/$artistId")
        }
    }
    val itemsPage by remember(searchFilter) {
        derivedStateOf {
            searchFilter?.value?.let {
                viewModel.viewStateMap[it]
            }
        }
    }
    val allModeSections =
        buildList<SearchSummary> {
            searchSummary
                ?.summaries
                ?.firstOrNull()
                ?.takeIf { it.items.isNotEmpty() }
                ?.let(::add)

            listOf(
                FILTER_SONG to stringResource(R.string.filter_songs),
                FILTER_VIDEO to stringResource(R.string.filter_videos),
                FILTER_ALBUM to stringResource(R.string.filter_albums),
                FILTER_ARTIST to stringResource(R.string.filter_artists),
                FILTER_COMMUNITY_PLAYLIST to stringResource(R.string.filter_community_playlists),
                FILTER_FEATURED_PLAYLIST to stringResource(R.string.filter_featured_playlists),
            ).forEach { (sectionFilter, sectionTitle) ->
                viewModel.viewStateMap[sectionFilter.value]
                    ?.items
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { items ->
                        add(SearchSummary(title = sectionTitle, items = viewModel.sortedItems(items, searchSort)))
                    }
            }
        }
    val isAllModeLoaded =
        searchSummary != null ||
            listOf(
                FILTER_SONG,
                FILTER_VIDEO,
                FILTER_ALBUM,
                FILTER_ARTIST,
                FILTER_COMMUNITY_PLAYLIST,
                FILTER_FEATURED_PLAYLIST,
            ).all { viewModel.viewStateMap.containsKey(it.value) }

    LaunchedEffect(lazyListState) {
        snapshotFlow {
            lazyListState.layoutInfo.visibleItemsInfo.any { it.key == "loading" }
        }.collect { shouldLoadMore ->
            if (!shouldLoadMore) return@collect
            viewModel.loadMore()
        }
    }

    val ytItemContent: @Composable LazyItemScope.(YTItem) -> Unit = { item: YTItem ->
        OnlineSearchItemRow(
            item = item,
            navController = navController,
            playerConnection = playerConnection,
            isPlaying = isPlaying,
            mediaMetadata = mediaMetadata,
            coroutineScope = coroutineScope,
            menuState = menuState,
            haptics = haptics,
        )
    }

    val spotifyTracks = spotifyResult?.tracks?.items.orEmpty()
    val spotifyAlbums = spotifyResult?.albums?.items.orEmpty()
    val spotifyArtists = spotifyResult?.artists?.items.orEmpty()
    val spotifyPlaylists = spotifyResult?.playlists?.items.orEmpty()
    val hasAnySpotifyResults =
        spotifyTracks.isNotEmpty() ||
            spotifyAlbums.isNotEmpty() ||
            spotifyArtists.isNotEmpty() ||
            spotifyPlaylists.isNotEmpty()

    val onSpotifyTrackClick: (SpotifyTrack, List<SpotifyTrack>) -> Unit = click@{ track, queueTracks ->
        val startId = track.toPlaceholderId() ?: return@click
        val items = queueTracks.mapNotNull { it.toPlaceholderMetadata() }
        SpotifyPlaceholders.register(items)
        val queueStart = items.indexOfFirst { it.id == startId }.takeIf { it >= 0 } ?: return@click

        val requestToken = playerConnection.beginPlayQueueRequest()
        playerConnection.playQueueIfCurrent(
            spotifyAwareQueue(
                title = viewModel.query,
                items = items,
                startIndex = queueStart,
            ),
            generation = requestToken,
        )
    }
    val onSpotifyTrackMenu: (SpotifyTrack, List<SpotifyTrack>) -> Unit = { track, queueTracks ->
        menuState.show {
            SpotifyTrackMenu(
                track = track,
                navController = navController,
                onPlay = { onSpotifyTrackClick(track, queueTracks) },
                onDismiss = menuState::dismiss,
            )
        }
    }
    val onSpotifyAlbumMenu: (SpotifyAlbum) -> Unit = { album ->
        menuState.show {
            SpotifyAlbumMenu(
                album = album,
                navController = navController,
                onOpen = { navController.navigate("spotify_album/${album.id}") },
                onDismiss = menuState::dismiss,
            )
        }
    }
    val onSpotifyArtistMenu: (SpotifyArtist) -> Unit = { artist ->
        menuState.show {
            SpotifyArtistMenu(
                artist = artist,
                navController = navController,
                onOpen = { viewModel.resolveSpotifyArtist(artist.name) },
                onDismiss = menuState::dismiss,
            )
        }
    }
    val onSpotifyPlaylistMenu: (SpotifyPlaylist) -> Unit = { playlist ->
        menuState.show {
            SpotifyPlaylistMenu(
                playlist = playlist,
                navController = navController,
                onOpen = { navController.navigate("spotify_playlist/${playlist.id}") },
                onDismiss = menuState::dismiss,
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        SearchFilterHeader(
            searchFilter = searchFilter,
            onFilterChange = {
                if (viewModel.filter.value != it) {
                    viewModel.filter.value = it
                }
                coroutineScope.launch {
                    lazyListState.animateScrollToItem(0)
                }
            },
            searchEngine = searchEngine,
            isSpotifyAuthenticated = isSpotifyAuthenticated,
            onSearchEngineChange = { engine ->
                if (viewModel.searchEngine.value != engine) {
                    viewModel.setSearchEngine(engine)
                    coroutineScope.launch {
                        lazyListState.animateScrollToItem(0)
                    }
                }
            },
        )

        LazyColumn(
            state = lazyListState,
            contentPadding =
                LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                    .add(WindowInsets(top = 8.dp))
                    .asPaddingValues(),
            modifier = Modifier.weight(1f),
        ) {
            if (searchEngine == OnlineSearchEngine.SPOTIFY) {
                if (searchFilter == null) {
                    if (spotifyTracks.isNotEmpty()) {
                        item(key = "spotify_header_tracks", contentType = "section_header") {
                            OnlineSearchSectionHeader(
                                summary = SearchSummary(title = stringResource(R.string.filter_songs), items = emptyList()),
                            )
                        }
                        items(
                            items = spotifyTracks.distinctBy { it.id },
                            key = { "spotify_all_track_${it.id}" },
                            contentType = { "spotify_search_track" },
                        ) { track ->
                            SpotifySearchTrackRow(
                                track = track,
                                isActive = mediaMetadata?.id == track.id,
                                isPlaying = isPlaying,
                                onClick = { onSpotifyTrackClick(track, spotifyTracks) },
                                onMenuClick = { onSpotifyTrackMenu(track, spotifyTracks) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                    if (spotifyAlbums.isNotEmpty()) {
                        item(key = "spotify_header_albums", contentType = "section_header") {
                            OnlineSearchSectionHeader(
                                summary = SearchSummary(title = stringResource(R.string.filter_albums), items = emptyList()),
                            )
                        }
                        items(
                            items = spotifyAlbums.distinctBy { it.id },
                            key = { "spotify_all_album_${it.id}" },
                            contentType = { "spotify_search_album" },
                        ) { album ->
                            SpotifySearchAlbumRow(
                                album = album,
                                onClick = { navController.navigate("spotify_album/${album.id}") },
                                onMenuClick = { onSpotifyAlbumMenu(album) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                    if (spotifyArtists.isNotEmpty()) {
                        item(key = "spotify_header_artists", contentType = "section_header") {
                            OnlineSearchSectionHeader(
                                summary = SearchSummary(title = stringResource(R.string.filter_artists), items = emptyList()),
                            )
                        }
                        items(
                            items = spotifyArtists.distinctBy { it.id },
                            key = { "spotify_all_artist_${it.id}" },
                            contentType = { "spotify_search_artist" },
                        ) { artist ->
                            SpotifySearchArtistRow(
                                artist = artist,
                                onClick = { viewModel.resolveSpotifyArtist(artist.name) },
                                onMenuClick = { onSpotifyArtistMenu(artist) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                    if (spotifyPlaylists.isNotEmpty()) {
                        item(key = "spotify_header_playlists", contentType = "section_header") {
                            OnlineSearchSectionHeader(
                                summary = SearchSummary(title = stringResource(R.string.filter_playlists), items = emptyList()),
                            )
                        }
                        items(
                            items = spotifyPlaylists.distinctBy { it.id },
                            key = { "spotify_all_playlist_${it.id}" },
                            contentType = { "spotify_search_playlist" },
                        ) { playlist ->
                            SpotifySearchPlaylistRow(
                                playlist = playlist,
                                onClick = { navController.navigate("spotify_playlist/${playlist.id}") },
                                onMenuClick = { onSpotifyPlaylistMenu(playlist) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }

                    if (!hasAnySpotifyResults && !isSpotifyLoading) {
                        item(key = "empty_spotify_all", contentType = "empty") {
                            OnlineSearchEmptyBlock()
                        }
                    }
                } else {
                    when (searchFilter) {
                        FILTER_SONG -> {
                            items(
                                items = spotifyTracks.distinctBy { it.id },
                                key = { "spotify_filtered_track_${it.id}" },
                                contentType = { "spotify_search_track" },
                            ) { track ->
                                SpotifySearchTrackRow(
                                    track = track,
                                    isActive = mediaMetadata?.id == track.id,
                                    isPlaying = isPlaying,
                                    onClick = { onSpotifyTrackClick(track, spotifyTracks) },
                                    onMenuClick = { onSpotifyTrackMenu(track, spotifyTracks) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }

                        FILTER_ALBUM -> {
                            items(
                                items = spotifyAlbums.distinctBy { it.id },
                                key = { "spotify_filtered_album_${it.id}" },
                                contentType = { "spotify_search_album" },
                            ) { album ->
                                SpotifySearchAlbumRow(
                                    album = album,
                                    onClick = { navController.navigate("spotify_album/${album.id}") },
                                    onMenuClick = { onSpotifyAlbumMenu(album) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }

                        FILTER_ARTIST -> {
                            items(
                                items = spotifyArtists.distinctBy { it.id },
                                key = { "spotify_filtered_artist_${it.id}" },
                                contentType = { "spotify_search_artist" },
                            ) { artist ->
                                SpotifySearchArtistRow(
                                    artist = artist,
                                    onClick = { viewModel.resolveSpotifyArtist(artist.name) },
                                    onMenuClick = { onSpotifyArtistMenu(artist) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }

                        FILTER_COMMUNITY_PLAYLIST -> {
                            items(
                                items = spotifyPlaylists.distinctBy { it.id },
                                key = { "spotify_filtered_playlist_${it.id}" },
                                contentType = { "spotify_search_playlist" },
                            ) { playlist ->
                                SpotifySearchPlaylistRow(
                                    playlist = playlist,
                                    onClick = { navController.navigate("spotify_playlist/${playlist.id}") },
                                    onMenuClick = { onSpotifyPlaylistMenu(playlist) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }

                        else -> Unit
                    }

                    val hasFilteredSpotifyItems =
                        when (searchFilter) {
                            FILTER_SONG -> spotifyTracks.isNotEmpty()
                            FILTER_ALBUM -> spotifyAlbums.isNotEmpty()
                            FILTER_ARTIST -> spotifyArtists.isNotEmpty()
                            FILTER_COMMUNITY_PLAYLIST -> spotifyPlaylists.isNotEmpty()
                            else -> false
                        }
                    if (!hasFilteredSpotifyItems && !isSpotifyLoading) {
                        item(key = "empty_spotify_filtered", contentType = "empty") {
                            OnlineSearchEmptyBlock()
                        }
                    }
                }

                if (isSpotifyLoading && !hasAnySpotifyResults) {
                    item(key = "initial_loading_spotify", contentType = "loading") {
                        ShimmerHost {
                            repeat(8) {
                                ListItemPlaceHolder()
                            }
                        }
                    }
                }
            } else {
                if (searchFilter == null) {
                    allModeSections.forEachIndexed { index, summary ->
                        if (index > 0) {
                            item(key = "divider_$index", contentType = "divider") {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                )
                            }
                        }

                        item(
                            key = "section_header_${summary.title}_$index",
                            contentType = "section_header",
                        ) {
                            OnlineSearchSectionHeader(summary = summary)
                        }

                        itemsIndexed(
                            items = viewModel.sortedItems(summary.items, searchSort),
                            key = { itemIndex, item -> "${summary.title}/${item.id}/$itemIndex" },
                            contentType = { itemIndex, _ ->
                                if (summary.isTopResults && itemIndex == 0) "top_result_card" else "search_result"
                            },
                        ) { itemIndex, item ->
                            if (summary.isTopResults && itemIndex == 0) {
                                OnlineSearchTopResultCard(
                                    item = item,
                                    navController = navController,
                                    playerConnection = playerConnection,
                                    isPlaying = isPlaying,
                                    mediaMetadata = mediaMetadata,
                                    coroutineScope = coroutineScope,
                                    menuState = menuState,
                                    haptics = haptics,
                                    modifier = Modifier.animateItem(),
                                )
                            } else {
                                ytItemContent(item)
                            }
                        }

                        item(
                            key = "section_spacer_${summary.title}_$index",
                            contentType = "section_spacer",
                        ) {
                            Spacer(Modifier.height(4.dp))
                        }
                    }

                    if (allModeSections.isEmpty() && isAllModeLoaded) {
                        item(key = "empty_all", contentType = "empty") {
                            OnlineSearchEmptyBlock()
                        }
                    }
                } else {
                    items(
                        items = viewModel.sortedItems(itemsPage?.items.orEmpty().distinctBy { it.id }, searchSort),
                        key = { "filtered_${it.id}" },
                        contentType = { "search_result" },
                        itemContent = ytItemContent,
                    )

                    if (itemsPage?.continuation != null) {
                        item(key = "loading", contentType = "loading") {
                            OnlineSearchLoadingBlock()
                        }
                    }

                    if (itemsPage?.items?.isEmpty() == true) {
                        item(key = "empty_filtered", contentType = "empty") {
                            OnlineSearchEmptyBlock()
                        }
                    }
                }

                if ((searchFilter == null && allModeSections.isEmpty() && !isAllModeLoaded) || (searchFilter != null && itemsPage == null)) {
                    item(key = "initial_loading", contentType = "loading") {
                        ShimmerHost {
                            repeat(8) {
                                ListItemPlaceHolder()
                            }
                        }
                    }
                }
            }
        }
    }
}
