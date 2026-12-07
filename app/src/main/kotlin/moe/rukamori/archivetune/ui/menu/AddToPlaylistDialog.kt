/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.menu

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.InnerTubeCookieKey
import moe.rukamori.archivetune.constants.ThumbnailCornerRadius
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.Playlist
import moe.rukamori.archivetune.innertube.utils.hasYouTubeLoginCookie
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyMapper
import moe.rukamori.archivetune.spotify.auth.SpotifyAuthManager
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.ui.component.CreatePlaylistSheetContent
import moe.rukamori.archivetune.ui.component.PlaylistCreateTarget
import moe.rukamori.archivetune.ui.component.YumaChip
import moe.rukamori.archivetune.ui.component.YumaPopupSheet
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.menu.addtoplaylist.AddToPlaylistDuplicateDialog
import moe.rukamori.archivetune.ui.menu.addtoplaylist.AddToPlaylistSortOption
import moe.rukamori.archivetune.ui.menu.addtoplaylist.addSongsToPlaylistSafely
import moe.rukamori.archivetune.ui.menu.addtoplaylist.executeAddToPlaylists
import moe.rukamori.archivetune.ui.menu.addtoplaylist.playlistsForAddToPlaylist
import moe.rukamori.archivetune.ui.menu.addtoplaylist.visiblePlaylistsForAddToPlaylist
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.ui.theme.yumaSegmentPosition
import moe.rukamori.archivetune.ui.utils.resize
import moe.rukamori.archivetune.utils.LikeSourceResolver
import moe.rukamori.archivetune.utils.rememberPreference
import timber.log.Timber

private enum class AddToPlaylistStep {
    LIST,
    CREATE_PLAYLIST,
}

private sealed interface AddToPlaylistTarget {
    val selectionKey: String
    val name: String
    val thumbnailUrl: String?
    val count: Int?
    val isSpotifyCount: Boolean
    val badgeRes: Int

    data class LocalOrYouTube(val playlist: Playlist) : AddToPlaylistTarget {
        override val selectionKey: String = LOCAL_PREFIX + playlist.id
        override val name: String = playlist.playlist.name
        override val thumbnailUrl: String? = playlist.thumbnails.firstOrNull() ?: playlist.playlist.thumbnailUrl
        override val count: Int = playlist.songCount
        override val isSpotifyCount: Boolean = false
        override val badgeRes: Int =
            if (playlist.playlist.browseId != null) {
                R.string.playlist_target_youtube
            } else {
                R.string.playlist_target_local
            }
    }

    data class Spotify(val playlist: SpotifyPlaylist) : AddToPlaylistTarget {
        override val selectionKey: String = SPOTIFY_PREFIX + playlist.id
        override val name: String = playlist.name
        override val thumbnailUrl: String? = SpotifyMapper.getPlaylistThumbnail(playlist)?.resize(200, 200)
        override val count: Int? = playlist.tracks?.total
        override val isSpotifyCount: Boolean = true
        override val badgeRes: Int = R.string.playlist_target_spotify
    }

    companion object {
        const val LOCAL_PREFIX = "local:"
        const val SPOTIFY_PREFIX = "spotify:"
    }
}

private suspend fun <T> spotifyResultRetry(
    context: Context,
    block: suspend () -> Result<T>,
): Result<T> {
    val first = block()
    val error = first.exceptionOrNull()
    if ((error as? Spotify.SpotifyException)?.statusCode != 401) return first
    val refreshed = SpotifyAuthManager.get(context).refreshAccessToken()
    return if (refreshed.isSuccess) block() else first
}

