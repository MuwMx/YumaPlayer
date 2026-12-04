// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.foundation.background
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.rukamori.archivetune.R

@Composable
internal fun AlbumsDeckPage(
    s: StoryState,
    data: RecapStoryData,
    bottomInsetDp: Dp = 0.dp,
    onPreviewSong: (String?) -> Unit,
    onPrebufferSongs: (List<String>) -> Unit = {},
    onSelectPalette: (RecapPalette?) -> Unit = {},
) {
    val albums = remember(data.stats.topAlbums) { data.stats.topAlbums.take(5) }
    if (albums.isEmpty()) return
    val geo = s.geo
    val anim = s.pages[P_ALBUMS]
    val drag = { s.dragX }
    val pagerState = rememberPagerState(pageCount = { albums.size })
    val n = 3

    LaunchedEffect(pagerState.isScrollInProgress) {
        s.isInteracting = pagerState.isScrollInProgress
    }
    DisposableEffect(Unit) {
        onDispose { s.isInteracting = false }
    }

    LaunchedEffect(pagerState.currentPage, albums, data.coverPalettes) {
        val current = pagerState.currentPage
        val album = albums.getOrNull(current)
        onPreviewSong(album?.previewSong?.id)
        onSelectPalette(album?.thumbnailUrl?.let { data.coverPalettes[it] })
        val upcoming = (current..minOf(current + 2, albums.lastIndex))
            .mapNotNull { albums.getOrNull(it)?.previewSong?.id }
        if (upcoming.isNotEmpty()) {
            onPrebufferSongs(upcoming)
        }
    }

    val topOffsetDp = with(LocalDensity.current) { (geo.top + geo.dp(82f)).toDp() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topOffsetDp, bottom = bottomInsetDp + 12.dp)
            .slideAway { anim.exit.value },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.padding(horizontal = 36.dp)) {
                Text(
                    text = stringResource(R.string.rc_story_albums_label),
                    style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.72f)),
                    modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.rc_story_albums_title),
                    style = recapBold(34f, lineHeight = 36f),
                    modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
                )
            }
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 36.dp),
                pageSpacing = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 14.dp)
                    .lineMotion(anim, 1, n, enterFromDp = 60f, drag = drag),
            ) { idx ->
                val album = albums[idx]
                RecapSpotlightCard(
                    coverUrl = album.thumbnailUrl,
                    title = album.title,
                    subtitle = album.artistName,
                    maxCoverHeight = 250.dp,
                    modifier = Modifier.fillMaxWidth(),
                    header = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                style = MonoHint.copy(fontSize = 14.sp, color = Color.White.copy(alpha = 0.75f)),
                            )
                            Text(
                                text = formatHoursMinutes(album.playTimeMs),
                                style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.72f)),
                            )
                        }
                    },
                    footer = {
                        Text(
                            text = pluralStringResource(R.plurals.rc_story_plays, album.playCount, album.playCount),
                            style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.64f)),
                        )
                    },
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.lineMotion(anim, 2, n, drag = drag),
                ) {
                    albums.indices.forEach { i ->
                        Box(
                            modifier = Modifier
                                .size(if (pagerState.currentPage == i) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (pagerState.currentPage == i) Color.White else Color.White.copy(alpha = 0.3f)),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.rc_story_albums_swipe),
                    style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.56f)),
                    modifier = Modifier.lineMotion(anim, 2, n, drag = drag),
                )
            }
        }
    }
}
