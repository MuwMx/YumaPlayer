// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.R

// ---------------------------------------------------------------------------------------------
// Obsession & Discoveries

@Composable
internal fun RepeatPage(
    s: StoryState,
    data: RecapStoryData,
    bottomInsetDp: Dp = 0.dp,
) {
    val repeat = data.stats.repeat ?: return
    val geo = s.geo
    val anim = s.pages[P_REPEAT]
    val drag = { s.dragX }
    val n = 4
    val topOffsetDp = with(LocalDensity.current) { (geo.top + geo.dp(74f)).toDp() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topOffsetDp, bottom = bottomInsetDp + 16.dp, start = 36.dp, end = 36.dp)
            .slideAway { anim.exit.value },
    ) {
        Column(modifier = Modifier.lineMotion(anim, 0, n, drag = drag, exitToDp = 0f)) {
            Text(
                stringResource(R.string.rc_story_repeat_label),
                style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.72f)),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.rc_story_repeat_title),
                style = recapBold(34f, lineHeight = 36f),
            )
        }
        Spacer(Modifier.height(14.dp))
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val coverCap = (maxHeight * 0.42f).coerceIn(180.dp, 280.dp)
            RecapSpotlightCard(
                coverUrl = repeat.song.thumbnailUrl,
                title = repeat.song.title,
                subtitle = repeat.song.artistName,
                maxCoverHeight = coverCap,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = drag() },
                coverModifier = Modifier.lineMotion(anim, 1, n, exitToDp = 0f),
                titleModifier = Modifier.lineMotion(anim, 2, n, exitToDp = 0f),
                subtitleModifier = Modifier.lineMotion(anim, 2, n, exitToDp = 0f),
                titleAlignment = TextAlign.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                footer = {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.lineMotion(anim, 3, n, exitToDp = 0f),
                    ) {
                        OdometerText("${repeat.plays}", recapBold(44f), progress = { stagger(anim.enter.value, 3, n) })
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(R.string.rc_story_repeat_plays_on, DateLong.format(repeat.date)),
                            style = recapBold(16f, lineHeight = 20f).copy(color = Color.White.copy(alpha = 0.8f)),
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                },
            )
        }
    }
}