private suspend fun resolveSpotifyTrackIds(
    songIds: List<String>,
    database: MusicDatabase,
): List<String> {
    if (songIds.isEmpty()) return emptyList()
    val resolved = LinkedHashMap<String, String>(songIds.size)
    val unresolved = mutableListOf<String>()

    songIds.forEach { songId ->
        val clean = LikeSourceResolver.extractCleanSpotifyId(songId)
        if (!clean.isNullOrBlank()) {
            resolved[songId] = clean
        } else {
            unresolved += songId
        }
    }

    if (unresolved.isNotEmpty()) {
        val dbMatches =
            runCatching { database.getSpotifyMatchesByYouTubeIds(unresolved) }
                .getOrDefault(emptyList())
                .associateBy { it.youtubeId }

        unresolved.forEach { songId ->
            val matched = dbMatches[songId]?.spotifyId
            if (!matched.isNullOrBlank()) {
                resolved[songId] = matched
            } else {
                val dbSong = runCatching { database.getSongById(songId) }.getOrNull()
                if (dbSong != null) {
                    val artistsText = dbSong.artists.joinToString(" ") { it.name }.trim()
                    val query = "${dbSong.song.title} $artistsText".trim()
                    if (query.isNotBlank()) {
                        val foundId =
                            Spotify
                                .search(query, types = listOf("track"), limit = 1)
                                .getOrNull()
                                ?.tracks
                                ?.items
                                ?.firstOrNull()
                                ?.id
                        if (!foundId.isNullOrBlank()) {
                            resolved[songId] = foundId
                        }
                    }
                }
            }
        }
    }

    return songIds.mapNotNull { resolved[it] }.distinct()
}

