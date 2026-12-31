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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.desktop.data.HistoryEntry
import re.muwmix.yuma.desktop.data.LocalPlaylist
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.state.DetailRoute
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.desktop.util.Fmt
import re.muwmix.yuma.innertube.models.Album
import re.muwmix.yuma.innertube.models.Artist
import re.muwmix.yuma.innertube.models.SongItem

private enum class LibraryTab(val label: String) {
    Playlists("Playlists"),
    Liked("Liked Songs"),
    History("History"),
}

@Composable
fun LibraryScreen(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    var tab by remember { mutableStateOf(LibraryTab.Playlists) }

    LaunchedEffect(Unit) {
        if (state.settings.onboardingCompleted && state.isLoggedIn && state.library.playlists.none { it.remote }) {
            controller.syncYouTubeLibrary(silent = true)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        ScreenHeader(
            title = "Your Library",
            subtitle = buildString {
                append(Fmt.pluralize(state.library.playlists.size, "playlist"))
                append(" • ${state.likedSongs.size} liked songs")
                if (state.library.lastSyncedAt > 0) append(" • Synced ${Fmt.relativeTime(state.library.lastSyncedAt)}")
            },
        ) {
            GhostButton(
                text = if (state.librarySyncing) "Syncing…" else "Sync YouTube",
                icon = Icons.Rounded.CloudSync,
                enabled = !state.librarySyncing && state.isLoggedIn,
                onClick = { controller.syncYouTubeLibrary(silent = false) },
            )
            GhostButton(
                text = "Import backup",
                icon = Icons.Rounded.Restore,
                onClick = { controller.pickAndImportBackup() },
            )
            PrimaryButton(
                text = "New playlist",
                icon = Icons.Rounded.Add,
                onClick = { state.showCreatePlaylist = true },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibraryTab.entries.forEach { item ->
                YumaChip(
                    label = item.label,
                    selected = tab == item,
                    onClick = { tab = item },
                )
            }
            Spacer(Modifier.weight(1f))
            if (!state.isLoggedIn) {
                GhostButton(
                    text = "Sign in to sync library",
                    onClick = { state.showLogin = true },
                )
            }
        }

        when (tab) {
            LibraryTab.Playlists -> PlaylistsTab(controller)
            LibraryTab.Liked -> LikedTab(controller)
            LibraryTab.History -> HistoryTab(controller)
        }
    }
}

@Composable
private fun PlaylistsTab(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val local = state.library.playlists.filter { !it.remote }
    val remote = state.library.playlists.filter { it.remote }
    val all = local + remote

    if (state.library.playlists.isEmpty() && state.likedSongs.isEmpty()) {
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            EmptyState(
                icon = Icons.Rounded.LibraryMusic,
                title = "Your library is waiting",
                message = "Sign in to sync your YouTube Music playlists, create a new playlist, import from Spotify, or restore an Android backup.",
                actionLabel = if (state.isLoggedIn) "Create playlist" else "Sign in",
                onAction = {
                    if (state.isLoggedIn) state.showCreatePlaylist = true else state.showLogin = true
                },
                modifier = Modifier.padding(top = 40.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Import from Spotify", onClick = { controller.openSpotifyDialog() })
                SecondaryButton("Restore backup", icon = Icons.Rounded.CloudDownload, onClick = { controller.pickAndImportBackup() })
            }
        }
        return
    }

    if (state.settings.gridView) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 184.dp),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "liked-songs") {
                SpecialLibraryCard(
                    title = "Liked Songs",
                    subtitle = Fmt.pluralize(state.likedSongs.size, "song"),
                    icon = Icons.Rounded.Favorite,
                    gradient = palette.gradientPrimary,
                    onClick = { state.library.let { } ; controller.openLikedTabTrigger() },
                    onPlay = {
                        if (state.likedSongs.isNotEmpty()) controller.playSongs(state.likedSongs, 0)
                        else controller.snackbar("Like some songs first")
                    },
                )
            }
            items(all, key = { it.id }) { playlist ->
                PlaylistGridCard(playlist, controller)
            }
            item(key = "new-playlist") {
                NewPlaylistCard(onClick = { state.showCreatePlaylist = true })
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "liked-songs") {
                PlaylistListRow(
                    title = "Liked Songs",
                    subtitle = Fmt.pluralize(state.likedSongs.size, "song"),
                    thumbnail = state.likedSongs.firstOrNull()?.thumbnail,
                    placeholderIcon = Icons.Rounded.Favorite,
                    onClick = { controller.openLikedTabTrigger() },
                    onPlay = {
                        if (state.likedSongs.isNotEmpty()) controller.playSongs(state.likedSongs, 0)
                        else controller.snackbar("Like some songs first")
                    },
                )
            }
            items(all, key = { it.id }) { playlist ->
                PlaylistListRow(
                    title = playlist.title,
                    subtitle = buildString {
                        append(Fmt.pluralize(playlist.songs.size, "song"))
                        if (playlist.remote) append(" • Synced")
                    },
                    thumbnail = playlist.thumbnail,
                    placeholderIcon = Icons.Rounded.QueueMusic,
                    onClick = { controller.openDetail(DetailRoute.LocalPlaylistDetail(playlist.id)) },
                    onPlay = {
                        if (playlist.remote && playlist.youtubeId != null && playlist.songs.isEmpty()) {
                            controller.playYouTubePlaylist(playlist.youtubeId)
                        } else if (playlist.songs.isNotEmpty()) {
                            controller.playSongs(playlist.songs, 0)
                        } else {
                            controller.openDetail(DetailRoute.LocalPlaylistDetail(playlist.id))
                        }
                    },
                    trailing = {
                        Box {
                            var menuOpen by remember { mutableStateOf(false) }
                            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options", tint = palette.textSecondary, modifier = Modifier.size(19.dp))
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                containerColor = palette.surfaceHigh,
                            ) {
                                if (!playlist.remote) {
                                    DropdownMenuItem(
                                        text = { Text("Rename", color = palette.textPrimary) },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = palette.textSecondary) },
                                        onClick = {
                                            menuOpen = false
                                            controller.state.renamePlaylist = playlist
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(if (playlist.remote) "Remove from Yuma" else "Delete", color = palette.error) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = palette.error) },
                                    onClick = {
                                        menuOpen = false
                                        controller.deletePlaylist(playlist.id)
                                    },
                                )
                            }
                        }
                    },
                )
            }
            item(key = "new-playlist") {
                PlaylistListRow(
                    title = "New playlist",
                    subtitle = "Create a playlist and add songs from anywhere",
                    thumbnail = null,
                    placeholderIcon = Icons.Rounded.Add,
                    onClick = { state.showCreatePlaylist = true },
                    onPlay = null,
                )
            }
        }
    }
}

