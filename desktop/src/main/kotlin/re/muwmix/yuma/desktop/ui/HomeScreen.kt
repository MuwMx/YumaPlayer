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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.state.AppScreen
import re.muwmix.yuma.desktop.state.DetailRoute
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.desktop.util.Fmt
import re.muwmix.yuma.innertube.models.Artist
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.pages.HomePage

@Composable
fun HomeScreen(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current

    LaunchedEffect(Unit) {
        if (state.homePage == null && !state.homeLoading) controller.loadHome()
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        HomeTopBar(controller)
        if (state.homePage?.chips?.isNotEmpty() == true) {
            HomeChipsRow(controller)
        }
        when {
            state.homeLoading && state.homePage == null -> {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 80.dp), contentAlignment = Alignment.Center) {
                    LoadingBox(label = "Loading your home feed…")
                }
            }
            state.homeError != null && state.homePage == null -> {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ErrorState(
                        message = state.homeError ?: "Could not load home feed",
                        onRetry = { controller.loadHome() },
                    )
                    FallbackContent(controller)
                }
            }
            state.homePage != null -> {
                HomeContent(controller, state.homePage!!)
            }
            else -> {
                LoadingBox(label = "Preparing home…")
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun HomeTopBar(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val accountName = state.currentAccount?.name?.takeIf { it.isNotBlank() }
                if (accountName != null) {
                    Text(
                        text = "${Fmt.greeting()},",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = accountName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = "Welcome to Yuma",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (state.isLoggedIn) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.divider, CircleShape)
                        .clickable { controller.openScreen(AppScreen.Settings) }
                        .padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Avatar(state.currentAccount?.thumbnailUrl, state.currentAccount?.label ?: "Y", size = 32.dp)
                    Text(
                        text = state.currentAccount?.label ?: "Account",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                SecondaryButton(
                    text = "Sign in",
                    icon = Icons.Rounded.Login,
                    onClick = { state.showLogin = true },
                )
            }
            CircleIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "Refresh home",
                onClick = { controller.loadHome() },
                background = palette.surface,
            )
        }

        // Search shortcut
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                .clickable { controller.openScreen(AppScreen.Search) }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textTertiary, modifier = Modifier.size(20.dp))
            Text(
                text = "Search songs, albums, artists and podcasts",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textTertiary,
            )
        }
    }
}

