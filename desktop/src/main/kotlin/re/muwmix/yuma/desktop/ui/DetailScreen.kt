/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.state.AppScreen
import re.muwmix.yuma.desktop.state.DetailRoute
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.innertube.models.SongItem

private enum class TrackSort(val label: String) {
    Default("Default order"),
    Newest("Recently added"),
    Title("Title A-Z"),
    Artist("Artist A-Z"),
    Album("Album A-Z"),
    Duration("Longest first"),
}

private fun sortTracks(songs: List<SongItem>, sort: TrackSort): List<SongItem> = when (sort) {
    TrackSort.Default -> songs
    TrackSort.Newest -> songs.reversed()
    TrackSort.Title -> songs.sortedBy { it.title.lowercase() }
    TrackSort.Artist -> songs.sortedBy { it.artists.joinToString(", ") { artist -> artist.name }.lowercase() }
    TrackSort.Album -> songs.sortedBy { it.album?.name.orEmpty().lowercase() }
    TrackSort.Duration -> songs.sortedByDescending { it.duration ?: 0 }
}

private fun SongItem.matchesTrackQuery(query: String): Boolean {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return true
    val haystack = buildString {
        append(title)
        append(' ')
        append(artists.joinToString(" ") { it.name })
        append(' ')
        append(album?.name.orEmpty())
    }.lowercase()
    return haystack.contains(needle)
}

