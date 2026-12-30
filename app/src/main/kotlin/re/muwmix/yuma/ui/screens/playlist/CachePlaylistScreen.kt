/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.screens.playlist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.util.fastSumBy
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.component.glass.rememberGlassState
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AppBarHeight
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.constants.SongSortDescendingKey
import re.muwmix.yuma.constants.SongSortType
import re.muwmix.yuma.constants.SongSortTypeKey
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.ui.component.DraggableScrollbar
import re.muwmix.yuma.ui.component.IconButton
import re.muwmix.yuma.ui.component.ImmersiveArtworkTokens
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.ProvideArtworkSurface
import re.muwmix.yuma.ui.component.YumaTrackRow
import re.muwmix.yuma.ui.component.YumaSortHeader
import re.muwmix.yuma.ui.component.YumaBackButton
import re.muwmix.yuma.ui.component.YumaEmptyState
import re.muwmix.yuma.ui.component.YumaImmersiveArtworkHeader
import re.muwmix.yuma.ui.component.YumaMood
import re.muwmix.yuma.ui.component.YumaPlayActionButton
import re.muwmix.yuma.ui.component.YumaTopBarTitle
import re.muwmix.yuma.ui.component.artworkBackground
import re.muwmix.yuma.ui.component.rememberArtworkBackground
import re.muwmix.yuma.ui.component.rememberArtworkPlayButtonColors
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.SelectionSongMenu
import re.muwmix.yuma.ui.menu.SongMenu
import re.muwmix.yuma.ui.scaffold.HeaderGlassBackdrop
import re.muwmix.yuma.ui.scaffold.rememberHeaderScrollProgress
import re.muwmix.yuma.ui.screens.playlist.MetadataChip
import re.muwmix.yuma.ui.utils.ItemWrapper
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.utils.makeTimeString
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.ui.screens.playlist.CachePlaylistViewModel

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CachePlaylistScreen(
    navController: NavController,
    viewModel: CachePlaylistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val haptics = rememberYumaHaptics()
    val cacheQueueTitle = stringResource(R.string.cache_songs_queue_title)
    val focusManager = LocalFocusManager.current

    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val queueTitle by playerConnection.queueTitle.collectAsState()
    val cachedSongs by viewModel.cachedSongs.collectAsStateWithLifecycle()

    val (sortType, onSortTypeChange) =
        rememberEnumPreference(
            SongSortTypeKey,
            SongSortType.CREATE_DATE,
        )
    val (sortDescending, onSortDescendingChange) = rememberPreference(SongSortDescendingKey, true)
    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)
    val (disableBlur) = rememberPreference(DisableBlurKey, false)

    val isLoading = cachedSongs == null
    val cachedSongList = cachedSongs.orEmpty()

    val wrappedSongs =
        remember(cachedSongs, sortType, sortDescending) {
            val sortedSongs =
                when (sortType) {
                    SongSortType.CREATE_DATE -> {
                        cachedSongList.sortedBy { it.effectiveCachedAtMillis() }
                    }

                    SongSortType.NAME -> {
                        cachedSongList.sortedBy { it.title }
                    }

                    SongSortType.ARTIST -> {
                        cachedSongList.sortedBy { item ->
                            item.artists.joinToString(separator = "") { artist -> artist.name }
                        }
                    }

                    SongSortType.PLAY_TIME -> {
                        cachedSongList.sortedBy { it.song.song.totalPlayTime }
                    }
                }.let { if (sortDescending) it.reversed() else it }

            sortedSongs.map { song -> ItemWrapper(song) }
        }.toMutableStateList()

    var selection by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf(TextFieldValue()) }
    val focusRequester = remember { FocusRequester() }
    val lazyListState = rememberLazyListState()

    val selectedCount by remember(wrappedSongs) {
        derivedStateOf { wrappedSongs.count { it.isSelected } }
    }

    LaunchedEffect(selectedCount) {
        if (selection && selectedCount == 0) {
            selection = false
        }
    }

    LaunchedEffect(isSearching) {
        if (isSearching) {
            focusRequester.requestFocus()
        }
    }

    if (isSearching) {
        BackHandler {
            isSearching = false
            query = TextFieldValue()
        }
    } else if (selection) {
        BackHandler {
            selection = false
        }
    }

    val filteredSongs =
        remember(wrappedSongs, query) {
            if (query.text.isEmpty()) {
                wrappedSongs
            } else {
                wrappedSongs.filter { wrapper ->
                    val song = wrapper.item
                    song.title.contains(query.text, true) ||
                        song.artists.any { it.name.contains(query.text, true) }
                }
            }
        }

    val headerItems = if (filteredSongs.isNotEmpty() && !isSearching) 2 else 0
    val hasHeader = headerItems > 0
    val firstSongThumbnail = filteredSongs.firstOrNull()?.item?.thumbnailUrl
    val hasArtworkBackdrop = hasHeader && !firstSongThumbnail.isNullOrBlank()
    val glassState = rememberGlassState()
    val systemBarsTopPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val showTopBarTitle by remember {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex > 0
        }
    }
    val headerProgress = rememberHeaderScrollProgress(
        lazyListState = lazyListState,
        hasCollapsibleHeader = hasArtworkBackdrop,
        collapseDistance = ImmersiveArtworkTokens.BackdropHeight,
        standardThreshold = 48.dp,
    )
    val playerAwareInsets = LocalPlayerAwareWindowInsets.current
    val imeInsets = WindowInsets.ime
    val contentInsets = if (hasArtworkBackdrop) {
        playerAwareInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    } else {
        playerAwareInsets
    }
    val contentPadding = contentInsets.union(imeInsets).asPaddingValues()

    val artworkBackground = rememberArtworkBackground(firstSongThumbnail)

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
                modifier = Modifier.fillMaxSize().glassRoot(glassState),
            ) {
            if (!isLoading && filteredSongs.isEmpty() && !isSearching) {
                item(key = "empty") {
                    YumaEmptyState(
                        title = stringResource(R.string.playlist_is_empty),
                        mood = YumaMood.Oops,
                        useAnimatedMascot = true,
                    )
                }
            }

            if (!isLoading && filteredSongs.isEmpty() && isSearching) {
                item(key = "empty_search") {
                    YumaEmptyState(
                        title = stringResource(R.string.no_results_found),
                        mood = YumaMood.Search,
                        useAnimatedMascot = true,
                    )
                }
            } else {
                if (filteredSongs.isNotEmpty() && !isSearching) {
                    item(key = "header") {
                        val totalDuration = remember(filteredSongs) { filteredSongs.fastSumBy { it.item.duration } }
                        val cacheTitle = stringResource(R.string.cached_playlist)
                        val isCurrentPlaylist =
                            mediaMetadata?.id != null &&
                                queueTitle != null &&
                                (queueTitle == cacheTitle || queueTitle == cacheQueueTitle)
                        CachePlaylistHeroSection(
                            thumbnailUrl = filteredSongs.firstOrNull()?.item?.thumbnailUrl,
                            songsCount = filteredSongs.size,
                            totalDuration = totalDuration,
                            hasSongs = filteredSongs.isNotEmpty(),
                            isCollectionPlaying = isCurrentPlaylist && isPlaying,
                            systemBarsTopPadding = systemBarsTopPadding,
                            headerProgress = headerProgress,
                            disableBlur = disableBlur,
                            onPlay = {
                                if (isCurrentPlaylist) {
                                    playerConnection.player.togglePlayPause()
                                } else {
                                    playerConnection.playQueue(
                                        ListQueue(
                                            title = cacheTitle,
                                            items = filteredSongs.map { it.item.toMediaItem() },
                                        ),
                                    )
                                }
                            },
                            onShuffle = {
                                playerConnection.playQueue(
                                    ListQueue(
                                        title = cacheTitle,
                                        items = filteredSongs.shuffled().map { it.item.toMediaItem() },
                                    ),
                                )
                            },
                            onAddToQueue = {
                                playerConnection.addToQueue(
                                    items = filteredSongs.map { it.item.toMediaItem() },
                                )
                            },
                        )
                    }
                }

                if (filteredSongs.isNotEmpty()) {
                    // Sort Header
                    item(key = "sortHeader") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 16.dp),
                        ) {
                            YumaSortHeader(
                                sortType = sortType,
                                sortDescending = sortDescending,
                                onSortTypeChange = onSortTypeChange,
                                onSortDescendingChange = onSortDescendingChange,
                                sortTypeText = { sortType ->
                                    when (sortType) {
                                        SongSortType.CREATE_DATE -> R.string.sort_by_create_date
                                        SongSortType.NAME -> R.string.sort_by_name
                                        SongSortType.ARTIST -> R.string.sort_by_artist
                                        SongSortType.PLAY_TIME -> R.string.sort_by_play_time
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Song items
                itemsIndexed(filteredSongs, key = { index, song -> "${song.item.id}_$index" }) { index, songWrapper ->
                    val cachedSong = songWrapper.item
                    val partiallyLabel = stringResource(R.string.partially_cached)
                    val cacheStatusText =
                        if (cachedSong.isFullyCached) {
                            "${cachedSong.source} • ${cachedSong.formattedSize}"
                        } else {
                            "${cachedSong.source} • $partiallyLabel • ${cachedSong.formattedSize}"
                        }
                    YumaTrackRow(
                        song = cachedSong.song,
                        onClick = {
                            if (!selection) {
                                if (cachedSong.id == mediaMetadata?.id) {
                                    playerConnection.player.togglePlayPause()
                                } else {
                                    playerConnection.playQueue(
                                        ListQueue(
                                            title = cacheQueueTitle,
                                            items = filteredSongs.map { it.item.toMediaItem() },
                                            startIndex = index,
                                        ),
                                    )
                                }
                            } else {
                                songWrapper.isSelected = !songWrapper.isSelected
                            }
                        },
                        onLongClick = {
                            haptics.longPress()
                            if (!selection) {
                                selection = true
                                wrappedSongs.forEach { it.isSelected = false }
                                songWrapper.isSelected = true
                            }
                        },
                        onMenuClick = {
                            menuState.show {
                                SongMenu(
                                    originalSong = cachedSong.song,
                                    navController = navController,
                                    onDismiss = menuState::dismiss,
                                    isFromCache = true,
                                )
                            }
                        },
                        isActive = cachedSong.id == mediaMetadata?.id,
                        isPlaying = isPlaying,
                        isSelected = songWrapper.isSelected && selection,
                        showInLibraryIcon = true,
                        isDownloaded = cachedSong.isFullyCached,
                        viewCountText = cacheStatusText,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .animateItem(),
                    )
                }
            }
        }

            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingIndicator()
                }
            }

            DraggableScrollbar(
                modifier =
                    Modifier
                        .padding(
                            LocalPlayerAwareWindowInsets.current
                                .union(WindowInsets.ime)
                                .asPaddingValues(),
                        ).align(Alignment.CenterEnd),
                scrollState = lazyListState,
                headerItems = headerItems,
            )

            HeaderGlassBackdrop(
                progress = headerProgress,
                hasCollapsibleHeader = hasArtworkBackdrop,
                glassState = glassState,
                alwaysShowFallback = true,
                modifier = Modifier.align(Alignment.TopCenter),
            )

            TopAppBar(
                modifier = Modifier.align(Alignment.TopCenter),
                scrollBehavior = null,
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                title = {
                    when {
                        selection -> {
                            val count = wrappedSongs.count { it.isSelected }
                            Text(
                                text = pluralStringResource(R.plurals.n_song, count, count),
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = LocalAccentFontFamily.current,
                            )
                        }

                        isSearching -> {
                            TextField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.search),
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleLarge,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                colors =
                                    TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        disabledIndicatorColor = Color.Transparent,
                                    ),
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester),
                            )
                        }

                        else -> {
                            YumaTopBarTitle(
                                visible = showTopBarTitle,
                                text = stringResource(R.string.cached_playlist),
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (selection) {
                        IconButton(
                            onClick = { selection = false },
                            onLongClick = {},
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = null,
                            )
                        }
                    } else {
                        YumaBackButton(
                            onClick = {
                                if (isSearching) {
                                    isSearching = false
                                    query = TextFieldValue()
                                    focusManager.clearFocus()
                                } else {
                                    navController.navigateUp()
                                }
                            },
                            onLongClick = {
                                if (!isSearching) {
                                    navController.backToMain()
                                }
                            },
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                },
                actions = {
                    if (selection) {
                        val count = wrappedSongs.count { it.isSelected }
                        androidx.compose.material3.IconButton(onClick = {
                            wrappedSongs.filter { it.isSelected }.forEach {
                                viewModel.removeSongFromCache(it.item.id)
                            }
                            selection = false
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.delete),
                                contentDescription = stringResource(R.string.remove_from_cache),
                            )
                        }

                        androidx.compose.material3.IconButton(onClick = {
                            if (count == wrappedSongs.size) {
                                wrappedSongs.forEach { it.isSelected = false }
                                selection = false
                            } else {
                                wrappedSongs.forEach { it.isSelected = true }
                            }
                        }) {
                            Icon(
                                painter =
                                    painterResource(
                                        if (count == wrappedSongs.size) R.drawable.deselect else R.drawable.select_all,
                                    ),
                                contentDescription = null,
                            )
                        }

                        androidx.compose.material3.IconButton(onClick = {
                            menuState.show {
                                SelectionSongMenu(
                                    songSelection = wrappedSongs.filter { it.isSelected }.map { it.item.song },
                                    onDismiss = menuState::dismiss,
                                    clearAction = { selection = false },
                                    isFromCache = true,
                                    onRemoveFromCache = { songs ->
                                        songs.forEach { viewModel.removeSongFromCache(it.id) }
                                    },
                                )
                            }
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.more_vert),
                                contentDescription = null,
                            )
                        }
                    } else if (isSearching) {
                        if (query.text.isNotEmpty()) {
                            androidx.compose.material3.IconButton(onClick = { query = TextFieldValue() }) {
                                Icon(
                                    painter = painterResource(R.drawable.close),
                                    contentDescription = null,
                                )
                            }
                        }
                    } else {
                        androidx.compose.material3.IconButton(onClick = { isSearching = true }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = null,
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun CachePlaylistHeroSection(
    thumbnailUrl: String?,
    songsCount: Int,
    totalDuration: Int,
    hasSongs: Boolean,
    isCollectionPlaying: Boolean = false,
    systemBarsTopPadding: Dp,
    headerProgress: () -> Float,
    disableBlur: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasArtwork = !thumbnailUrl.isNullOrBlank()
    val tokens = LocalYumaDesignTokens.current
    val coverShape = rememberYumaCardShape(tokens, radiusOverrideDp = 16f)
    val actionButtonShape = rememberYumaCardShape(tokens, radiusOverrideDp = 24f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (hasArtwork) {
                    Modifier.heightIn(min = ImmersiveArtworkTokens.HeaderMinHeight)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (hasArtwork) {
            YumaImmersiveArtworkHeader(
                thumbnailUrl = thumbnailUrl,
                progress = headerProgress,
                disableBlur = disableBlur,
                modifier = Modifier.matchParentSize(),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = if (hasArtwork) systemBarsTopPadding + AppBarHeight else 16.dp,
                    bottom = 16.dp,
                ),
            verticalArrangement = Arrangement.Bottom,
        ) {
            if (!hasArtwork) {
                Surface(
                    modifier = Modifier
                        .size(120.dp)
                        .padding(bottom = 16.dp)
                        .yumaCoverBorder(shape = coverShape, tokens = tokens),
                    shape = coverShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.queue_music),
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.cached_playlist),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetadataChip(
                    icon = R.drawable.music_note,
                    text =
                        pluralStringResource(
                            R.plurals.n_song,
                            songsCount,
                            songsCount,
                        ),
                    useRollingAccent = true,
                    modifier = Modifier.weight(1f, fill = false),
                )

                if (totalDuration > 0) {
                    val context = LocalContext.current
                    MetadataChip(
                        icon = R.drawable.timer,
                        text = makeTimeString(totalDuration * 1000L, context),
                        useRollingAccent = true,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            val shuffleLabel = stringResource(R.string.shuffle)
            val queueLabel = stringResource(R.string.add_to_queue)
            val yumaColors = LocalYumaColors.current
            val (playBg, playFg) = rememberArtworkPlayButtonColors(enabled = hasSongs)

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YumaPlayActionButton(
                    onClick = onPlay,
                    containerColor = playBg,
                    contentColor = playFg,
                    isPlaying = isCollectionPlaying,
                    enabled = hasSongs,
                    modifier = Modifier.weight(1f),
                )

                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .yumaClickable(
                                pressedScale = SettingsAnimations.PressScale,
                                enabled = hasSongs,
                                onClick = onShuffle,
                            )
                            .yumaHardShadow(
                                shape = actionButtonShape,
                                enabled = tokens.hardShadowEnabled,
                                offsetX = 2.dp,
                                offsetY = 2.dp,
                            )
                            .yumaGlassCard(
                                shape = actionButtonShape,
                                backgroundColor = yumaColors.artworkGlassBackground,
                                borderColor = yumaColors.artworkGlassBorder,
                            )
                            .clip(actionButtonShape)
                            .semantics(mergeDescendants = true) {
                                contentDescription = shuffleLabel
                                role = Role.Button
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.shuffle),
                        contentDescription = null,
                        tint =
                            if (hasSongs) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            },
                        modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .yumaClickable(
                                pressedScale = SettingsAnimations.PressScale,
                                enabled = hasSongs,
                                onClick = onAddToQueue,
                            )
                            .yumaHardShadow(
                                shape = actionButtonShape,
                                enabled = tokens.hardShadowEnabled,
                                offsetX = 2.dp,
                                offsetY = 2.dp,
                            )
                            .yumaGlassCard(
                                shape = actionButtonShape,
                                backgroundColor = yumaColors.artworkGlassBackground,
                                borderColor = yumaColors.artworkGlassBorder,
                            )
                            .clip(actionButtonShape)
                            .semantics(mergeDescendants = true) {
                                contentDescription = queueLabel
                                role = Role.Button
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.queue_music),
                        contentDescription = null,
                        tint =
                            if (hasSongs) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                            },
                        modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
