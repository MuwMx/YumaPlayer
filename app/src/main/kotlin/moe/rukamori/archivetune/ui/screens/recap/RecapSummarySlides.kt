// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.foundation.background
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
    val topInsetDp = with(LocalDensity.current) { (geo.top + geo.dp(88f)).toDp() }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topInsetDp, bottom = bottomInsetDp + 16.dp, start = 36.dp, end = 36.dp)
            .slideAway { anim.exit.value },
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
            header = {
                Text(
                    stringResource(R.string.rc_story_repeat_label),
                    style = MonoHint.copy(fontSize = 15.sp, color = Color.White.copy(alpha = 0.72f)),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.lineMotion(anim, 0, n, exitToDp = 0f),
                )
            },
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

@Composable
internal fun DiscoveriesPage(
    s: StoryState,
    data: RecapStoryData,
) {
    val geo = s.geo
    val anim = s.pages[P_DISCOVERIES]
    val drag = { s.dragX }
    val stats = data.stats
    val topNew = stats.newSongs.take(5)
    val n = 2 + topNew.size

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .at(0f, geo.top + geo.dp(92f))
            .padding(horizontal = 36.dp),
    ) {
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
        Spacer(Modifier.height(24.dp))
        topNew.forEachIndexed { index, song ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp)
                    .lineMotion(anim, 2 + index, n, enterFromDp = 60f, drag = drag),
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
                        0 -> VinylSummaryShareCard(s, data)
                        1 -> TopMomentsShareCard(s, data)
                        else -> TopTrackSpotlightCard(s, data)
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
        SharePillButton(
            onClick = {
                scope.launch {
                    shareRecapGraphicsLayer(context, layers[pagerState.currentPage], data.stats.range.year)
                }
            },
            modifier = Modifier.lineMotion(anim, 2, 4, exitToDp = 0f),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.rc_story_tap_finish),
            style = MonoHint.copy(fontSize = 15.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.lineMotion(anim, 3, 4, exitToDp = 0f),
        )
    }
}
