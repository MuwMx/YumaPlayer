/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.WatchEndpoint
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.RevealSeenState
import re.muwmix.yuma.ui.component.YumaTrackRow
import re.muwmix.yuma.ui.component.YumaTrackRowStyle
import re.muwmix.yuma.ui.component.revealOnAppear
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.YouTubeSongMenu
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaInPixelGroup
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.yumaPixelGroupContainer
import re.muwmix.yuma.ui.theme.yumaSegmentPosition
import re.muwmix.yuma.utils.joinByBullet
import re.muwmix.yuma.utils.makeTimeString

private const val REMOTE_SONG_PAGE_SIZE = 4

@Composable
fun HomeCompactRemoteSongList(
    songs: List<SongItem>,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    modifier: Modifier = Modifier,
    revealSeenState: RevealSeenState? = null,
    revealKeyPrefix: String = "compact_remote_songs",
) {
    val pages = remember(songs) { songs.chunked(REMOTE_SONG_PAGE_SIZE) }
    if (pages.isEmpty()) return

    if (pages.size == 1) {
        HomeCompactRemoteSongPage(
            pageSongs = pages.first(),
            pageIndex = 0,
            mediaMetadata = mediaMetadata,
            isPlaying = isPlaying,
            navController = navController,
            playerConnection = playerConnection,
            menuState = menuState,
            revealSeenState = revealSeenState,
            revealKeyPrefix = revealKeyPrefix,
            modifier =
                modifier
                    .fillMaxWidth()
                    .padding(horizontal = HomeLayoutConfig.shelfHorizontalPadding),
        )
        return
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(start = 16.dp, end = 40.dp),
        pageSpacing = 12.dp,
        verticalAlignment = Alignment.Top,
        modifier = modifier.fillMaxWidth(),
    ) { pageIndex ->
        HomeCompactRemoteSongPage(
            pageSongs = pages[pageIndex],
            pageIndex = pageIndex,
            mediaMetadata = mediaMetadata,
            isPlaying = isPlaying,
            navController = navController,
            playerConnection = playerConnection,
            menuState = menuState,
            revealSeenState = revealSeenState,
            revealKeyPrefix = revealKeyPrefix,
        )
    }
}

@Composable
private fun HomeCompactRemoteSongPage(
    pageSongs: List<SongItem>,
    pageIndex: Int,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    revealSeenState: RevealSeenState?,
    revealKeyPrefix: String,
    modifier: Modifier = Modifier,
) {
    val count = pageSongs.size
    val context = LocalContext.current
    val haptics = rememberYumaHaptics()
    val tokens = LocalYumaDesignTokens.current
    val colors = LocalYumaColors.current
    val groupCornerDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)

    val groupSurfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val parentSurfaceColor = LocalYumaSurfaceColor.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                bottom = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 4.dp else 0.dp,
                end = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp,
            )
            .yumaPixelGroupContainer(
                backgroundColor = groupSurfaceColor,
                borderColor = colors.glassBorder,
                cornerRadiusDp = groupCornerDp,
                tokens = tokens,
            ),
        verticalArrangement = Arrangement.spacedBy(if (tokens.pixelCornersEnabled) 0.dp else SettingsDimensions.SegmentGap),
    ) {
        CompositionLocalProvider(
            LocalYumaInPixelGroup provides tokens.pixelCornersEnabled,
            LocalYumaSurfaceColor provides if (tokens.pixelCornersEnabled) groupSurfaceColor else parentSurfaceColor,
        ) {
        pageSongs.forEachIndexed { index, song ->
            val globalIndex = pageIndex * REMOTE_SONG_PAGE_SIZE + index
            val durationMs = (song.duration ?: 0) * 1000L
            val subtitle =
                joinByBullet(
                    song.artists.joinToString { it.name },
                    makeTimeString(durationMs, context),
                )
            val openMenu = {
                haptics.longPress()
                menuState.show {
                    YouTubeSongMenu(
                        song = song,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
                }
            }
            val itemModifier =
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (revealSeenState != null) {
                            Modifier.revealOnAppear(
                                key = "${revealKeyPrefix}_${song.id}_$globalIndex",
                                seenState = revealSeenState,
                                delayMillis = minOf(index, 4) * 60,
                            )
                        } else {
                            Modifier
                        },
                    )

            YumaTrackRow(
                title = song.title,
                subtitle = subtitle,
                thumbnailUrl = song.thumbnail,
                durationMs = durationMs,
                isExplicit = song.explicit,
                onClick = {
                    playerConnection.playQueue(
                        YouTubeQueue(
                            song.endpoint ?: WatchEndpoint(videoId = song.id),
                            song.toMediaMetadata(),
                        ),
                    )
                },
                onLongClick = openMenu,
                onMenuClick = openMenu,
                style = YumaTrackRowStyle.Segmented,
                segmentPosition = yumaSegmentPosition(index, count),
                segmentIndex = index,
                segmentCount = count,
                isActive = song.id == mediaMetadata()?.id,
                isPlaying = isPlaying(),
                modifier = itemModifier,
            )
        }
        }
    }
}