@Composable
fun DetailScreen(controller: AppController, route: DetailRoute) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    var menuOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var searchOpen by remember(route) { mutableStateOf(false) }
    var searchQuery by remember(route) { mutableStateOf("") }
    var sortMode by remember(route) { mutableStateOf(TrackSort.Default) }
    val searchFocus = remember { FocusRequester() }

    val localPlaylist = (route as? DetailRoute.LocalPlaylistDetail)?.let { state.playlist(it.id) }
    val isLocal = route is DetailRoute.LocalPlaylistDetail
    val isSpotify = route is DetailRoute.SpotifyPlaylistDetail
    val typeLabel = when (route) {
        is DetailRoute.LocalPlaylistDetail -> if (localPlaylist?.remote == true) "YOUTUBE MUSIC PLAYLIST" else "PLAYLIST"
        is DetailRoute.YouTubePlaylistDetail -> "PLAYLIST"
        is DetailRoute.AlbumDetail -> "ALBUM"
        is DetailRoute.ArtistDetail -> "ARTIST"
        is DetailRoute.SpotifyPlaylistDetail -> "SPOTIFY PLAYLIST"
    }
    val songs = state.detailSongs
    val visibleSongs = remember(songs, sortMode, searchQuery) {
        sortTracks(
            if (searchQuery.isBlank()) songs else songs.filter { it.matchesTrackQuery(searchQuery) },
            sortMode,
        )
    }

    LaunchedEffect(searchOpen) {
        if (searchOpen) runCatching { searchFocus.requestFocus() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
    ) {
        item(key = "header") {
            ScreenHeader(
                title = "",
                onBack = {
                    if (searchOpen) {
                        searchOpen = false
                        searchQuery = ""
                    } else {
                        controller.backFromDetail()
                    }
                },
                actions = {
                    CircleIconButton(
                        icon = Icons.Rounded.Search,
                        contentDescription = if (searchOpen) "Close playlist search" else "Search in playlist",
                        onClick = {
                            if (searchOpen) {
                                searchOpen = false
                                searchQuery = ""
                            } else {
                                searchOpen = true
                            }
                        },
                        background = if (searchOpen) palette.primary else palette.surfaceHigh,
                        tint = if (searchOpen) palette.onPrimary else palette.textPrimary,
                    )
                },
            )
        }
        item(key = "hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                palette.primary.copy(alpha = 0.18f),
                                palette.tertiary.copy(alpha = 0.08f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .padding(22.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Artwork(
                        url = state.detailThumbnail ?: localPlaylist?.thumbnail,
                        size = 200.dp,
                        shape = RoundedCornerShape(24.dp),
                        iconSize = 64.dp,
                    )
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = typeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = state.detailTitle ?: localPlaylist?.title ?: when (route) {
                                is DetailRoute.AlbumDetail -> "Album"
                                is DetailRoute.ArtistDetail -> "Artist"
                                is DetailRoute.SpotifyPlaylistDetail -> route.title ?: "Spotify playlist"
                                is DetailRoute.YouTubePlaylistDetail -> route.title ?: "Playlist"
                                is DetailRoute.LocalPlaylistDetail -> "Playlist"
                            },
                            style = MaterialTheme.typography.displaySmall,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = state.detailSubtitle ?: buildString {
                                append("${songs.size} songs")
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        localPlaylist?.description?.takeIf { it.isNotBlank() }?.let { desc ->
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textTertiary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PlayAllButton(
                                text = "Play all",
                                onClick = {
                                    if (songs.isNotEmpty()) controller.playSongs(songs, 0)
                                    else controller.snackbar("Nothing to play yet")
                                },
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(palette.surfaceHigh)
                                    .border(1.dp, palette.divider, RoundedCornerShape(50))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = {
                                        if (songs.isNotEmpty()) controller.playAllShuffled(songs)
                                        else controller.snackbar("Nothing to shuffle yet")
                                    },
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.width(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shuffle", color = palette.textPrimary)
                                }
                            }
                            if (isSpotify && songs.isNotEmpty()) {
                                SecondaryButton(
                                    text = "Save to library",
                                    icon = Icons.Rounded.Add,
                                    onClick = {
                                        controller.createPlaylist(
                                            title = state.detailTitle ?: "Spotify playlist",
                                            songs = songs,
                                        )
                                    },
                                )
                            }
                            if (isLocal && localPlaylist != null) {
                                if (!localPlaylist.remote) {
                                    SecondaryButton(
                                        text = "Add songs",
                                        icon = Icons.Rounded.Search,
                                        onClick = {
                                            controller.backFromDetail()
                                            controller.openScreen(AppScreen.Search)
                                        },
                                    )
                                }
                                Box {
                                    IconButton(onClick = { menuOpen = true }) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = palette.textSecondary)
                                    }
                                    DropdownMenu(
                                        expanded = menuOpen,
                                        onDismissRequest = { menuOpen = false },
                                        containerColor = palette.surfaceHigh,
                                    ) {
                                        if (!localPlaylist.remote) {
                                            DropdownMenuItem(
                                                text = { Text("Rename playlist", color = palette.textPrimary) },
                                                leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = palette.textSecondary) },
                                                onClick = {
                                                    menuOpen = false
                                                    state.renamePlaylist = localPlaylist
                                                },
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(if (localPlaylist.remote) "Remove from Yuma" else "Delete playlist", color = palette.error) },
                                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = palette.error) },
                                            onClick = {
                                                menuOpen = false
                                                controller.deletePlaylist(localPlaylist.id)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (searchOpen) {
            item(key = "playlist-search") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.width(19.dp),
                    )
                    Box(modifier = Modifier.weight(1f).padding(vertical = 11.dp)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Find in playlist",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textTertiary,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.textPrimary,
                                fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                            ),
                            cursorBrush = SolidColor(palette.primary),
                            modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.width(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear playlist search",
                                tint = palette.textSecondary,
                                modifier = Modifier.width(18.dp),
                            )
                        }
                    }
                }
            }
        }

        if (state.detailLoading) {
            item(key = "loading") { LoadingBox(label = "Loading…") }
        } else if (state.detailError != null) {
            item(key = "error") {
                ErrorState(
                    message = state.detailError ?: "Could not load",
                    onRetry = { controller.loadDetail(route) },
                )
            }
        } else if (songs.isEmpty() && state.detailExtra.isEmpty() && state.detailSubtitle != "Loading…") {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.Rounded.MusicNote,
                    title = "Nothing here yet",
                    message = if (isLocal && localPlaylist?.remote == false) {
                        "Search for songs and add them to this playlist."
                    } else {
                        "This collection doesn't have any playable songs on YouTube Music right now."
                    },
                    actionLabel = if (isLocal && localPlaylist?.remote == false) "Find songs" else null,
                    onAction = if (isLocal && localPlaylist?.remote == false) {
                        {
                            controller.backFromDetail()
                            controller.openScreen(AppScreen.Search)
                        }
                    } else null,
                )
            }
        }

        if (songs.isNotEmpty()) {
            item(key = "tracks-label") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (route is DetailRoute.ArtistDetail) "Popular tracks" else "Tracks",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (searchQuery.isNotBlank()) {
                        Text(
                            text = "${visibleSongs.size} of ${songs.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary,
                        )
                    } else {
                        Text(
                            text = "${songs.size} songs",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary,
                        )
                    }
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.surfaceHigh)
                                .border(1.dp, palette.divider, RoundedCornerShape(50))
                                .clickable { sortMenuOpen = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.width(16.dp),
                            )
                            Text(
                                text = "Sort",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false },
                            containerColor = palette.surfaceHigh,
                        ) {
                            TrackSort.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = mode.label,
                                            color = if (mode == sortMode) palette.primary else palette.textPrimary,
                                            fontWeight = if (mode == sortMode) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    },
                                    trailingIcon = if (mode == sortMode) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = palette.primary,
                                                modifier = Modifier.width(18.dp),
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        sortMenuOpen = false
                                        sortMode = mode
                                    },
                                )
                            }
                        }
                    }
                }
            }
            if (visibleSongs.isEmpty()) {
                item(key = "no-track-matches") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "No songs match your search",
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textPrimary,
                        )
                        GhostButton(
                            text = "Clear search",
                            icon = Icons.Rounded.Close,
                            onClick = { searchQuery = "" },
                        )
                    }
                }
            }
            itemsIndexed(visibleSongs, key = { index, song -> "track-$index-${song.id}" }) { index, song ->
                SongRow(
                    song = song,
                    controller = controller,
                    index = index,
                    showAlbum = route !is DetailRoute.AlbumDetail,
                    onClick = { controller.playSongs(visibleSongs, index) },
                    onRemove = if (isLocal && localPlaylist != null) {
                        { controller.removeFromPlaylist(localPlaylist.id, song) }
                    } else null,
                )
            }
        }

        if (state.detailExtra.isNotEmpty()) {
            item(key = "extra-label") {
                Text(
                    text = if (route is DetailRoute.ArtistDetail) "More from this artist" else "Other versions",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
            }
            item(key = "extra-row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.detailExtra, key = { it.id }) { item ->
                        YTItemCard(item = item, controller = controller, width = 168.dp)
                    }
                }
            }
        }
    }
}
