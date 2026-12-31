/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.desktop.util.Fmt
import re.muwmix.yuma.innertube.models.Album
import re.muwmix.yuma.innertube.models.Artist
import re.muwmix.yuma.innertube.models.SongItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt

private enum class StatsRange(val label: String, val days: Int?) {
    Week("7 days", 7),
    Month("30 days", 30),
    All("All time", null),
}

private data class ArtistStat(val name: String, val listenedMs: Long, val plays: Int)
private data class SongStat(val song: SongItem, val listenedMs: Long, val plays: Int)

@Composable
fun StatsScreen(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    var range by remember { androidx.compose.runtime.mutableStateOf(StatsRange.Month) }

    val allEntries = state.history.entries
    val cutoff = range.days?.let { System.currentTimeMillis() - it * 86_400_000L } ?: 0L
    val entries = remember(allEntries, range) { allEntries.filter { it.playedAtMs >= cutoff } }

    val totalMs = entries.sumOf { it.listenedMs }
    val totalPlays = entries.size
    val completedCount = entries.count { it.completed }
    val uniqueSongs = entries.map { it.videoId }.distinct().size
    val uniqueArtists = entries.map { it.artist.substringBefore(",").trim() }.filter { it.isNotBlank() }.distinct().size

    val topArtists = remember(entries) {
        entries.groupBy { it.artist.substringBefore(",").trim().ifBlank { "Unknown artist" } }
            .map { (name, list) -> ArtistStat(name, list.sumOf { it.listenedMs }, list.size) }
            .sortedByDescending { it.listenedMs }
            .take(6)
    }
    val topSongs = remember(entries) {
        entries.groupBy { it.videoId }
            .map { (_, list) ->
                val latest = list.maxByOrNull { it.playedAtMs }!!
                SongStat(
                    song = latest.toStatSongItem(),
                    listenedMs = list.sumOf { it.listenedMs },
                    plays = list.size,
                )
            }
            .sortedByDescending { it.listenedMs }
            .take(8)
    }
    val daily = remember(entries) {
        val zone = ZoneId.systemDefault()
        entries.groupBy { Instant.ofEpochMilli(it.playedAtMs).atZone(zone).toLocalDate() }
            .mapValues { (_, list) -> list.sumOf { it.listenedMs } }
    }
    val today = LocalDate.now()
    val days = remember(range) { (0 until (range.days ?: 30)).map { today.minusDays(((range.days ?: 30) - 1 - it).toLong()) } }
    val maxDay = max(1L, days.maxOfOrNull { daily[it] ?: 0L } ?: 1L)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 20.dp, bottom = 28.dp),
    ) {
        item {
            ScreenHeader(
                title = "Stats",
                subtitle = "Your listening habits, powered by on-device history and sync",
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsRange.entries.forEach { item ->
                    YumaChip(
                        label = item.label,
                        selected = range == item,
                        onClick = { range = item },
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (state.library.lastSyncedAt > 0) "Synced ${Fmt.relativeTime(state.library.lastSyncedAt)}" else "Local stats",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }

        if (entries.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.BarChart,
                    title = "No listening data yet",
                    message = "Play some music and your listening time, top artists and daily activity will show up here.",
                    modifier = Modifier.padding(vertical = 30.dp),
                    actionLabel = "Go to Home",
                    onAction = { controller.openScreen(re.muwmix.yuma.desktop.state.AppScreen.Home) },
                )
            }
            return@LazyColumn
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile(
                    modifier = Modifier.weight(1f),
                    label = "Listening time",
                    value = formatListening(totalMs),
                    icon = Icons.Rounded.History,
                )
                StatTile(
                    modifier = Modifier.weight(1f),
                    label = "Songs played",
                    value = Fmt.compactNumber(totalPlays.toLong()),
                    icon = Icons.Rounded.MusicNote,
                )
                StatTile(
                    modifier = Modifier.weight(1f),
                    label = "Different songs",
                    value = Fmt.compactNumber(uniqueSongs.toLong()),
                    icon = Icons.Rounded.BarChart,
                )
                StatTile(
                    modifier = Modifier.weight(1f),
                    label = "Artists",
                    value = Fmt.compactNumber(uniqueArtists.toLong()),
                    icon = Icons.Rounded.BarChart,
                )
            }
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Listening activity", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Today: ${formatListening(daily[today] ?: 0L)} • Completed ${if (totalPlays > 0) (completedCount * 100 / totalPlays) else 0}% of plays",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(140.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        days.forEachIndexed { index, day ->
                            val value = daily[day] ?: 0L
                            val fraction = (value.toFloat() / maxDay.toFloat()).coerceIn(0f, 1f)
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height((if (value > 0) (22 + fraction * 100).roundToInt() else 4).dp)
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(
                                            if (value > 0) Brush.verticalGradient(listOf(palette.primary, palette.tertiary))
                                            else Brush.verticalGradient(listOf(palette.surfaceHigher, palette.surfaceHigher)),
                                        ),
                                )
                                Spacer(Modifier.height(5.dp))
                                if (days.size <= 10 || index % (days.size / 5).coerceAtLeast(1) == 0 || index == days.lastIndex) {
                                    Text(
                                        text = Fmt.dayLabel(day.toEpochDay()).take(1),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textTertiary,
                                    )
                                } else {
                                    Spacer(Modifier.height(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (topSongs.isNotEmpty()) {
            item {
                Text(
                    text = "Top songs",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            itemsIndexed(topSongs, key = { index, stat -> "top-$index-${stat.song.id}" }) { index, stat ->
                SongRow(
                    song = stat.song,
                    controller = controller,
                    index = index,
                    showAlbum = false,
                    trailing = {
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 4.dp)) {
                            Text(
                                text = formatListening(stat.listenedMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = Fmt.pluralize(stat.plays, "play"),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary,
                            )
                        }
                    },
                )
            }
        }

        if (topArtists.isNotEmpty()) {
            item {
                Text(
                    text = "Top artists",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            item {
                val maxArtistMs = topArtists.maxOf { it.listenedMs }.coerceAtLeast(1L)
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        topArtists.forEach { artist ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.tertiary.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = artist.name.take(1).uppercase(),
                                        color = palette.tertiary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = palette.textPrimary,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = formatListening(artist.listenedMs),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = palette.textSecondary,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(palette.surfaceHigher),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth((artist.listenedMs.toFloat() / maxArtistMs).coerceIn(0.04f, 1f))
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(99.dp))
                                                .background(palette.gradientPrimary),
                                        )
                                    }
                                }
                                Text(
                                    text = Fmt.pluralize(artist.plays, "play"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textTertiary,
                                    modifier = Modifier.width(52.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                GhostButton(
                    text = "View full history",
                    icon = Icons.Rounded.History,
                    onClick = { controller.openScreen(re.muwmix.yuma.desktop.state.AppScreen.Library) },
                )
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(palette.surface)
            .border(1.dp, palette.divider, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = palette.primary, modifier = Modifier.size(17.dp))
        }
        Text(value, style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    }
}

private fun formatListening(ms: Long): String {
    val totalMinutes = ms / 60_000L
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        minutes > 0 -> "${minutes}m"
        else -> "${ms / 1000}s"
    }
}

private fun HistoryEntry.toStatSongItem(): SongItem = SongItem(
    id = videoId,
    title = title,
    artists = listOf(Artist(artist.ifBlank { "Unknown artist" }, null)),
    album = album?.takeIf { it.isNotBlank() }?.let { Album(it, "") },
    duration = (durationMs / 1000L).toInt().takeIf { it > 0 },
    thumbnail = thumbnail.orEmpty(),
)