@Composable
private fun HomeChipsRow(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val chips = state.homePage?.chips.orEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.homeChipTitle != null) {
            YumaChip(
                label = "For you",
                selected = false,
                onClick = { controller.selectHomeChip(null) },
            )
        }
        chips.forEach { chip ->
            YumaChip(
                label = chip.title,
                selected = state.homeChipTitle == chip.title,
                onClick = {
                    if (state.homeChipTitle == chip.title) controller.selectHomeChip(null)
                    else controller.selectHomeChip(chip.title)
                },
            )
        }
        if (state.homeLoading) {
            Text(
                text = "Updating…",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textTertiary,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
private fun HomeContent(controller: AppController, page: HomePage) {
    val state = controller.state
    val palette = LocalYumaPalette.current

    if (page.sections.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Nothing here yet", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            Text(
                "Try a different mood chip or search for something new.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }
        FallbackContent(controller)
        return
    }

    // Top hero shelf (if the first section is a featured shelf)
    page.sections.forEachIndexed { sectionIndex, section ->
        val visibleItems = section.items
            .filterNot { item -> section.featuredCards.any { card -> card.itemIds.contains(item.id) && section.featuredCards.isNotEmpty() } }
            .let { items ->
                if (state.settings.explicitFilter) items.filterNot { it.explicit } else items
            }
        val cards = section.featuredCards
        if (cards.isEmpty() && visibleItems.isEmpty()) return@forEachIndexed
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    section.label?.takeIf { it.isNotBlank() }?.let { label ->
                        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                section.playEndpoint?.playlistId?.takeIf { it.isNotBlank() }?.let { playlistId ->
                    GhostButton(
                        text = "Play all",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = { controller.playYouTubePlaylist(playlistId) },
                    )
                }
            }
            if (cards.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    items(cards, key = { "card-${it.id}" }) { card ->
                        FeaturedCard(
                            card = card,
                            onClick = {
                                controller.openDetail(DetailRoute.YouTubePlaylistDetail(card.id, card.title))
                            },
                            onPlay = {
                                if (card.id.isNotBlank()) controller.playYouTubePlaylist(card.id) else {
                                    controller.openDetail(DetailRoute.YouTubePlaylistDetail(card.id, card.title))
                                }
                            },
                            onShuffle = {
                                if (card.id.isNotBlank()) controller.playYouTubePlaylist(card.id, shuffle = true)
                            },
                        )
                    }
                }
            }
            if (visibleItems.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    itemsIndexed(visibleItems, key = { index, item -> "$sectionIndex-$index-${item.id}" }) { _, item ->
                        YTItemCard(item = item, controller = controller, width = 172.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedCard(
    card: HomePage.Section.FeaturedCard,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    val palette = LocalYumaPalette.current
    Box(
        modifier = Modifier
            .width(390.dp)
            .height(196.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(palette.surface)
            .border(1.dp, palette.divider, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            palette.primary.copy(alpha = 0.28f),
                            palette.tertiary.copy(alpha = 0.16f),
                            palette.surface,
                        ),
                    ),
                ),
        )
        Row(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Artwork(url = card.thumbnail, size = 148.dp, shape = RoundedCornerShape(18.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    text = "FEATURED",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = card.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                card.subtitle?.takeIf { it.isNotBlank() }?.let { subtitle ->
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    CircleIconButton(
                        icon = Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        onClick = onPlay,
                        size = 38.dp,
                        tint = palette.onPrimary,
                        background = palette.primary,
                    )
                    CircleIconButton(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        onClick = onShuffle,
                        size = 38.dp,
                        tint = palette.textPrimary,
                        background = palette.surfaceHigher,
                    )
                }
            }
        }
    }
}

@Composable
private fun FallbackContent(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val recentSongs = rememberRecentSongs(state.history.entries.map {
        SongItem(
            id = it.videoId,
            title = it.title,
            artists = listOf(Artist(it.artist.ifBlank { "Unknown artist" }, null)),
            album = it.album?.let { album -> re.muwmix.yuma.innertube.models.Album(album, "") },
            duration = (it.durationMs / 1000L).toInt().takeIf { d -> d > 0 },
            thumbnail = it.thumbnail.orEmpty(),
        )
    })
    if (state.likedSongs.isNotEmpty() || recentSongs.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = palette.textTertiary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.likedSongs.isNotEmpty()) "From your library" else "Recently played",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
            }
            val quickPicks = (state.likedSongs + recentSongs).distinctBy { it.id }.take(12)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(quickPicks, key = { it.id }) { song ->
                    YTItemCard(item = song, controller = controller, width = 164.dp)
                }
            }
        }
    } else if (state.homePage == null && !state.homeLoading) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.surface)
                .border(1.dp, palette.divider, RoundedCornerShape(20.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = palette.tertiary)
                Text("Offline or unreachable", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, fontWeight = FontWeight.Bold)
            }
            Text(
                "Check your connection or proxy settings. Once you're back online, the YouTube Music home feed loads automatically.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Try again", onClick = { controller.loadHome() }, icon = Icons.Rounded.Refresh)
                SecondaryButton("Import from Android", onClick = { controller.pickAndImportBackup() }, icon = Icons.Rounded.CloudDownload)
            }
        }
    }
}

@Composable
private fun rememberRecentSongs(songs: List<SongItem>): List<SongItem> {
    return androidx.compose.runtime.remember(songs) { songs }
}