@Composable
internal fun DiscoveriesPage(
    s: StoryState,
    data: RecapStoryData,
) {
    val geo = s.geo
    val anim = s.pages[P_DISCOVERIES]
    val drag = { s.dragX }
    val stats = data.stats
    val top3Ids = remember(data.songs) { data.songs.take(3).mapTo(HashSet()) { it.id } }
    val topNew = remember(stats.newSongs, top3Ids) {
        val nonTop3 = stats.newSongs.filter { it.id !in top3Ids }
        if (nonTop3.size >= 4) {
            nonTop3.take(4)
        } else {
            (nonTop3 + stats.newSongs.filter { it.id in top3Ids }).take(4)
        }
    }
    val stripSongs = remember(stats.newSongs) {
        stats.newSongs.filter { !it.thumbnailUrl.isNullOrBlank() }.ifEmpty { stats.newSongs }
    }
    val n = 3 + topNew.size

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .at(0f, geo.top + geo.dp(92f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 36.dp)) {
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.lineMotion(anim, 0, n, drag = drag)) {
                OdometerText("${stats.newSongCount}", recapBold(60f), progress = { stagger(anim.enter.value, 0, n) })
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.rc_story_discoveries_title),
                    style = recapBold(22f, lineHeight = 24f),
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.rc_story_discoveries_time, formatHoursMinutes(stats.newMs)),
                style = recapBold(18f).copy(color = Color.White.copy(alpha = 0.72f)),
                modifier = Modifier.lineMotion(anim, 1, n, drag = drag),
            )
        }
        if (stripSongs.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            DiscoveriesCoverMarquee(
                songs = stripSongs,
                modifier = Modifier
                    .fillMaxWidth()
                    .lineMotion(anim, 2, n, enterFromDp = 40f, drag = drag),
            )
        }
        Spacer(Modifier.height(18.dp))
        Column(modifier = Modifier.padding(horizontal = 36.dp)) {
            topNew.forEachIndexed { index, song ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .lineMotion(anim, 3 + index, n, enterFromDp = 60f, drag = drag),
                ) {
                    Picture(
                        url = song.thumbnailUrl,
                        size = 160,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(56.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            song.title,
                            style = recapBold(18f, lineHeight = 21f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            song.artistName,
                            style = recapBold(13f, lineHeight = 16f).copy(color = Color.White.copy(alpha = 0.68f)),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        formatReceiptDuration(song.playTimeMs),
                        style = recapBold(14f).copy(color = Color.White.copy(alpha = 0.72f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoveriesCoverMarquee(
    songs: List<RecapSong>,
    modifier: Modifier = Modifier,
) {
    val itemSize = 54.dp
    val itemSpacing = 10.dp
    val density = LocalDensity.current
    val itemPitchPx = with(density) { (itemSize + itemSpacing).toPx() }
    val cyclePx = (songs.size * itemPitchPx).coerceAtLeast(1f)
    val durationMs = (songs.size * 1800).coerceIn(6000, 32000)
    val transition = rememberInfiniteTransition(label = "discoveriesMarquee")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "discoveriesMarqueeOffset",
    )

    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        val copies = ((constraints.maxWidth / cyclePx).toInt() + 2).coerceAtLeast(2)
        Row(
            horizontalArrangement = Arrangement.spacedBy(itemSpacing),
            modifier = Modifier
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .graphicsLayer { translationX = -progress * cyclePx },
        ) {
            repeat(copies) {
                songs.forEach { song ->
                    Picture(
                        url = song.thumbnailUrl,
                        size = 160,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(itemSize),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// End summary carousel & Yuma Vinyl Edition

@Composable
internal fun EndPage(
    s: StoryState,
    data: RecapStoryData,
) {
    val geo = s.geo
    val anim = s.pages[P_END]
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    var hideProfile by remember { mutableStateOf(false) }
    val layer0 = rememberGraphicsLayer()
    val layer1 = rememberGraphicsLayer()
    val layer2 = rememberGraphicsLayer()
    val layers = remember(layer0, layer1, layer2) { listOf(layer0, layer1, layer2) }
    val topOffsetDp = with(LocalDensity.current) { (geo.top + geo.dp(74f)).toDp() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topOffsetDp)
            .navigationBarsPadding()
            .padding(bottom = 14.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp)
                .lineMotion(anim, 0, 4, exitToDp = 0f),
        ) {
            Text(
                stringResource(R.string.rc_story_there_you_go),
                style = recapBold(22f).copy(color = Color.White.copy(alpha = 0.72f)),
            )
            Text(
                stringResource(R.string.rc_story_thats_your, data.monthName),
                style = recapBold(32f, lineHeight = 35f),
            )
        }
        Spacer(Modifier.height(4.dp))
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 24.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .lineMotion(anim, 1, 4, exitToDp = 0f),
        ) { pageIndex ->
            val cardLayer = layers[pageIndex]
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Box(
                    modifier = Modifier.drawWithContent {
                        cardLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(cardLayer)
                    },
                ) {
                    when (pageIndex) {
                        0 -> VinylSummaryShareCard(s, data, hideProfile = hideProfile)
                        1 -> TopMomentsShareCard(s, data, hideProfile = hideProfile)
                        else -> TopTrackSpotlightCard(s, data, hideProfile = hideProfile)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.lineMotion(anim, 2, 4, exitToDp = 0f),
        ) {
            for (i in 0 until 3) {
                Box(
                    modifier = Modifier
                        .size(if (pagerState.currentPage == i) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (pagerState.currentPage == i) Color.White else Color.White.copy(alpha = 0.3f),
                        ),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.lineMotion(anim, 2, 4, exitToDp = 0f),
        ) {
            SharePillButton(
                onClick = {
                    scope.launch {
                        shareRecapGraphicsLayer(context, layers[pagerState.currentPage], data.stats.range.year)
                    }
                },
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (hideProfile) 0.28f else 0.14f))
                    .clickable { hideProfile = !hideProfile },
            ) {
                Icon(
                    imageVector = if (hideProfile) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = stringResource(
                        if (hideProfile) R.string.rc_story_show_profile else R.string.rc_story_hide_profile,
                    ),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.rc_story_tap_finish),
            style = MonoHint.copy(fontSize = 15.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.lineMotion(anim, 3, 4, exitToDp = 0f),
        )
    }
}
