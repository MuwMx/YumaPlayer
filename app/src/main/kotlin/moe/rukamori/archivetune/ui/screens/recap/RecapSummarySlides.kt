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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.utils.resize
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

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
) {
    val anim = s.pages[P_END]
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 4 })
    val layer0 = rememberGraphicsLayer()
    val layer1 = rememberGraphicsLayer()
    val layer2 = rememberGraphicsLayer()
    val layer3 = rememberGraphicsLayer()
    val layers = remember(layer0, layer1, layer2, layer3) { listOf(layer0, layer1, layer2, layer3) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 52.dp)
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
        Spacer(Modifier.height(10.dp))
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
                    .verticalScroll(rememberScrollState())
                    .drawWithContent {
                        cardLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(cardLayer)
                    },
            ) {
                when (pageIndex) {
                    0 -> Receipt(data = data, modifier = Modifier.fillMaxWidth(), maxItems = 5)
                    1 -> TopSummaryShareCard(s, data)
                    2 -> TopTrackSpotlightCard(s, data)
                    else -> TopMomentsShareCard(s, data)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.lineMotion(anim, 2, 4, exitToDp = 0f),
        ) {
            for (i in 0 until 4) {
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
    val song = data.heroSong
    val palette = remember(song?.thumbnailUrl, data.coverPalettes, s.paletteTo) {
        song?.thumbnailUrl?.let { data.coverPalettes[it] } ?: s.paletteTo
    }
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

@Composable
private fun TopMomentsShareCard(
    s: StoryState,
    data: RecapStoryData,
) {
    val palette = remember(s.paletteTo) { s.paletteTo }
    val heroArtist = data.heroArtist
    val heroSong = data.heroSong
    val topAlbum = data.stats.topAlbums.firstOrNull()
    val topGenre = data.genres.firstOrNull()
    val emptyFallback = stringResource(R.string.rc_story_card_moment_empty)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(palette.c2, palette.c0, StoryDark)))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.rc_story_card_top_moments),
                style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.78f)),
            )
            Text(
                data.monthName.uppercase(),
                style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f)),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MomentTile(
                label = stringResource(R.string.rc_story_card_moment_artist),
                title = heroArtist?.name ?: emptyFallback,
                subtitle = heroArtist?.let { formatHoursMinutes(it.playTimeMs) }.orEmpty(),
                thumbnailUrl = heroArtist?.thumbnailUrl,
                thumbnailShape = CircleShape,
                accentColor = palette.c0,
                fallbackIcon = Icons.Rounded.Person,
                modifier = Modifier.weight(1f),
            )
            MomentTile(
                label = stringResource(R.string.rc_story_card_moment_track),
                title = heroSong?.title ?: emptyFallback,
                subtitle = heroSong?.artistName.orEmpty(),
                thumbnailUrl = heroSong?.thumbnailUrl,
                thumbnailShape = RoundedCornerShape(14.dp),
                accentColor = palette.c1,
                fallbackIcon = Icons.Rounded.MusicNote,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MomentTile(
                label = stringResource(R.string.rc_story_card_moment_album),
                title = topAlbum?.title ?: emptyFallback,
                subtitle = topAlbum?.artistName.orEmpty(),
                thumbnailUrl = topAlbum?.thumbnailUrl,
                thumbnailShape = RoundedCornerShape(14.dp),
                accentColor = palette.c2,
                fallbackIcon = Icons.Rounded.Album,
                modifier = Modifier.weight(1f),
            )
            MomentTile(
                label = stringResource(R.string.rc_story_card_moment_genre),
                title = topGenre?.name ?: emptyFallback,
                subtitle = topGenre?.let { "${(it.fraction * 100f).roundToInt()}%" }.orEmpty(),
                thumbnailUrl = topGenre?.thumbnailUrl,
                thumbnailShape = RoundedCornerShape(14.dp),
                accentColor = palette.c1,
                fallbackIcon = Icons.Rounded.GraphicEq,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            "YUMA · ${data.name}",
            style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.55f)),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun MomentTile(
    label: String,
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    thumbnailShape: Shape,
    accentColor: Color,
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .padding(12.dp),
    ) {
        Text(
            label,
            style = MonoHint.copy(fontSize = 10.sp, color = Color.White.copy(alpha = 0.65f)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (thumbnailUrl != null) {
            Picture(
                url = thumbnailUrl,
                size = 160,
                shape = thumbnailShape,
                modifier = Modifier.size(56.dp),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(thumbnailShape)
                    .background(accentColor.copy(alpha = 0.38f)),
            ) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = recapBold(14f, lineHeight = 17f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = recapBold(11.5f, lineHeight = 14f).copy(color = Color.White.copy(alpha = 0.68f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}