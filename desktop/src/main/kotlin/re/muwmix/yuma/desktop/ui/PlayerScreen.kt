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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.desktop.data.EqualizerSettings
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.desktop.util.Fmt
import re.muwmix.yuma.innertube.models.SongItem
import kotlin.math.roundToInt

@Composable
fun BottomPlayerBar(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val song = state.currentSong

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .background(palette.backgroundElevated)
            .border(width = 1.dp, color = palette.divider),
    ) {
        if (song != null) {
            var dragValue by remember(song.id) { mutableStateOf<Float?>(null) }
            val duration = state.durationSec.takeIf { it > 0.5 } ?: (song.duration?.toDouble() ?: 0.0)
            val sliderMax = duration.coerceAtLeast(1.0)
            // Thin progress line along the top edge of the player bar.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(palette.surfaceHigh),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(
                            if (duration > 0.5) (state.positionSec / duration).toFloat().coerceIn(0f, 1f) else 0f,
                        )
                        .height(2.dp)
                        .background(palette.gradientPrimary),
                )
            }
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Track info
                Row(
                    modifier = Modifier
                        .width(300.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { state.showFullPlayer = true }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Artwork(url = song.thumbnail, size = 54.dp, shape = RoundedCornerShape(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (song.explicit) ExplicitBadge()
                        }
                        Text(
                            text = song.artists.joinToString(", ") { it.name }.ifBlank { "Unknown artist" },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    LikeButton(song = song, controller = controller, size = 34.dp)
                }

                // Transport + seek
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MiniTransportButton(
                            icon = Icons.Rounded.Shuffle,
                            active = state.settings.shuffle,
                            description = "Shuffle",
                            onClick = { controller.toggleShuffle() },
                        )
                        MiniTransportButton(
                            icon = Icons.Rounded.SkipPrevious,
                            description = "Previous",
                            onClick = { controller.previous() },
                        )
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(palette.primary)
                                .clickable(enabled = !state.isLoading) { controller.togglePlayPause() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.isLoading) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.onPrimary,
                                )
                            } else {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                                    tint = palette.onPrimary,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        MiniTransportButton(
                            icon = Icons.Rounded.SkipNext,
                            description = "Next",
                            onClick = { controller.next() },
                        )
                        MiniTransportButton(
                            icon = when (state.settings.repeatMode) {
                                "one" -> Icons.Rounded.RepeatOne
                                else -> Icons.Rounded.Repeat
                            },
                            active = state.settings.repeatMode != "off",
                            description = "Repeat",
                            onClick = { controller.cycleRepeat() },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            Fmt.duration(dragValue?.roundToInt() ?: state.positionSec.roundToInt()),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                        )
                        Slider(
                            value = (dragValue ?: state.positionSec.toFloat()).coerceIn(0f, sliderMax.toFloat()),
                            onValueChange = { dragValue = it },
                            onValueChangeFinished = {
                                dragValue?.let { controller.seekTo(it.toDouble()) }
                                dragValue = null
                            },
                            valueRange = 0f..sliderMax.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = palette.textPrimary,
                                activeTrackColor = palette.primary,
                                inactiveTrackColor = palette.surfaceHigher,
                            ),
                            modifier = Modifier.weight(1f).height(22.dp),
                        )
                        Text(
                            if (duration > 0.5) Fmt.duration(duration.roundToInt()) else "--:--",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                        )
                    }
                }

                // Right actions
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.width(280.dp),
                ) {
                    state.streamInfo?.takeIf { it.isNotBlank() }?.let { info ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.tertiary.copy(alpha = 0.14f))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                info.substringBefore(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.tertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    MiniTransportButton(
                        icon = if (state.settings.volume == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        description = "Volume",
                        onClick = { controller.setVolume(if (state.settings.volume == 0) 100 else 0) },
                    )
                    Slider(
                        value = state.settings.volume.toFloat(),
                        onValueChange = { controller.setVolume(it.roundToInt()) },
                        valueRange = 0f..130f,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.textPrimary,
                            activeTrackColor = palette.secondary,
                            inactiveTrackColor = palette.surfaceHigher,
                        ),
                        modifier = Modifier.width(84.dp).height(22.dp),
                    )
                    MiniTransportButton(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        description = "Queue",
                        onClick = {
                            state.fullPlayerTab = 1
                            state.showFullPlayer = true
                        },
                    )
                    MiniTransportButton(
                        icon = Icons.Rounded.Lyrics,
                        description = "Lyrics",
                        onClick = {
                            state.fullPlayerTab = 0
                            state.showFullPlayer = true
                        },
                    )
                    MiniTransportButton(
                        icon = Icons.Rounded.Fullscreen,
                        description = "Full player",
                        onClick = { state.showFullPlayer = true },
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(palette.surfaceHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = palette.textTertiary, modifier = Modifier.size(22.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Nothing playing", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (controller.state.queue.isNotEmpty()) "Press play to resume your queue" else "Pick a song from Home, Search or your Library",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                if (controller.state.queue.isNotEmpty()) {
                    PrimaryButton(
                        text = "Resume",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = { controller.playQueueIndex(controller.state.queueIndex.coerceAtLeast(0)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniTransportButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    val palette = LocalYumaPalette.current
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(34.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = when {
                !enabled -> palette.textTertiary.copy(alpha = 0.4f)
                active -> palette.primary
                else -> palette.textSecondary
            },
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun FullPlayerScreen(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val song = state.currentSong

    if (song == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(palette.background),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Nothing playing", style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary)
                Text("Choose a song to start listening.", color = palette.textSecondary)
                PrimaryButton("Back to Home", onClick = { state.showFullPlayer = false })
            }
        }
        return
    }

    LaunchedEffect(song.id, state.fullPlayerTab, state.settings.showLyrics) {
        if (state.fullPlayerTab == 0 && state.settings.showLyrics) {
            controller.loadLyrics(song)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        // Atmospheric backdrop based on artwork palette tones
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            palette.primary.copy(alpha = 0.20f),
                            palette.tertiary.copy(alpha = 0.12f),
                            palette.background,
                        ),
                    ),
                ),
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircleIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Close full player",
                    onClick = { state.showFullPlayer = false },
                    size = 40.dp,
                    background = palette.surfaceHigh,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("PLAYING FROM QUEUE", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary, fontWeight = FontWeight.Bold)
                    Text(
                        text = buildString {
                            append("${state.queueIndex.coerceAtLeast(0) + 1} of ${state.queue.size.coerceAtLeast(1)}")
                            if (state.shuffleOrder.isNotEmpty() || state.settings.shuffle) append(" • Shuffle on")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                state.streamInfo?.takeIf { it.isNotBlank() }?.let { info ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.surface.copy(alpha = 0.8f))
                            .border(1.dp, palette.divider, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(info, style = MaterialTheme.typography.labelSmall, color = palette.tertiary)
                    }
                }
                if (state.sleepRemainingSec > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.surface.copy(alpha = 0.8f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            "Sleep in ${Fmt.duration(state.sleepRemainingSec)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondary,
                        )
                    }
                }
                CircleIconButton(
                    icon = Icons.Rounded.Timer,
                    contentDescription = "Sleep timer",
                    onClick = { state.showSleepTimer = true },
                    size = 40.dp,
                    background = palette.surfaceHigh,
                )
                CircleIconButton(
                    icon = Icons.Rounded.FullscreenExit,
                    contentDescription = "Exit full player",
                    onClick = { state.showFullPlayer = false },
                    size = 40.dp,
                    background = palette.surfaceHigh,
                )
            }

            // Main content
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left: artwork + metadata
                Column(
                    modifier = Modifier.width(390.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(320.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.glassBorder, RoundedCornerShape(28.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Artwork(url = song.thumbnail, size = 304.dp, shape = RoundedCornerShape(22.dp), iconSize = 80.dp)
                    }
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artists.joinToString(", ") { it.name }.ifBlank { "Unknown artist" },
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    song.album?.name?.takeIf { it.isNotBlank() }?.let { album ->
                        Text(
                            text = album,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val liked = state.isLiked(song.id)
                        SecondaryButton(
                            text = if (liked) "Liked" else "Like",
                            icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            onClick = { controller.toggleLike(song) },
                        )
                        SecondaryButton(
                            text = "Add to playlist",
                            icon = Icons.Rounded.PlaylistAdd,
                            onClick = { state.showAddToPlaylist = song },
                        )
                        MiniTransportButton(
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            description = "Add to queue",
                            onClick = { controller.addToQueue(song) },
                        )
                    }
                }

                // Right: tabs
                Column(modifier = Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.surface.copy(alpha = 0.82f))
                            .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                            .padding(5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PlayerTab.entries.forEachIndexed { index, tab ->
                            val selected = state.fullPlayerTab == index
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) palette.surfaceHigher else Color.Transparent)
                                    .clickable { state.fullPlayerTab = index }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    tab.icon,
                                    contentDescription = null,
                                    tint = if (selected) palette.primary else palette.textSecondary,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) palette.textPrimary else palette.textSecondary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(palette.surface.copy(alpha = 0.78f))
                            .border(1.dp, palette.divider, RoundedCornerShape(24.dp)),
                    ) {
                        when (state.fullPlayerTab) {
                            0 -> LyricsTab(controller, song)
                            1 -> QueueTab(controller)
                            2 -> EqualizerPanel(controller, modifier = Modifier.fillMaxSize())
                            else -> RelatedTab(controller, song)
                        }
                    }
                }
            }

            // Bottom transport
            FullTransportBar(controller)
        }
    }
}

private enum class PlayerTab(val label: String, val icon: ImageVector) {
    Lyrics("Lyrics", Icons.Rounded.Lyrics),
    Queue("Queue", Icons.AutoMirrored.Rounded.QueueMusic),
    Equalizer("Equalizer", Icons.Rounded.Equalizer),
    Related("Related", Icons.Rounded.AutoAwesome),
}

@Composable
private fun LyricsTab(controller: AppController, song: SongItem) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    if (!state.settings.showLyrics) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = Icons.Rounded.Lyrics,
                title = "Lyrics are hidden",
                message = "Enable \"Show lyrics\" in Settings to see lyrics here.",
                actionLabel = "Open Settings",
                onAction = {
                    state.showFullPlayer = false
                    controller.openScreen(re.muwmix.yuma.desktop.state.AppScreen.Settings)
                },
            )
        }
        return
    }
    when {
        state.lyricsLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingBox(label = "Finding lyrics…") }
        state.lyricsError != null && state.lyricsText == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = Icons.Rounded.Lyrics,
                title = "Lyrics unavailable",
                message = state.lyricsError ?: "No lyrics were found for this track.",
                actionLabel = "Try again",
                onAction = { controller.loadLyrics(song) },
            )
        }
        state.lyricsText != null -> {
            val scroll = rememberScrollState()
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.primary,
                    fontWeight = FontWeight.Bold,
                )
                state.lyricsText!!.split('\n').forEach { line ->
                    val trimmed = line.trim()
                    if (trimmed.isEmpty()) {
                        Spacer(Modifier.height(4.dp))
                    } else {
                        Text(
                            text = trimmed,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                            textAlign = TextAlign.Center,
                            lineHeight = MaterialTheme.typography.titleLarge.lineHeight * 1.15f,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                GhostButton(text = "Reload lyrics", onClick = { controller.loadLyrics(song) })
            }
        }
        songsInstrumentalMessage(song) -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Instrumental track", style = MaterialTheme.typography.titleMedium, color = palette.textSecondary)
        }
        else -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingBox(label = "Preparing lyrics…")
        }
    }
}

