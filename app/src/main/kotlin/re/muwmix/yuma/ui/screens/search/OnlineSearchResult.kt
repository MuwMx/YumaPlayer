/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.search

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.OnlineSearchEngine
import re.muwmix.yuma.constants.SpotifyConnectedKey
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_ALBUM
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_ARTIST
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_COMMUNITY_PLAYLIST
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_SONG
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
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.YumaMascotLoadingState
import re.muwmix.yuma.ui.menu.SpotifyAlbumMenu
import re.muwmix.yuma.ui.menu.SpotifyArtistMenu
import re.muwmix.yuma.ui.menu.SpotifyPlaylistMenu
import re.muwmix.yuma.ui.menu.SpotifyTrackMenu
import re.muwmix.yuma.ui.screens.search.OnlineSearchViewModel
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.yumaSegmentPosition
import re.muwmix.yuma.utils.rememberPreference

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OnlineSearchResult(
    navController: NavController,
    viewModel: OnlineSearchViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()

    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val searchFilter by viewModel.filter.collectAsStateWithLifecycle()
    val searchSort by viewModel.sort.collectAsStateWithLifecycle()
    val searchEngine by viewModel.searchEngine.collectAsStateWithLifecycle()
    val revealSeen = rememberRevealSeenState(viewModel.query, searchFilter, searchEngine)
    val headerMorph = remember(viewModel.query) { Animatable(0f) }
    val animationsDisabled = LocalAnimationsDisabled.current
    val headerDensity = LocalDensity.current
    val headerDropPx = remember(headerDensity) { with(headerDensity) { 14.dp.toPx() } }

    LaunchedEffect(viewModel.query) {
        headerMorph.snapTo(0f)
        if (animationsDisabled) {
            headerMorph.snapTo(1f)
        } else {
            headerMorph.animateTo(1f, SearchMorphSpring)
        }
    }

    val spotifyConnected by rememberPreference(SpotifyConnectedKey, false)
    val isSpotifyAuthenticated = spotifyConnected && Spotify.isAuthenticated()
    val spotifyResult by viewModel.spotifyResult.collectAsStateWithLifecycle()
    val isSpotifyLoading by viewModel.isSpotifyLoading.collectAsStateWithLifecycle()
    val spotifyError by viewModel.spotifyError.collectAsStateWithLifecycle()
    val searchSummary = viewModel.summaryPage
    val summaryError = viewModel.summaryError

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
        searchSummary
            ?.summaries
            .orEmpty()
            .mapNotNull { summary ->
                if (summary.isTopResults) {
                    summary.takeIf { it.items.isNotEmpty() }
                } else {
                    val sorted = viewModel.sortedItems(summary.items, searchSort)
                    sorted.takeIf { it.isNotEmpty() }?.let { summary.copy(items = it) }
                }
            }
    val isAllModeLoaded = searchSummary != null
    val activeFilterError = searchFilter?.let { viewModel.filterErrorMap[it.value] }

    LaunchedEffect(lazyListState) {
        snapshotFlow {
            lazyListState.layoutInfo.visibleItemsInfo.any { it.key == "loading" }
        }.collect { shouldLoadMore ->
            if (!shouldLoadMore) return@collect
            viewModel.loadMore()
        }
    }

    val ytItemContent: @Composable LazyItemScope.(YTItem, YumaSegmentPosition, Modifier) -> Unit =
        { item, position, itemModifier ->
            OnlineSearchItemRow(
                item = item,
                navController = navController,
                playerConnection = playerConnection,
                isPlaying = isPlaying,
                mediaMetadata = mediaMetadata,
                coroutineScope = coroutineScope,
                position = position,
                modifier = itemModifier,
                menuState = menuState,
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
            modifier =
                Modifier.graphicsLayer {
                    val p = if (animationsDisabled) 1f else headerMorph.value.coerceIn(0f, 1f)
                    alpha = p
                    translationY = -(1f - p) * headerDropPx
                    scaleY = 0.88f + 0.12f * p
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                },
        )

        LazyColumn(
            state = lazyListState,
            contentPadding =
                LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                    .add(WindowInsets(top = 8.dp))
                    .asPaddingValues(),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentGap),
            modifier = Modifier.weight(1f),
        ) {
            if (searchEngine == OnlineSearchEngine.SPOTIFY) {
                if (searchFilter == null) {
                    if (spotifyTracks.isNotEmpty()) {
                        val tracks = spotifyTracks.distinctBy { it.id }
                        item(key = "spotify_header_tracks", contentType = "section_header") {
                            OnlineSearchSectionHeader(
                                summary = SearchSummary(title = stringResource(R.string.filter_songs), items = emptyList()),
                                modifier =
                                    Modifier
                                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                        .yumaPillMorphIn(
                                            key = "spotify_header_tracks",
                                            seenState = revealSeen,
                                            cascade = true,
                                        ),
                            )
                        }
                        itemsIndexed(
                            items = tracks,
                            key = { _, track -> "spotify_all_track_${track.id}" },
                            contentType = { _, _ -> "spotify_search_track" },
                        ) { index, track ->
                            SpotifySearchTrackRow(
                                track = track,
                                isActive = mediaMetadata?.id == track.id,
                                isPlaying = isPlaying,
                                position = yumaSegmentPosition(index, tracks.size),
                                onClick = { onSpotifyTrackClick(track, spotifyTracks) },
                                onMenuClick = { onSpotifyTrackMenu(track, spotifyTracks) },
                                modifier =
                                    Modifier
                                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                        .yumaPillMorphIn(
                                            key = "spotify_all_track_${track.id}",
                                            seenState = revealSeen,
                                            cascade = true,
                                        ),
                            )
                        }
                    }
                    if (spotifyAlbums.isNotEmpty()) {
                        val albums = spotifyAlbums.distinctBy { it.id }
                        item(key = "spotify_header_albums", contentType = "section_header") {
                            OnlineSearchSectionHeader(
                                summary = SearchSummary(title = stringResource(R.string.filter_albums), items = emptyList()),
                                modifier =
                                    Modifier
                                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                        .yumaPillMorphIn(
                                            key = "spotify_header_albums",
                                            seenState = revealSeen,
                                            cascade = true,
                                        ),
                            )
                        }
                        itemsIndexed(
                            items = albums,
                            key = { _, album -> "spotify_all_album_${album.id}" },
                            contentType = { _, _ -> "spotify_search_album" },
                        ) { index, album ->
                            SpotifySearchAlbumRow(
                                album = album,
                                position = yumaSegmentPosition(index, albums.size),
                                onClick = { navController.navigate("spotify_album/${album.id}") },
                                onMenuClick = { onSpotifyAlbumMenu(album) },
                                modifier =
                                    Modifier
                                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                        .yumaPillMorphIn(
                                            key = "spotify_all_album_${album.id}",
                                            seenState = revealSeen,
                                            cascade = true,
                                        ),
                            )
                        }
                    }
                    if (spotifyArtists.isNotEmpty()) {
                        val artists = spotifyArtists.distinctBy { it.id }
                        item(key = "spotify_header_artists", contentType = "section_header") {
                            OnlineSearchSectionHeader(
                                summary = SearchSummary(title = stringResource(R.string.filter_artists), items = emptyList()),
                                modifier =
                                    Modifier
                                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                        .yumaPillMorphIn(
                                            key = "spotify_header_artists",
                                            seenState = revealSeen,
                                            cascade = true,
                                        ),
                            )
                        }
                        itemsIndexed(
                            items = artists,
                            key = { _, artist -> "spotify_all_artist_${artist.id}" },
                            contentType = { _, _ -> "spotify_search_artist" },
                        ) { index, artist ->
                            SpotifySearchArtistRow(
                                artist = artist,
                                position = yumaSegmentPosition(index, artists.size),
                                onClick = { viewModel.resolveSpotifyArtist(artist.name) },
                                onMenuClick = { onSpotifyArtistMenu(artist) },
                                modifier =
                                    Modifier
                                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                        .yumaPillMorphIn(
                                            key = "spotify_all_artist_${artist.id}",
                                            seenState = revealSeen,
                                            cascade = true,
                                        ),
                            )
                        }
                    }
                    if (spotifyPlaylists.isNotEmpty()) {
                        val playlists = spotifyPlaylists.distinctBy { it.id }
                        item(key = "spotify_header_playlists", contentType = "section_header") {
                            OnlineSearchSectionHeader(
                                summary = SearchSummary(title = stringResource(R.string.filter_playlists), items = emptyList()),
                                modifier =
                                    Modifier
                                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                        .yumaPillMorphIn(
                                            key = "spotify_header_playlists",
                                            seenState = revealSeen,
                                            cascade = true,
                                        ),
                            )
                        }
                        itemsIndexed(
                            items = playlists,
                            key = { _, playlist -> "spotify_all_playlist_${playlist.id}" },
                            contentType = { _, _ -> "spotify_search_playlist" },
                        ) { index, playlist ->
                            SpotifySearchPlaylistRow(
                                playlist = playlist,
                                position = yumaSegmentPosition(index, playlists.size),
                                onClick = { navController.navigate("spotify_playlist/${playlist.id}") },
                                onMenuClick = { onSpotifyPlaylistMenu(playlist) },
                                modifier =
                                    Modifier
                                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                        .yumaPillMorphIn(
                                            key = "spotify_all_playlist_${playlist.id}",
                                            seenState = revealSeen,
                                            cascade = true,
                                        ),
                            )
                        }
                    }

                    spotifyError?.takeIf { !hasAnySpotifyResults }?.let { error ->
                        item(key = "error_spotify_all", contentType = "error") {
                            OnlineSearchErrorBlock(error = error, onRetry = viewModel::retry)
                        }
                    }
                    if (!hasAnySpotifyResults && !isSpotifyLoading && spotifyError == null) {
                        item(key = "empty_spotify_all", contentType = "empty") {
                            OnlineSearchEmptyBlock()
                        }
                    }
                } else {
                    when (searchFilter) {
                        FILTER_SONG -> {
                            val tracks = spotifyTracks.distinctBy { it.id }
                            itemsIndexed(
                                items = tracks,
                                key = { _, track -> "spotify_filtered_track_${track.id}" },
                                contentType = { _, _ -> "spotify_search_track" },
                            ) { index, track ->
                                SpotifySearchTrackRow(
                                    track = track,
                                    isActive = mediaMetadata?.id == track.id,
                                    isPlaying = isPlaying,
                                    position = yumaSegmentPosition(index, tracks.size),
                                    onClick = { onSpotifyTrackClick(track, spotifyTracks) },
                                    onMenuClick = { onSpotifyTrackMenu(track, spotifyTracks) },
                                    modifier =
                                        Modifier
                                            .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                            .yumaPillMorphIn(
                                                key = "spotify_filtered_track_${track.id}",
                                                seenState = revealSeen,
                                                cascade = true,
                                            ),
                                )
                            }
                        }

                        FILTER_ALBUM -> {
                            val albums = spotifyAlbums.distinctBy { it.id }
                            itemsIndexed(
                                items = albums,
                                key = { _, album -> "spotify_filtered_album_${album.id}" },
                                contentType = { _, _ -> "spotify_search_album" },
                            ) { index, album ->
                                SpotifySearchAlbumRow(
                                    album = album,
                                    position = yumaSegmentPosition(index, albums.size),
                                    onClick = { navController.navigate("spotify_album/${album.id}") },
                                    onMenuClick = { onSpotifyAlbumMenu(album) },
                                    modifier =
                                        Modifier
                                            .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                            .yumaPillMorphIn(
                                                key = "spotify_filtered_album_${album.id}",
                                                seenState = revealSeen,
                                                cascade = true,
                                            ),
                                )
                            }
                        }

                        FILTER_ARTIST -> {
                            val artists = spotifyArtists.distinctBy { it.id }
                            itemsIndexed(
                                items = artists,
                                key = { _, artist -> "spotify_filtered_artist_${artist.id}" },
                                contentType = { _, _ -> "spotify_search_artist" },
                            ) { index, artist ->
                                SpotifySearchArtistRow(
                                    artist = artist,
                                    position = yumaSegmentPosition(index, artists.size),
                                    onClick = { viewModel.resolveSpotifyArtist(artist.name) },
                                    onMenuClick = { onSpotifyArtistMenu(artist) },
                                    modifier =
                                        Modifier
                                            .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                            .yumaPillMorphIn(
                                                key = "spotify_filtered_artist_${artist.id}",
                                                seenState = revealSeen,
                                                cascade = true,
                                            ),
                                )
                            }
                        }

                        FILTER_COMMUNITY_PLAYLIST -> {
                            val playlists = spotifyPlaylists.distinctBy { it.id }
                            itemsIndexed(
                                items = playlists,
                                key = { _, playlist -> "spotify_filtered_playlist_${playlist.id}" },
                                contentType = { _, _ -> "spotify_search_playlist" },
                            ) { index, playlist ->
                                SpotifySearchPlaylistRow(
                                    playlist = playlist,
                                    position = yumaSegmentPosition(index, playlists.size),
                                    onClick = { navController.navigate("spotify_playlist/${playlist.id}") },
                                    onMenuClick = { onSpotifyPlaylistMenu(playlist) },
                                    modifier =
                                        Modifier
                                            .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                            .yumaPillMorphIn(
                                                key = "spotify_filtered_playlist_${playlist.id}",
                                                seenState = revealSeen,
                                                cascade = true,
                                            ),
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
                    spotifyError?.takeIf { !hasAnySpotifyResults }?.let { error ->
                        item(key = "error_spotify_filtered", contentType = "error") {
                            OnlineSearchErrorBlock(error = error, onRetry = viewModel::retry)
                        }
                    }
                    if (!hasFilteredSpotifyItems && !isSpotifyLoading && spotifyError == null) {
                        item(key = "empty_spotify_filtered", contentType = "empty") {
                            OnlineSearchEmptyBlock()
                        }
                    }
                }

                if (isSpotifyLoading && !hasAnySpotifyResults && spotifyError == null) {
                    item(key = "initial_loading_spotify", contentType = "loading") {
                        YumaMascotLoadingState(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            size = 120.dp,
                        )
                    }
                }
            } else {
                if (searchFilter == null) {
                    allModeSections.forEachIndexed { index, summary ->
                        val sectionItems = viewModel.sortedItems(summary.items, searchSort)
                        val isTopResults = summary.isTopResults
                        val rowCount =
                            if (isTopResults) {
                                (sectionItems.size - 1).coerceAtLeast(0)
                            } else {
                                sectionItems.size
                            }

                        item(
                            key = "section_header_${summary.title}_$index",
                            contentType = "section_header",
                        ) {
                            OnlineSearchSectionHeader(
                                summary = summary,
                                modifier =
                                    Modifier
                                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                        .yumaPillMorphIn(
                                            key = "section_header_${summary.title}_$index",
                                            seenState = revealSeen,
                                            cascade = true,
                                        ),
                            )
                        }

                        itemsIndexed(
                            items = sectionItems,
                            key = { itemIndex, item -> "${summary.title}/${item.id}/$itemIndex" },
                            contentType = { itemIndex, _ ->
                                if (isTopResults && itemIndex == 0) "top_result_card" else "search_result"
                            },
                        ) { itemIndex, item ->
                            val itemModifier =
                                Modifier
                                    .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                    .yumaPillMorphIn(
                                        key = "${summary.title}/${item.id}/$itemIndex",
                                        seenState = revealSeen,
                                        cascade = true,
                                    )
                            if (isTopResults && itemIndex == 0) {
                                OnlineSearchTopResultCard(
                                    item = item,
                                    navController = navController,
                                    playerConnection = playerConnection,
                                    isPlaying = isPlaying,
                                    mediaMetadata = mediaMetadata,
                                    coroutineScope = coroutineScope,
                                    menuState = menuState,
                                    modifier = itemModifier,
                                )
                            } else {
                                val rowIndex = if (isTopResults) itemIndex - 1 else itemIndex
                                ytItemContent(item, yumaSegmentPosition(rowIndex, rowCount), itemModifier)
                            }
                        }
                    }

                    if (allModeSections.isEmpty() && summaryError != null) {
                        item(key = "error_all", contentType = "error") {
                            OnlineSearchErrorBlock(error = summaryError, onRetry = viewModel::retry)
                        }
                    } else if (allModeSections.isEmpty() && isAllModeLoaded) {
                        item(key = "empty_all", contentType = "empty") {
                            OnlineSearchEmptyBlock()
                        }
                    }
                } else {
                    val filteredItems = viewModel.sortedItems(itemsPage?.items.orEmpty().distinctBy { it.id }, searchSort)
                    itemsIndexed(
                        items = filteredItems,
                        key = { _, item -> "filtered_${item.id}" },
                        contentType = { _, _ -> "search_result" },
                    ) { index, item ->
                        ytItemContent(
                            item,
                            yumaSegmentPosition(index, filteredItems.size),
                            Modifier
                                .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                .yumaPillMorphIn(
                                    key = "filtered_${item.id}",
                                    seenState = revealSeen,
                                    cascade = true,
                                ),
                        )
                    }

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
                    if (itemsPage == null && activeFilterError != null) {
                        item(key = "error_filtered", contentType = "error") {
                            OnlineSearchErrorBlock(error = activeFilterError, onRetry = viewModel::retry)
                        }
                    }
                }

                if ((searchFilter == null && allModeSections.isEmpty() && !isAllModeLoaded && summaryError == null) ||
                    (searchFilter != null && itemsPage == null && activeFilterError == null)
                ) {
                    item(key = "initial_loading", contentType = "loading") {
                        YumaMascotLoadingState(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            size = 120.dp,
                        )
                    }
                }
            }
        }
    }
}