@Composable
private fun PlaylistListRow(
    title: String,
    subtitle: String,
    thumbnail: String?,
    placeholderIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    onPlay: (() -> Unit)?,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalYumaPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (thumbnail != null) {
            Artwork(url = thumbnail, size = 48.dp, shape = RoundedCornerShape(12.dp))
        } else {
            Box(
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(palette.surfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(placeholderIcon, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(22.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onPlay != null) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.primary.copy(alpha = 0.16f))
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = palette.primary, modifier = Modifier.size(20.dp))
            }
        }
        trailing?.invoke()
    }
}

// Trigger helper: opens the Liked tab by re-selecting via local state is not available here,
// so clicking the special card starts playing the liked list from the top instead.
private fun AppController.openLikedTabTrigger() {
    val liked = state.likedSongs
    if (liked.isNotEmpty()) playSongs(liked, 0) else snackbar("Like some songs first")
}

@Composable
private fun SpecialLibraryCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    gradient: Brush,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(palette.surface)
            .border(1.dp, palette.divider, RoundedCornerShape(20.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(gradient)
                .clickable(onClick = onClick),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(52.dp).align(Alignment.Center),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.surface.copy(alpha = 0.9f))
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = palette.primary, modifier = Modifier.size(22.dp))
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = palette.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 0.dp),
        )
    }
}