private fun songsInstrumentalMessage(@Suppress("UNUSED_PARAMETER") song: SongItem): Boolean = false

@Composable
private fun QueueTab(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Queue",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${state.queue.size} songs",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                )
            }
        }
        if (state.queue.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = "Queue is empty",
                    message = "Play a song or playlist to fill your queue.",
                )
            }
        }
        itemsIndexed(state.queue, key = { index, song -> "queue-$index-${song.id}" }) { index, song ->
            val current = index == state.queueIndex
            SongRow(
                song = song,
                controller = controller,
                index = index,
                showAlbum = false,
                onClick = { controller.jumpToQueueItem(index) },
                onRemove = { controller.removeFromQueue(index) },
                modifier = if (current) {
                    Modifier.background(palette.primary.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                } else Modifier,
            )
        }
        if (state.queue.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    GhostButton(
                        text = "Clear queue",
                        icon = Icons.Rounded.Delete,
                        tint = palette.error,
                        onClick = { controller.clearQueue() },
                    )
                }
            }
        }
    }
}

@Composable
private fun RelatedTab(controller: AppController, song: SongItem) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val suggestions = remember(song.id, state.library.likedSongs, state.history.entries.size) {
        val fromHistory = state.history.entries.map {
            SongItem(
                id = it.videoId,
                title = it.title,
                artists = listOf(re.muwmix.yuma.innertube.models.Artist(it.artist.ifBlank { "Unknown artist" }, null)),
                album = it.album?.let { a -> re.muwmix.yuma.innertube.models.Album(a, "") },
                duration = (it.durationMs / 1000L).toInt().takeIf { d -> d > 0 },
                thumbnail = it.thumbnail.orEmpty(),
            )
        }
        (state.likedSongs + fromHistory)
            .distinctBy { it.id }
            .filterNot { it.id == song.id }
            .take(20)
    }
    if (suggestions.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = Icons.Rounded.AutoAwesome,
                title = "No suggestions yet",
                message = "Like songs and listen more — Yuma will build recommendations from your library and history here.",
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item {
            Text(
                "Picked from your library",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
        itemsIndexed(suggestions, key = { index, s -> "related-$index-${s.id}" }) { index, item ->
            SongRow(
                song = item,
                controller = controller,
                showAlbum = false,
                onClick = { controller.playSongs(suggestions, index) },
            )
        }
    }
}

@Composable
private fun FullTransportBar(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val duration = state.durationSec.takeIf { it > 0.5 }
        ?: (state.currentSong?.duration?.toDouble() ?: 0.0)
    val sliderMax = duration.coerceAtLeast(1.0)
    var dragValue by remember(state.currentSong?.id) { mutableStateOf<Float?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(palette.surface.copy(alpha = 0.88f))
            .border(1.dp, palette.divider, RoundedCornerShape(24.dp))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                Fmt.duration(dragValue?.roundToInt() ?: state.positionSec.roundToInt()),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
            Slider(
                value = (dragValue ?: state.positionSec.toFloat()).coerceIn(0f, sliderMax.toFloat()),
                onValueChange = { dragValue = it },
                onValueChangeFinished = {
                    dragValue?.let { controller.seekTo(it.toDouble()) }
                    dragValue = null
                },
                valueRange = 0f..sliderMax.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = palette.textPrimary,
                    activeTrackColor = palette.primary,
                    inactiveTrackColor = palette.surfaceHigher,
                ),
                modifier = Modifier.weight(1f),
            )
            Text(
                if (duration > 0.5) Fmt.duration(duration.roundToInt()) else "--:--",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                MiniTransportButton(
                    icon = Icons.Rounded.Shuffle,
                    active = state.settings.shuffle,
                    description = "Shuffle",
                    onClick = { controller.toggleShuffle() },
                )
                MiniTransportButton(
                    icon = when (state.settings.repeatMode) {
                        "one" -> Icons.Rounded.RepeatOne
                        else -> Icons.Rounded.Repeat
                    },
                    active = state.settings.repeatMode != "off",
                    description = "Repeat",
                    onClick = { controller.cycleRepeat() },
                )
                Text(
                    when (state.settings.repeatMode) {
                        "one" -> "Repeat one"
                        "all" -> "Repeat all"
                        else -> "Repeat off"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                CircleIconButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    onClick = { controller.previous() },
                    size = 46.dp,
                    iconSize = 26.dp,
                    background = palette.surfaceHigh,
                )
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(palette.gradientPrimary)
                        .clickable(enabled = !state.isLoading) { controller.togglePlayPause() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isLoading) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 3.dp,
                            color = Color.White,
                        )
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                CircleIconButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    onClick = { controller.next() },
                    size = 46.dp,
                    iconSize = 26.dp,
                    background = palette.surfaceHigh,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            ) {
                Spacer(Modifier.weight(1f))
                MiniTransportButton(
                    icon = if (state.settings.volume == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    description = "Mute",
                    onClick = { controller.setVolume(if (state.settings.volume == 0) 100 else 0) },
                )
                Slider(
                    value = state.settings.volume.toFloat(),
                    onValueChange = { controller.setVolume(it.roundToInt()) },
                    valueRange = 0f..130f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.textPrimary,
                        activeTrackColor = palette.secondary,
                        inactiveTrackColor = palette.surfaceHigher,
                    ),
                    modifier = Modifier.width(130.dp).height(22.dp),
                )
                Text(
                    "${state.settings.volume}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    modifier = Modifier.width(38.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerPanel(controller: AppController, modifier: Modifier = Modifier) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val eq = state.settings.equalizer

    fun update(transform: (EqualizerSettings) -> EqualizerSettings) {
        controller.updateEqualizer(transform(eq))
    }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Equalizer", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                Text(
                    if (eq.enabled) "Applied to mpv playback in real time" else "Enable to process your music",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            Switch(
                checked = eq.enabled,
                onCheckedChange = { checked -> update { it.copy(enabled = checked) } },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = palette.onPrimary,
                    checkedTrackColor = palette.primary,
                    uncheckedThumbColor = palette.textTertiary,
                    uncheckedTrackColor = palette.surfaceHigher,
                ),
            )
        }

        // Presets
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            EqualizerSettings.PRESETS.forEach { preset ->
                YumaChip(
                    label = preset.name,
                    selected = eq.presetId == preset.id,
                    onClick = {
                        update {
                            it.copy(
                                enabled = true,
                                presetId = preset.id,
                                bands = preset.bands,
                                bassBoost = preset.bassBoost,
                                preamp = preset.preamp,
                            )
                        }
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EqualizerSliderRow(
                    label = "Bass boost",
                    value = eq.bassBoost,
                    range = -12f..12f,
                    onChange = { value -> update { it.copy(bassBoost = value, presetId = "custom") } },
                )
                EqualizerSliderRow(
                    label = "Preamp",
                    value = eq.preamp,
                    range = -12f..12f,
                    onChange = { value -> update { it.copy(preamp = value, presetId = "custom") } },
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Limiter", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        Text("Prevent clipping when boosting", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                    }
                    Switch(
                        checked = eq.limiter,
                        onCheckedChange = { checked -> update { it.copy(limiter = checked) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.onPrimary,
                            checkedTrackColor = palette.primary,
                            uncheckedThumbColor = palette.textTertiary,
                            uncheckedTrackColor = palette.surfaceHigher,
                        ),
                    )
                }
                Row(modifier = Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(
                        text = "Reset",
                        onClick = {
                            val flat = EqualizerSettings.PRESETS.first()
                            update {
                                it.copy(
                                    presetId = flat.id,
                                    bands = flat.bands,
                                    bassBoost = flat.bassBoost,
                                    preamp = flat.preamp,
                                )
                            }
                        },
                    )
                    GhostButton(
                        text = "Reload",
                        onClick = { controller.reapplyEqualizer() },
                    )
                }
            }
            Column(modifier = Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                EqualizerSettings.BAND_FREQUENCIES.forEachIndexed { index, freq ->
                    val value = eq.bands.getOrElse(index) { 0f }
                    EqualizerSliderRow(
                        label = if (freq >= 1000) "${freq / 1000}k" else "$freq",
                        value = value,
                        range = -12f..12f,
                        onChange = { newValue ->
                            val bands = eq.bands.toMutableList()
                            while (bands.size <= index) bands.add(0f)
                            while (bands.size < EqualizerSettings.BAND_FREQUENCIES.size) bands.add(0f)
                            bands[index] = newValue
                            update { it.copy(bands = bands, presetId = "custom") }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun EqualizerSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val palette = LocalYumaPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary,
            modifier = Modifier.width(62.dp),
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { raw ->
                val rounded = (raw * 2f).roundToInt() / 2f
                onChange(rounded)
            },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = palette.textPrimary,
                activeTrackColor = palette.primary,
                inactiveTrackColor = palette.surfaceHigher,
            ),
            modifier = Modifier.weight(1f).height(20.dp),
        )
        Text(
            text = String.format(java.util.Locale.US, "%+.1f dB", value),
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
            modifier = Modifier.width(58.dp),
        )
    }
}
