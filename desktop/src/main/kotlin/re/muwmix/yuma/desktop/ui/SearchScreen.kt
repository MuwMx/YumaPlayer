/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.state.DetailRoute
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.innertube.models.SongItem

private val filters = listOf(
    "ALL" to "All",
    "SONGS" to "Songs",
    "VIDEOS" to "Videos",
    "ALBUMS" to "Albums",
    "ARTISTS" to "Artists",
    "PLAYLISTS" to "Playlists",
)

@Composable
fun SearchScreen(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
        )

        // Search box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surface)
                .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textTertiary, modifier = Modifier.size(21.dp))
            Box(modifier = Modifier.weight(1f).padding(vertical = 12.dp)) {
                if (state.searchQuery.isEmpty()) {
                    Text(
                        text = "Songs, albums, artists, podcasts…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textTertiary,
                    )
                }
                BasicTextField(
                    value = state.searchQuery,
                    onValueChange = { controller.onSearchQueryChanged(it) },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = palette.textPrimary,
                        fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                    ),
                    cursorBrush = SolidColor(palette.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                                controller.submitSearch()
                                true
                            } else {
                                false
                            }
                        },
                )
            }
            if (state.searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { controller.clearSearch() },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
            SecondaryButton(
                text = "Search",
                onClick = { controller.submitSearch() },
                enabled = state.searchQuery.isNotBlank() && !state.searchLoading,
            )
        }

        // Suggestions
        if (state.searchSuggestions.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                    .padding(vertical = 6.dp),
            ) {
                state.searchSuggestions.forEach { suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                controller.onSearchQueryChanged(suggestion)
                                controller.submitSearch(suggestion)
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textTertiary, modifier = Modifier.size(17.dp))
                        Text(suggestion, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                    }
                }
            }
        }

        // Filter chips
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            filters.forEach { (key, label) ->
                YumaChip(
                    label = label,
                    selected = state.searchFilter == key,
                    onClick = { controller.setSearchFilter(key) },
                )
            }
        }

        // Body
        when {
            state.searchLoading && state.searchResults.isEmpty() -> {
                LoadingBox(label = "Searching YouTube Music…")
            }
            state.searchError != null -> {
                ErrorState(
                    message = state.searchError ?: "Search failed",
                    onRetry = { controller.submitSearch() },
                )
            }
            state.searchResults.isNotEmpty() -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
                ) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                            Text(
                                text = "Results for \"${state.searchQuery}\"",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            val songs = state.searchResults.filterIsInstance<SongItem>()
                            if (songs.isNotEmpty()) {
                                GhostButton(
                                    text = "Play songs",
                                    icon = Icons.Rounded.PlayArrow,
                                    onClick = { controller.playSongs(songs, 0) },
                                )
                            }
                        }
                    }
                    itemsIndexed(state.searchResults, key = { index, item -> "$index-${item.id}" }) { _, item ->
                        YTItemRow(
                            item = item,
                            controller = controller,
                            onClick = if (item is SongItem) {
                                {
                                    val songs = state.searchResults.filterIsInstance<SongItem>()
                                    val start = songs.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                    controller.playSongs(songs, start)
                                }
                            } else null,
                        )
                    }
                    if (state.searchContinuation != null) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                if (state.searchLoading) {
                                    LoadingBox()
                                } else {
                                    SecondaryButton(
                                        text = "Load more",
                                        onClick = { controller.loadMoreSearch() },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            state.searchQuery.isNotBlank() && !state.searchLoading -> {
                EmptyState(
                    icon = Icons.Rounded.Search,
                    title = "No results found",
                    message = "Try different keywords or choose another filter.",
                    modifier = Modifier.padding(top = 30.dp),
                )
            }
            else -> {
                SearchDiscover(controller)
            }
        }
    }
}

@Composable
private fun SearchDiscover(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
    ) {
        if (state.library.recentSearches.isNotEmpty()) {
            item {
                Text(
                    text = "Recent searches",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
            }
            items(state.library.recentSearches, key = { "recent-$it" }) { query ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            controller.onSearchQueryChanged(query)
                            controller.submitSearch(query)
                        }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier.size(36.dp).clip(CircleShape).background(palette.surfaceHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        query,
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { controller.removeRecentSearch(query) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = palette.textTertiary, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
        if (state.likedSongs.isNotEmpty()) {
            item {
                Text(
                    text = "Quick picks from your library",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                )
            }
            val quickPicks = state.likedSongs.take(10)
            itemsIndexed(quickPicks, key = { index, song -> "liked-$index-${song.id}" }) { index, song ->
                SongRow(song = song, controller = controller, onClick = { controller.playSongs(quickPicks, index) })
            }
        }
        if (state.library.recentSearches.isEmpty() && state.likedSongs.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Search,
                    title = "Find your next favorite",
                    message = "Search across YouTube Music for songs, albums, artists and playlists. Try a song name, or browse your Home feed for ideas.",
                    modifier = Modifier.padding(top = 24.dp),
                    actionLabel = "Explore Home",
                    onAction = { controller.openScreen(re.muwmix.yuma.desktop.state.AppScreen.Home) },
                )
            }
        }
    }
}