@Composable
private fun PlaylistGridCard(playlist: LocalPlaylist, controller: AppController) {
    val palette = LocalYumaPalette.current
    var menuOpen by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(palette.surface)
            .border(1.dp, palette.divider, RoundedCornerShape(20.dp))
            .clickable { controller.openDetail(DetailRoute.LocalPlaylistDetail(playlist.id)) }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box {
            ArtworkBox(
                url = playlist.thumbnail,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                shape = RoundedCornerShape(16.dp),
                iconSize = 48.dp,
            )
            if (playlist.remote) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface.copy(alpha = 0.86f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text("YouTube Music", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.primary)
                    .clickable {
                        if (playlist.remote && playlist.youtubeId != null && playlist.songs.isEmpty()) {
                            controller.playYouTubePlaylist(playlist.youtubeId)
                        } else if (playlist.songs.isNotEmpty()) {
                            controller.playSongs(playlist.songs, 0)
                        } else {
                            controller.openDetail(DetailRoute.LocalPlaylistDetail(playlist.id))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = palette.onPrimary, modifier = Modifier.size(22.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playlist.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(Fmt.pluralize(playlist.songs.size, "song"))
                        if (playlist.remote) append(" • Synced")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options", tint = palette.textSecondary, modifier = Modifier.size(19.dp))
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = palette.surfaceHigh,
                ) {
                    DropdownMenuItem(
                        text = { Text("Open", color = palette.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = palette.textSecondary) },
                        onClick = {
                            menuOpen = false
                            controller.openDetail(DetailRoute.LocalPlaylistDetail(playlist.id))
                        },
                    )
                    if (!playlist.remote) {
                        DropdownMenuItem(
                            text = { Text("Rename", color = palette.textPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = palette.textSecondary) },
                            onClick = {
                                menuOpen = false
                                controller.state.renamePlaylist = playlist
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (playlist.remote) "Remove from Yuma" else "Delete", color = palette.error) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = palette.error) },
                        onClick = {
                            menuOpen = false
                            controller.deletePlaylist(playlist.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun NewPlaylistCard(onClick: () -> Unit) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(palette.surface.copy(alpha = 0.45f))
            .border(1.dp, palette.divider, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(42.dp))
        }
        Text(
            "New playlist",
            style = MaterialTheme.typography.titleSmall,
            color = palette.textSecondary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Text(
            "Create your own mix",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@Composable
private fun LikedTab(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    if (state.likedSongs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            EmptyState(
                icon = Icons.Rounded.Favorite,
                title = "No liked songs yet",
                message = if (state.isLoggedIn) {
                    "Tap the heart on any song, or sync your YouTube Music account to bring your liked songs here."
                } else {
                    "Sign in to sync liked songs from YouTube Music, or tap the heart on songs you love."
                },
                modifier = Modifier.padding(top = 36.dp),
                actionLabel = if (state.isLoggedIn) "Sync YouTube Music" else "Sign in",
                onAction = {
                    if (state.isLoggedIn) controller.syncYouTubeLibrary(silent = false) else state.showLogin = true
                },
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlayAllButton(text = "Play all", onClick = { controller.playSongs(state.likedSongs, 0) })
                SecondaryButton(
                    text = "Shuffle",
                    icon = Icons.Rounded.PlayArrow,
                    onClick = { controller.playAllShuffled(state.likedSongs) },
                )
                Spacer(Modifier.weight(1f))
                if (state.isLoggedIn) {
                    GhostButton(
                        text = "Sync from YouTube Music",
                        icon = Icons.Rounded.CloudSync,
                        enabled = !state.librarySyncing,
                        onClick = { controller.syncYouTubeLibrary(silent = false) },
                    )
                }
            }
        }
        itemsIndexed(state.likedSongs, key = { index, song -> "$index-${song.id}" }) { index, song ->
            SongRow(song = song, controller = controller, index = index, onClick = { controller.playSongs(state.likedSongs, index) })
        }
    }
}

@Composable
private fun HistoryTab(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val entries = state.history.entries

    if (entries.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            EmptyState(
                icon = Icons.Rounded.History,
                title = "No listening history yet",
                message = "Songs you play on Yuma are recorded here with listening time, and can be synced between your devices.",
                modifier = Modifier.padding(top = 36.dp),
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "${Fmt.pluralize(entries.size, "play")} • ${Fmt.durationFromMs(entries.sumOf { it.listenedMs })} listened",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                GhostButton(
                    text = "Clear history",
                    icon = Icons.Rounded.Delete,
                    tint = palette.error,
                    onClick = { controller.clearHistory() },
                )
            }
        }
        itemsIndexed(entries, key = { index, entry -> "$index-${entry.id}" }) { _, entry ->
            HistoryRow(entry, controller)
        }
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry, controller: AppController) {
    val palette = LocalYumaPalette.current
    val song = remember(entry.id) { entry.toSongItem() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { controller.playSong(song) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(url = entry.thumbnail, size = 46.dp, shape = RoundedCornerShape(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                entry.title,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                entry.artist.ifBlank { "Unknown artist" } + (entry.album?.let { " • $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (entry.completed) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.success.copy(alpha = 0.14f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text("Played", style = MaterialTheme.typography.labelSmall, color = palette.success)
            }
        }
        Text(
            text = Fmt.relativeTime(entry.playedAtMs),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary,
        )
        Spacer(Modifier.width(4.dp))
        LikeButton(song = song, controller = controller)
    }
}

fun HistoryEntry.toSongItem(): SongItem = SongItem(
    id = videoId,
    title = title,
    artists = listOf(Artist(artist.ifBlank { "Unknown artist" }, null)),
    album = album?.takeIf { it.isNotBlank() }?.let { Album(it, "") },
    duration = (durationMs / 1000L).toInt().takeIf { it > 0 },
    thumbnail = thumbnail.orEmpty(),
)
