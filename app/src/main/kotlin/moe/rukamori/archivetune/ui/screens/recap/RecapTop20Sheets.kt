// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.utils.resize
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

internal enum class RecapTop20Kind {
    Songs,
    Artists,
    Albums,
}

@Immutable
private data class RecapTop20RowModel(
    val id: String,
    val rank: Int,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val isCircle: Boolean,
    val primaryMetric: String,
    val secondaryMetric: String,
    val monthlyMs: List<Long>,
)

internal fun top20Count(kind: RecapTop20Kind, data: RecapStoryData): Int = when (kind) {
    RecapTop20Kind.Songs -> data.stats.topSongs.size.coerceAtMost(ListeningStats.MaxSongs).coerceAtMost(20)
    RecapTop20Kind.Artists -> data.stats.topArtists.size.coerceAtMost(ListeningStats.MaxArtists).coerceAtMost(20)
    RecapTop20Kind.Albums -> data.stats.topAlbums.size.coerceAtMost(ListeningStats.MaxAlbums).coerceAtMost(20)
}

@Composable
internal fun RecapTop20Anchor(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .navigationBarsPadding()
            .padding(end = 20.dp, bottom = 12.dp)
            .wrapContentWidth()
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = recapBold(13f, lineHeight = 15f),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowUp,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecapTop20Sheet(
    kind: RecapTop20Kind,
    data: RecapStoryData,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var expandedId by remember(kind) { mutableStateOf<String?>(null) }

    val titleRes = when (kind) {
        RecapTop20Kind.Songs -> R.string.rc_story_top20_songs_title
        RecapTop20Kind.Artists -> R.string.rc_story_top20_artists_title
        RecapTop20Kind.Albums -> R.string.rc_story_top20_albums_title
    }

    val rows = buildTop20Rows(kind, data)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141416),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                Text(
                    text = data.monthName.uppercase(),
                    style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.56f)),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(titleRes, rows.size.coerceAtMost(20)),
                    style = recapBold(26f, lineHeight = 30f),
                )
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(items = rows, key = { it.id }) { item ->
                    val expanded = expandedId == item.id
                    Top20ExpandableRow(
                        item = item,
                        expanded = expanded,
                        onToggle = {
                            expandedId = if (expanded) null else item.id
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun buildTop20Rows(
    kind: RecapTop20Kind,
    data: RecapStoryData,
): List<RecapTop20RowModel> = when (kind) {
    RecapTop20Kind.Songs -> data.stats.topSongs.take(ListeningStats.MaxSongs).mapIndexed { idx, song ->
        RecapTop20RowModel(
            id = "song_${song.id}",
            rank = idx + 1,
            title = song.title,
            subtitle = song.artistName,
            thumbnailUrl = song.thumbnailUrl,
            isCircle = false,
            primaryMetric = pluralStringResource(R.plurals.rc_story_plays, song.plays, song.plays),
            secondaryMetric = formatHoursMinutes(song.playTimeMs),
            monthlyMs = song.monthlyMs,
        )
    }

    RecapTop20Kind.Artists -> data.stats.topArtists.take(ListeningStats.MaxArtists).mapIndexed { idx, artist ->
        RecapTop20RowModel(
            id = "artist_${artist.id}",
            rank = idx + 1,
            title = artist.name,
            subtitle = artist.topSong?.title ?: "",
            thumbnailUrl = artist.thumbnailUrl,
            isCircle = true,
            primaryMetric = formatHoursMinutes(artist.playTimeMs),
            secondaryMetric = pluralStringResource(R.plurals.rc_story_plays, artist.plays, artist.plays),
            monthlyMs = artist.monthlyMs,
        )
    }

    RecapTop20Kind.Albums -> data.stats.topAlbums.take(ListeningStats.MaxAlbums).mapIndexed { idx, album ->
        RecapTop20RowModel(
            id = "album_${album.id}",
            rank = idx + 1,
            title = album.title,
            subtitle = album.artistName,
            thumbnailUrl = album.thumbnailUrl,
            isCircle = false,
            primaryMetric = formatHoursMinutes(album.playTimeMs),
            secondaryMetric = pluralStringResource(R.plurals.rc_story_plays, album.playCount, album.playCount),
            monthlyMs = album.monthlyMs,
        )
    }
}

@Composable
private fun Top20ExpandableRow(
    item: RecapTop20RowModel,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val thumbShape = if (item.isCircle) CircleShape else RoundedCornerShape(10.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = if (expanded) 0.11f else 0.06f))
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "#${item.rank}",
                style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f)),
                modifier = Modifier.width(30.dp),
            )
            AsyncImage(
                model = item.thumbnailUrl?.resize(160, 160),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(Color(0x28FFFFFF)),
                error = ColorPainter(Color(0x28FFFFFF)),
                modifier = Modifier
                    .size(44.dp)
                    .clip(thumbShape)
                    .background(Color(0x18FFFFFF)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = recapBold(15f, lineHeight = 18f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        text = item.subtitle,
                        style = recapBold(12.5f, lineHeight = 15f).copy(color = Color.White.copy(alpha = 0.62f)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = item.primaryMetric,
                    style = recapBold(13f, lineHeight = 15f),
                )
                Text(
                    text = item.secondaryMetric,
                    style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.55f)),
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            MonthlyMiniBarChart(
                monthlyMs = item.monthlyMs,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun MonthlyMiniBarChart(
    monthlyMs: List<Long>,
    modifier: Modifier = Modifier,
) {
    val buckets = remember(monthlyMs) {
        List(12) { idx -> monthlyMs.getOrElse(idx) { 0L }.coerceAtLeast(0L) }
    }
    val maxMs = remember(buckets) { buckets.maxOrNull()?.coerceAtLeast(1L) ?: 1L }
    val peakIdx = remember(buckets) { buckets.indices.maxByOrNull { buckets[it] } ?: 0 }
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val monthLabels = remember(locale) {
        List(12) { idx ->
            Month.of(idx + 1).getDisplayName(TextStyle.NARROW, locale)
        }
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.rc_story_top20_monthly),
                style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.56f)),
            )
            if (buckets[peakIdx] > 0L) {
                val peakMonth = Month.of(peakIdx + 1).getDisplayName(TextStyle.SHORT, locale)
                Text(
                    text = "$peakMonth · ${formatReceiptDuration(buckets[peakIdx])}",
                    style = MonoHint.copy(fontSize = 11.sp, color = Color(0xFF88FF76)),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp),
        ) {
            buckets.forEachIndexed { idx, value ->
                val ratio = (value.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f)
                val isPeak = idx == peakIdx && value > 0L
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            if (value > 0L) {
                                Text(
                                    text = formatReceiptDuration(value),
                                    style = MonoHint.copy(
                                        fontSize = 8.sp,
                                        color = if (isPeak) Color(0xFF88FF76) else Color.White.copy(alpha = 0.68f),
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            val barHeight = if (value > 0L) (6f + 38f * ratio).dp else 3.dp
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(
                                        if (isPeak) {
                                            Brush.verticalGradient(listOf(Color(0xFF88FF76), Color(0xFF46E68F)))
                                        } else {
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.White.copy(alpha = if (value > 0L) 0.55f else 0.14f),
                                                    Color.White.copy(alpha = if (value > 0L) 0.28f else 0.08f),
                                                ),
                                            )
                                        },
                                    ),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = monthLabels[idx],
                        style = MonoHint.copy(
                            fontSize = 10.sp,
                            color = if (isPeak) Color(0xFF88FF76) else Color.White.copy(alpha = 0.5f),
                        ),
                    )
                }
            }
        }
    }
}
