// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.ui.AspectRatioFrameLayout
import coil3.compose.AsyncImage
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.Month
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.component.BlurEffectCache
import moe.rukamori.archivetune.ui.player.canvas.ui.CanvasArtworkPlayer
import moe.rukamori.archivetune.ui.theme.AppFontFamily
import moe.rukamori.archivetune.ui.utils.resize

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

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topInsetDp, bottom = bottomInsetDp + 16.dp, start = 36.dp, end = 36.dp)
            .slideAway { anim.exit.value },
    ) {
        RecapSpotlightCard(
            coverUrl = repeat.song.thumbnailUrl,
            title = repeat.song.title,
            subtitle = repeat.song.artistName,
            modifier = Modifier
                .fillMaxSize()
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
// The bill

private val Paper = Color(0xFFEEECE6)
private val Ink = Color(0xFF1B1B1B)
private val ReceiptMono =
    TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 17.sp, color = Ink, textAlign = TextAlign.Center)

/** Paper torn in a zigzag at the top and the bottom. */
private object ZigzagShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val tooth = with(density) { 44.dp.toPx() }
        val depth = with(density) { 18.dp.toPx() }
        val teeth = (size.width / tooth).roundToInt().coerceAtLeast(3)
        val step = size.width / teeth
        val path =
            Path().apply {
                moveTo(0f, depth)
                for (i in 0 until teeth) {
                    lineTo(i * step + step / 2f, 0f)
                    lineTo((i + 1) * step, depth)
                }
                lineTo(size.width, size.height - depth)
                for (i in teeth downTo 1) {
                    lineTo(i * step - step / 2f, size.height)
                    lineTo((i - 1) * step, size.height - depth)
                }
                close()
            }
        return Outline.Generic(path)
    }
}

@Composable
internal fun ReceiptPage(
    s: StoryState,
    data: RecapStoryData,
) {
    val geo = s.geo
    val anim = s.pages[P_RECEIPT]
    val density = LocalDensity.current

    Text(
        stringResource(R.string.rc_story_bill),
        style = recapBold(30f),
        modifier = Modifier
            .fillMaxWidth()
            .at(0f, geo.top + geo.dp(82f))
            .padding(horizontal = 36.dp)
            .lineMotion(anim, 0, 2, riseDp = 20f, exitToDp = 0f),
    )
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .at(0f, geo.fy(220f))
                .height(with(density) { (geo.height - geo.fy(220f)).toDp() })
                .graphicsLayer {
                    val e = easeOutBack(anim.enter.value.coerceIn(0f, 1f), 0.9f)
                    translationY =
                        (1f - e) * size.height + easeInCubic(anim.exit.value) * size.height * 1.1f
                },
    ) {
        Box(modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())) {
            Receipt(
                data = data,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 27.dp, end = 27.dp, top = 6.dp, bottom = 120.dp),
            )
        }
    }
}