@Composable
fun AddToPlaylistDialog(
    isVisible: Boolean,
    allowSyncing: Boolean = true,
    initialTextFieldValue: String? = null,
    onGetSong: suspend () -> List<String>,
    spotifyTrackIdsOverride: List<String>? = null,
    onDismiss: () -> Unit,
    onAddComplete: ((songCount: Int, playlistNames: List<String>) -> Unit)? = null,
) {
    if (!isVisible) return

    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.setDimAmount(0f)
        }

        YumaPopupSheet(
            visible = true,
            onDismiss = onDismiss,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            UnifiedAddToPlaylistSheetContent(
                showBackButton = false,
                onBack = null,
                allowSyncing = allowSyncing,
                initialTextFieldValue = initialTextFieldValue,
                onGetSong = onGetSong,
                spotifyTrackIdsOverride = spotifyTrackIdsOverride,
                onDismiss = onDismiss,
                onAddComplete = onAddComplete,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UnifiedAddToPlaylistSheetContent(
    showBackButton: Boolean = false,
    onBack: (() -> Unit)? = null,
    allowSyncing: Boolean = true,
    initialTextFieldValue: String? = null,
    onGetSong: suspend () -> List<String>,
    spotifyTrackIdsOverride: List<String>? = null,
    onDismiss: () -> Unit,
    onAddComplete: ((songCount: Int, playlistNames: List<String>) -> Unit)? = null,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    val allLocalPlaylists by database.playlistsByCreateDateAsc().collectAsStateWithLifecycle(initialValue = emptyList())
    val playlistPlayCounts by database.playlistPlayCounts().collectAsStateWithLifecycle(initialValue = emptyList())
    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(innerTubeCookie) { hasYouTubeLoginCookie(innerTubeCookie) }
    val isSpotifyAuthenticated = remember { Spotify.isAuthenticated() }

    var step by remember { mutableStateOf(AddToPlaylistStep.LIST) }
    var sortOption by rememberSaveable { mutableStateOf(AddToPlaylistSortOption.RECENTLY_CREATED) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showSearchField by rememberSaveable { mutableStateOf(false) }

    var spotifyPlaylists by remember { mutableStateOf<List<SpotifyPlaylist>?>(if (isSpotifyAuthenticated) null else emptyList()) }
    var spotifyRefreshKey by remember { mutableIntStateOf(0) }

    val availableLocalPlaylists = remember(allLocalPlaylists) { playlistsForAddToPlaylist(allLocalPlaylists) }
    val onlineSpotifyIds =
        remember(spotifyPlaylists) {
            spotifyPlaylists.orEmpty().mapTo(HashSet()) { it.id }
        }
    val dedupedLocalPlaylists =
        remember(availableLocalPlaylists, onlineSpotifyIds) {
            if (onlineSpotifyIds.isEmpty()) {
                availableLocalPlaylists
            } else {
                availableLocalPlaylists.filter { it.playlist.spotifyId !in onlineSpotifyIds }
            }
        }

    val sortedLocalPlaylists =
        remember(dedupedLocalPlaylists, sortOption, searchQuery, playlistPlayCounts) {
            visiblePlaylistsForAddToPlaylist(
                playlists = dedupedLocalPlaylists,
                sortOption = sortOption,
                query = searchQuery,
                playlistPlayCounts = playlistPlayCounts.associate { it.playlistId to it.playCount },
            )
        }
    val filteredSpotifyPlaylists =
        remember(spotifyPlaylists, searchQuery) {
            val base = spotifyPlaylists.orEmpty()
            if (searchQuery.isBlank()) {
                base
            } else {
                base.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
            }
        }
    val displayedTargets =
        remember(sortedLocalPlaylists, filteredSpotifyPlaylists) {
            sortedLocalPlaylists.map { AddToPlaylistTarget.LocalOrYouTube(it) } +
                filteredSpotifyPlaylists.map { AddToPlaylistTarget.Spotify(it) }
        }

    var showDuplicateDialog by remember { mutableStateOf(false) }
    var playlistsWithDuplicates by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var duplicateSongsMap by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var songIds by remember { mutableStateOf<List<String>?>(null) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isAddingToPlaylist by remember { mutableStateOf(false) }

    LaunchedEffect(isSpotifyAuthenticated, spotifyRefreshKey) {
        if (!isSpotifyAuthenticated) {
            spotifyPlaylists = emptyList()
            return@LaunchedEffect
        }
        val loaded =
            withContext(Dispatchers.IO) {
                val all =
                    spotifyResultRetry(context) {
                        Spotify.myPlaylists(limit = 50)
                    }.getOrNull()?.items.orEmpty()
                val username = Spotify.username
                all.filter { sp ->
                    !sp.id.startsWith("37i9dQZF1") &&
                        !sp.id.startsWith("37i9dQZEVX") &&
                        (sp.collaborative || username.isNullOrBlank() || sp.owner?.id == null || sp.owner?.id == username)
                }
            }
        spotifyPlaylists = loaded
    }

    BackHandler(enabled = step == AddToPlaylistStep.CREATE_PLAYLIST) {
        step = AddToPlaylistStep.LIST
    }

    AnimatedContent(
        targetState = step,
        modifier =
            Modifier
                .fillMaxWidth()
                .animateContentSize(),
        transitionSpec = {
            val isForward = targetState.ordinal > initialState.ordinal
            if (isForward) {
                (slideInHorizontally { it } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 3 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { it } + fadeOut())
            }
        },
        label = "addToPlaylistStep",
    ) { currentStep ->
        when (currentStep) {
            AddToPlaylistStep.LIST -> {
                val yumaColors = LocalYumaColors.current
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (showBackButton && onBack != null) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_arrow_right),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.graphicsLayer(scaleX = -1f),
                                )
                            }
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.playlist_add),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = stringResource(R.string.add_to_playlist),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                showSearchField = !showSearchField
                                if (!showSearchField) searchQuery = ""
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(if (showSearchField) R.drawable.close else R.drawable.search),
                                contentDescription = stringResource(R.string.search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { step = AddToPlaylistStep.CREATE_PLAYLIST },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.add),
                                contentDescription = stringResource(R.string.create_playlist),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                                AnimatedVisibility(visible = showSearchField) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text(text = stringResource(R.string.search)) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        colors =
                                            OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                                unfocusedBorderColor = yumaColors.glassBorder,
                                                focusedContainerColor = yumaColors.glassBackground,
                                                unfocusedContainerColor = yumaColors.glassBackground,
                                            ),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    YumaChip(
                                        label = stringResource(R.string.sort_by_last_updated),
                                        selected = sortOption == AddToPlaylistSortOption.RECENTLY_MODIFIED,
                                        onClick = { sortOption = AddToPlaylistSortOption.RECENTLY_MODIFIED },
                                    )
                                    YumaChip(
                                        label = stringResource(R.string.sort_by_create_date),
                                        selected = sortOption == AddToPlaylistSortOption.RECENTLY_CREATED,
                                        onClick = { sortOption = AddToPlaylistSortOption.RECENTLY_CREATED },
                                    )
                                    YumaChip(
                                        label = stringResource(R.string.sort_by_most_played),
                                        selected = sortOption == AddToPlaylistSortOption.MOST_PLAYED,
                                        onClick = { sortOption = AddToPlaylistSortOption.MOST_PLAYED },
                                    )
                                }

                                val isLoadingSpotify = isSpotifyAuthenticated && spotifyPlaylists == null && dedupedLocalPlaylists.isEmpty()
                                when {
                                    isLoadingSpotify -> {
                                        Box(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(160.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularWavyProgressIndicator()
                                        }
                                    }
                                    displayedTargets.isEmpty() -> {
                                        Text(
                                            text =
                                                stringResource(
                                                    if (searchQuery.isNotBlank()) {
                                                        R.string.no_matching_playlists
                                                    } else {
                                                        R.string.no_playlists_yet
                                                    },
                                                ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 16.dp),
                                        )
                                    }
                                    else -> {
                                        LazyColumn(
                                            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(max = 360.dp),
                                        ) {
                                            itemsIndexed(
                                                items = displayedTargets,
                                                key = { _, target -> target.selectionKey },
                                            ) { index, target ->
                                                val isSelected = target.selectionKey in selectedKeys
                                                val rowShape =
                                                    remember(index, displayedTargets.size) {
                                                        val large = SettingsDimensions.SegmentedCornerLarge
                                                        val small = SettingsDimensions.SegmentedCornerSmall
                                                        when {
                                                            displayedTargets.size <= 1 -> RoundedCornerShape(large)
                                                            index == 0 ->
                                                                RoundedCornerShape(
                                                                    topStart = large,
                                                                    topEnd = large,
                                                                    bottomEnd = small,
                                                                    bottomStart = small,
                                                                )
                                                            index == displayedTargets.size - 1 ->
                                                                RoundedCornerShape(
                                                                    topStart = small,
                                                                    topEnd = small,
                                                                    bottomEnd = large,
                                                                    bottomStart = large,
                                                                )
                                                            else -> RoundedCornerShape(small)
                                                        }
                                                    }
                                                val position =
                                                    remember(index, displayedTargets.size) {
                                                        yumaSegmentPosition(index, displayedTargets.size)
                                                    }
                                                val coverShape = RoundedCornerShape(ThumbnailCornerRadius)

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    modifier =
                                                        Modifier
                                                            .fillMaxWidth()
                                                            .yumaClickable(enabled = !isAddingToPlaylist) {
                                                                selectedKeys =
                                                                    if (isSelected) {
                                                                        selectedKeys - target.selectionKey
                                                                    } else {
                                                                        selectedKeys + target.selectionKey
                                                                    }
                                                            }
                                                            .yumaGlassCard(
                                                                shape = rowShape,
                                                                backgroundColor =
                                                                    if (isSelected) {
                                                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                                                    } else {
                                                                        yumaColors.glassBackground
                                                                    },
                                                                borderColor =
                                                                    if (isSelected) {
                                                                        MaterialTheme.colorScheme.primary
                                                                    } else {
                                                                        yumaColors.glassBorder
                                                                    },
                                                                strokeWidth = SettingsDimensions.GlassBorderThickness,
                                                                position = position,
                                                            )
                                                            .clip(rowShape)
                                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                                ) {
                                                    AsyncImage(
                                                        model = target.thumbnailUrl,
                                                        contentDescription = null,
                                                        placeholder = painterResource(R.drawable.queue_music),
                                                        error = painterResource(R.drawable.queue_music),
                                                        contentScale = ContentScale.Crop,
                                                        modifier =
                                                            Modifier
                                                                .size(48.dp)
                                                                .clip(coverShape),
                                                    )
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Text(
                                                            text = target.name,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        ) {
                                                            target.count?.let { count ->
                                                                Text(
                                                                    text =
                                                                        if (target.isSpotifyCount) {
                                                                            pluralStringResource(R.plurals.n_track, count, count)
                                                                        } else {
                                                                            pluralStringResource(R.plurals.n_song, count, count)
                                                                        },
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )
                                                            }
                                                            Surface(
                                                                shape = CircleShape,
                                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                            ) {
                                                                Text(
                                                                    text = stringResource(target.badgeRes),
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier =
                                                            Modifier
                                                                .size(24.dp)
                                                                .clip(CircleShape)
                                                                .then(
                                                                    if (isSelected) {
                                                                        Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                                                                    } else {
                                                                        Modifier.border(
                                                                            width = 1.5.dp,
                                                                            color = yumaColors.glassBorder,
                                                                            shape = CircleShape,
                                                                        )
                                                                    },
                                                                ),
                                                    ) {
                                                        if (isSelected) {
                                                            Icon(
                                                                painter = painterResource(R.drawable.check),
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                                modifier = Modifier.size(16.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .height(46.dp)
                                                .yumaClickable(enabled = !isAddingToPlaylist, onClick = onDismiss)
                                                .yumaGlassCard(
                                                    shape = CircleShape,
                                                    backgroundColor = yumaColors.glassBackground,
                                                    borderColor = yumaColors.glassBorder,
                                                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                                                )
                                                .clip(CircleShape),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.cancel),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }

                                    val canSubmit = selectedKeys.isNotEmpty() && !isAddingToPlaylist
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .height(46.dp)
                                                .yumaClickable(enabled = canSubmit) {
                                                    val selectionSnapshot = selectedKeys.toSet()
                                                    val selectedLocalIds =
                                                        selectionSnapshot
                                                            .filter { it.startsWith(AddToPlaylistTarget.LOCAL_PREFIX) }
                                                            .mapTo(linkedSetOf()) { it.removePrefix(AddToPlaylistTarget.LOCAL_PREFIX) }
                                                    val selectedSpotifyIds =
                                                        selectionSnapshot
                                                            .filter { it.startsWith(AddToPlaylistTarget.SPOTIFY_PREFIX) }
                                                            .mapTo(linkedSetOf()) { it.removePrefix(AddToPlaylistTarget.SPOTIFY_PREFIX) }
                                                    val overrideSpotifyIds =
                                                        spotifyTrackIdsOverride
                                                            ?.filter { it.isNotBlank() }
                                                            ?.distinct()
                                                            .orEmpty()

                                                    isAddingToPlaylist = true
                                                    coroutineScope.launch {
                                                        val resolvedSongIds =
                                                            if (selectedLocalIds.isNotEmpty() || overrideSpotifyIds.isEmpty()) {
                                                                withContext(Dispatchers.IO) {
                                                                    songIds ?: onGetSong()
                                                                }
                                                            } else {
                                                                emptyList()
                                                            }
                                                        if (resolvedSongIds.isEmpty() && !(selectedSpotifyIds.isNotEmpty() && overrideSpotifyIds.isNotEmpty())) {
                                                            isAddingToPlaylist = false
                                                            onDismiss()
                                                            return@launch
                                                        }

                                                        val localResult =
                                                            if (selectedLocalIds.isNotEmpty()) {
                                                                withContext(Dispatchers.IO) {
                                                                    executeAddToPlaylists(
                                                                        database = database,
                                                                        availablePlaylists = dedupedLocalPlaylists,
                                                                        selectedPlaylistIdsSnapshot = selectedLocalIds,
                                                                        cachedSongIds = resolvedSongIds,
                                                                        isLoggedIn = isLoggedIn,
                                                                        onGetSong = onGetSong,
                                                                    )
                                                                }
                                                            } else {
                                                                null
                                                            }

                                                        val addedSpotifyNames = mutableListOf<String>()
                                                        if (selectedSpotifyIds.isNotEmpty()) {
                                                            val spotifyNameById =
                                                                spotifyPlaylists
                                                                    .orEmpty()
                                                                    .associate { it.id to it.name }
                                                            withContext(Dispatchers.IO) {
                                                                val spotifyTrackIds =
                                                                    overrideSpotifyIds.ifEmpty {
                                                                        resolveSpotifyTrackIds(resolvedSongIds, database)
                                                                    }
                                                                if (spotifyTrackIds.isEmpty()) {
                                                                    Timber.tag("SpotifySync").w(
                                                                        "add_to_playlist outcome=skipped reason=no_spotify_track_ids count=%d",
                                                                        resolvedSongIds.size,
                                                                    )
                                                                } else {
                                                                    selectedSpotifyIds.forEach { spId ->
                                                                        val res =
                                                                            spotifyResultRetry(context) {
                                                                                Spotify.addTracksToPlaylist(spId, spotifyTrackIds)
                                                                            }
                                                                        Timber.tag("SpotifySync").i(
                                                                            "add_to_playlist playlistId=%s tracks=%d outcome=%s",
                                                                            spId,
                                                                            spotifyTrackIds.size,
                                                                            if (res.isSuccess) "success" else "failed",
                                                                        )
                                                                        if (res.isSuccess) {
                                                                            addedSpotifyNames += spotifyNameById[spId] ?: spId
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }

                                                        isAddingToPlaylist = false
                                                        songIds = resolvedSongIds
                                                        val allAddedNames =
                                                            localResult?.addedPlaylistNames.orEmpty() + addedSpotifyNames
                                                        val addedCount =
                                                            if (resolvedSongIds.isNotEmpty()) {
                                                                resolvedSongIds.size
                                                            } else {
                                                                overrideSpotifyIds.size
                                                            }
                                                        if (allAddedNames.isNotEmpty()) {
                                                            onAddComplete?.invoke(addedCount, allAddedNames)
                                                        }
                                                        if (localResult?.withDuplicates?.isNotEmpty() == true) {
                                                            playlistsWithDuplicates = localResult.withDuplicates
                                                            duplicateSongsMap = localResult.duplicatesMap
                                                            showDuplicateDialog = true
                                                        } else {
                                                            onDismiss()
                                                        }
                                                    }
                                                }
                                                .yumaGlassCard(
                                                    shape = CircleShape,
                                                    backgroundColor =
                                                        if (canSubmit) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            yumaColors.glassBackground
                                                        },
                                                    borderColor =
                                                        if (canSubmit) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            yumaColors.glassBorder
                                                        },
                                                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                                                )
                                                .clip(CircleShape),
                                    ) {
                                        Text(
                                            text =
                                                if (selectedKeys.isNotEmpty()) {
                                                    stringResource(R.string.add_count, selectedKeys.size)
                                                } else {
                                                    stringResource(R.string.add)
                                                },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color =
                                                if (canSubmit) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                },
                                        )
                                    }
                                }
                            }
                        }

                        AddToPlaylistStep.CREATE_PLAYLIST -> {
                            CreatePlaylistSheetContent(
                                initialName = initialTextFieldValue.orEmpty(),
                                allowSyncing = allowSyncing,
                                showHeaderBack = true,
                                onBack = { step = AddToPlaylistStep.LIST },
                                onCancel = { step = AddToPlaylistStep.LIST },
                                onCreated = { target, createdId ->
                                    if (target == PlaylistCreateTarget.SPOTIFY) {
                                        spotifyRefreshKey++
                                    }
                                    if (!createdId.isNullOrBlank()) {
                                        val prefix =
                                            if (target == PlaylistCreateTarget.SPOTIFY) {
                                                AddToPlaylistTarget.SPOTIFY_PREFIX
                                            } else {
                                                AddToPlaylistTarget.LOCAL_PREFIX
                                            }
                                        selectedKeys = selectedKeys + (prefix + createdId)
                                    }
                                    step = AddToPlaylistStep.LIST
                                },
                            )
                        }
                    }
                }

    AddToPlaylistDuplicateDialog(
        isVisible = showDuplicateDialog,
        duplicateSongsMap = duplicateSongsMap,
        playlistsWithDuplicates = playlistsWithDuplicates,
        songIds = songIds,
        coroutineScope = coroutineScope,
        onAddSafely = { playlist, ids -> addSongsToPlaylistSafely(playlist, ids, isLoggedIn, database) },
        onAddComplete = onAddComplete,
        onDismiss = { showDuplicateDialog = false },
        onDismissAll = onDismiss,
    )
}