@Composable
private fun Receipt(
    data: RecapStoryData,
    modifier: Modifier,
    maxItems: Int = 10,
) {
    val now = remember { LocalDateTime.now() }
    val dashes = "-".repeat(64)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(Paper, ZigzagShape)
                .padding(horizontal = 26.dp, vertical = 36.dp),
    ) {
        ReceiptLine(dashes)
        ReceiptLine("YUMA")
        ReceiptLine(stringResource(R.string.rc_story_receipt_recap, data.monthName))
        ReceiptLine(
            stringResource(
                R.string.rc_story_receipt_printed,
                now.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                now.format(DateTimeFormatter.ofPattern("HH:mm")),
            ),
        )
        ReceiptLine(dashes)
        Spacer(Modifier.height(16.dp))
        ReceiptHeading(stringResource(R.string.rc_story_receipt_top_artist))
        data.artists.take(maxItems).forEachIndexed { i, a ->
            ReceiptItem(a.thumbnailUrl, CircleShape, "${i + 1}x ${a.name}", formatReceiptDuration(a.playTimeMs))
        }
        Spacer(Modifier.height(16.dp))
        ReceiptHeading(stringResource(R.string.rc_story_receipt_top_music))
        data.songs.take(maxItems).forEachIndexed { i, song ->
            ReceiptItem(song.thumbnailUrl, RoundedCornerShape(5.dp), "${i + 1}x ${song.title}", formatReceiptDuration(song.playTimeMs))
        }
        if (data.genres.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            ReceiptHeading(stringResource(R.string.rc_story_receipt_top_genres))
            data.genres.take(5).forEachIndexed { i, genre ->
                val pct = (genre.fraction * 100f).roundToInt().coerceAtLeast(1)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    Text(
                        "${i + 1}x ${genre.name}",
                        style = recapBold(13.5f, tracking = -0.2f).copy(color = Color(0xFF3A3A3A)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "- $pct%",
                        style = recapBold(13.5f, tracking = -0.2f).copy(color = Color(0xFF3A3A3A)),
                    )
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        Text(
            stringResource(R.string.rc_story_receipt_total, formatHoursMinutes(data.stats.totalMs)),
            style = ReceiptMono.copy(textAlign = TextAlign.Start),
        )
        Text(
            stringResource(R.string.rc_story_receipt_counts, data.stats.plays, data.stats.songCount, data.stats.artistCount),
            style = ReceiptMono.copy(textAlign = TextAlign.Start, color = Ink.copy(alpha = 0.6f)),
        )
        Spacer(Modifier.height(10.dp))
        ReceiptLine(dashes)
        ReceiptLine(stringResource(R.string.rc_story_receipt_end))
        ReceiptLine(dashes)
    }
}

@Composable
private fun ReceiptLine(text: String) {
    Text(text, style = ReceiptMono, maxLines = 1, overflow = TextOverflow.Clip, softWrap = false, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun ReceiptHeading(text: String) {
    Text(text, style = recapBold(18f).copy(color = Ink), modifier = Modifier.padding(bottom = 10.dp))
}

@Composable
private fun ReceiptItem(
    url: String?,
    shape: Shape,
    title: String,
    value: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        AsyncImage(
            model = url?.resize(96, 96),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            placeholder = ColorPainter(Color(0xFFE53935)),
            error = ColorPainter(Color(0xFFE53935)),
            modifier = Modifier
                .size(18.dp)
                .clip(shape),
        )
        Text(
            title,
            style = recapBold(13.5f, tracking = -0.2f).copy(color = Color(0xFF3A3A3A)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text("- $value", style = recapBold(13.5f, tracking = -0.2f).copy(color = Color(0xFF3A3A3A)))
    }
}

// ---------------------------------------------------------------------------------------------

@Composable
internal fun EndPage(
    s: StoryState,
    data: RecapStoryData,
    time: RecapTime,
) {
    val anim = s.pages[P_END]
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 3 })
    val layer0 = rememberGraphicsLayer()
    val layer1 = rememberGraphicsLayer()
    val layer2 = rememberGraphicsLayer()
    val layers = remember(layer0, layer1, layer2) { listOf(layer0, layer1, layer2) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 58.dp)
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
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
        Spacer(Modifier.height(14.dp))
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 24.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .lineMotion(anim, 1, 4, exitToDp = 0f),
        ) { pageIndex ->
            val cardLayer = layers[pageIndex]
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        cardLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(cardLayer)
                    },
            ) {
                when (pageIndex) {
                    0 -> Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Receipt(data = data, modifier = Modifier.fillMaxWidth(), maxItems = 5)
                    }
                    1 -> TopSummaryShareCard(s, data)
                    else -> TopTrackSpotlightCard(s, data)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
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
        Spacer(Modifier.height(12.dp))
        SharePillButton(
            onClick = {
                scope.launch {
                    shareRecapGraphicsLayer(context, layers[pagerState.currentPage], data.stats.range.year)
                }
            },
            modifier = Modifier.lineMotion(anim, 2, 4, exitToDp = 0f),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.rc_story_tap_finish),
            style = MonoHint.copy(fontSize = 15.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.lineMotion(anim, 3, 4, exitToDp = 0f),
        )
    }
}

@Composable
private fun TopSummaryShareCard(
    s: StoryState,
    data: RecapStoryData,
) {
    val palette = remember(s.paletteTo) { s.paletteTo }
    val totalMinutes = (data.stats.totalMs / 60_000L).coerceAtLeast(0L)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(palette.c0, palette.c2, StoryDark)))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "YUMA · ${data.monthName.uppercase()}",
                style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.72f)),
            )
            Text(
                stringResource(R.string.rc_story_card_total_minutes, totalMinutes),
                style = recapBold(16f),
            )
        }
        Text(
            stringResource(R.string.rc_story_card_top_artists),
            style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f)),
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            data.artists.take(5).forEachIndexed { idx, artist ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("${idx + 1}", style = recapBold(13f).copy(color = Color.White.copy(alpha = 0.6f)))
                    Picture(url = artist.thumbnailUrl, size = 96, shape = CircleShape, modifier = Modifier.size(24.dp))
                    Text(
                        artist.name,
                        style = recapBold(14f, lineHeight = 16f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Text(
            stringResource(R.string.rc_story_card_top_songs),
            style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f)),
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            data.songs.take(5).forEachIndexed { idx, song ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("${idx + 1}", style = recapBold(13f).copy(color = Color.White.copy(alpha = 0.6f)))
                    Picture(url = song.thumbnailUrl, size = 96, shape = RoundedCornerShape(6.dp), modifier = Modifier.size(24.dp))
                    Text(
                        song.title,
                        style = recapBold(14f, lineHeight = 16f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TopTrackSpotlightCard(
    s: StoryState,
    data: RecapStoryData,
) {
    val palette = remember(s.paletteTo) { s.paletteTo }
    val song = data.heroSong
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(palette.c1, palette.c2, StoryDark)))
            .padding(24.dp),
    ) {
        Text(
            stringResource(R.string.rc_story_card_number_one, data.monthName.uppercase()),
            style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.78f)),
        )
        if (song != null) {
            Picture(
                url = song.thumbnailUrl,
                size = 544,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.size(168.dp),
            )
            Text(
                song.title,
                style = recapBold(24f, lineHeight = 28f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artistName,
                style = recapBold(16f).copy(color = Color.White.copy(alpha = 0.75f)),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${pluralStringResource(R.plurals.rc_story_plays, song.plays, song.plays)} · ${formatHoursMinutes(song.playTimeMs)}",
                style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f)),
            )
        }
        Text(
            "YUMA · ${data.name}",
            style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f)),
        )
    }
}