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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import java.time.format.TextStyle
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
// Songs: the tilted grid, then "Hear the melody..", then the #1 song

private const val GridTilt = -30f

private const val GridCols = 2
private const val GridRows = 4

@Composable
internal fun SongSequence(
    s: StoryState,
    data: RecapStoryData,
    time: RecapTime,
) {
    val geo = s.geo
    val grid = s.pages[P_SONGS]
    val melody = s.pages[P_MELODY]
    val songPage = s.pages[P_SONG]
    val songs = data.songs
    val hero = data.heroSong ?: return
    val n = songs.size.coerceAtLeast(1)
    val density = LocalDensity.current
    val cover = geo.dp(163f)
    val colPitch = geo.dp(184f)
    val rowPitch = geo.dp(184f)
    val coverDp = with(density) { cover.toDp() }
    val driftPx = geo.dp(150f)
    val cx = geo.width / 2f
    val cy = geo.height / 2f
    val rad = Math.toRadians(GridTilt.toDouble())
    val cosT = cos(rad).toFloat()
    val sinT = sin(rad).toFloat()

    // grid space -> screen, about the screen centre
    fun columnEnter(c: Int): Float = easeOutCubic(stagger(grid.enter.value, c + GridCols, 2 * GridCols + 1, length = 0.7f))

    fun column(c: Int): Float {
        val dir = if (c % 2 == 0) -1f else 1f
        return dir * driftPx * (s.gridDrift.value - 1f) + (1f - columnEnter(c)) * dir * geo.height * 1.3f
    }

    // and the whole grid slides in from the right while the artist page slides off to the left
    fun enterX(c: Int): Float = (1f - columnEnter(c)) * geo.width * 0.9f

    val melodySize = geo.dp(212f)
    val melodyCx = geo.width - geo.dp(42f) - melodySize / 2f
    val melodyCy = geo.fy(229f) + melodySize / 2f
    val songCy = geo.fy(151f) + melodySize / 2f

    Box(modifier = Modifier
        .fillMaxSize()
        .zoomBlurOut { songPage.exit.value }) {
        if (visible(grid)) {
            for (c in -GridCols..GridCols) {
                for (r in -GridRows..GridRows) {
                    if (c == 0 && r == 0) continue
                    val slot = (c + GridCols) * (2 * GridRows + 1) + (r + GridRows)
                    val song = songs[Math.floorMod(slot - (GridCols * (2 * GridRows + 1) + GridRows), n)]
                    key(c, r) {
                        Picture(
                            url = song.thumbnailUrl,
                            size = 360,
                            shape = RoundedCornerShape(26.dp),
                            modifier =
                                Modifier
                                    .requiredSize(coverDp)
                                    .at(0f, 0f)
                                    .graphicsLayer {
                                        val pickEase = easeInOutCubic(s.gridPick.value)
                                        val zoomSpread = 1f + 0.18f * pickEase
                                        val gx = c * colPitch * zoomSpread
                                        val gy =
                                            ((r + if (c % 2 != 0) 0.5f else 0f) * rowPitch + column(
                                                c
                                            )) * zoomSpread
                                        translationX =
                                            cx + gx * cosT - gy * sinT - cover / 2f + enterX(c)
                                        translationY = cy + gx * sinT + gy * cosT - cover / 2f
                                        rotationZ = GridTilt
                                        // magnifying zoom: surrounding tiles dim and recede as #1 zooms in
                                        val dist = hypot(c.toFloat(), r.toFloat()) / 5f
                                        val p =
                                            ((s.gridPick.value - (1f - dist) * 0.35f) / 0.65f).coerceIn(
                                                0f,
                                                1f
                                            )
                                        val k = 1f - 0.25f * easeInCubic(p)
                                        scaleX = k
                                        scaleY = k
                                        alpha = (1f - p) * (1f - 0.55f * pickEase)
                                    },
                        )
                    }
                }
            }
            Column(modifier = Modifier
                .at(geo.inset, geo.fy(628f))
                .padding(end = 36.dp)) {
                Text(
                    stringResource(R.string.rc_story_might_recognize),
                    style = recapBold(40f, lineHeight = 42f),
                    modifier = Modifier.lineMotion(grid, 0, 2, enterFromDp = 120f),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.rc_story_which_one),
                    style = recapBold(24f),
                    modifier = Modifier.lineMotion(grid, 1, 2, enterFromDp = 120f),
                )
            }
        }

        if (visible(melody)) {
            Text(
                stringResource(R.string.rc_story_hear_melody),
                style = recapBold(34f, lineHeight = 37f),
                textAlign = TextAlign.End,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .at(0f, geo.top + geo.dp(80f))
                        .padding(end = 42.dp)
                        .lineMotion(melody, 0, 2, enterFromDp = 90f, exitToDp = 60f),
            )
            Text(
                stringResource(R.string.rc_story_title_by, hero.title, hero.artistName),
                style = recapBold(30f, lineHeight = 34f),
                textAlign = TextAlign.End,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .at(0f, melodyCy + melodySize / 2f + geo.dp(18f))
                        .padding(start = 60.dp, end = 42.dp)
                        .lineMotion(melody, 1, 2, enterFromDp = 90f, exitToDp = 60f),
            )
        }

        if (visible(songPage)) SongReveal(s, hero, songPage, melodyCx, songCy, melodySize, time, isYear = data.stats.range.kind == StatsRange.Kind.Year)

        // the hero cover: picked from the grid, then the melody cover, then up to the song page
        Picture(
            url = hero.thumbnailUrl,
            size = 544,
            shape = RoundedCornerShape(30.dp),
            modifier =
                Modifier
                    .requiredSize(with(density) { melodySize.toDp() })
                    .at(0f, 0f)
                    .graphicsLayer {
                        val m = s.heroCover.value
                        val u = s.heroCoverUp.value
                        val gy = column(0)
                        val gridCx = cx - gy * sinT
                        val gridCy = cy + gy * cosT
                        val pickZoom = 1f + 0.28f * easeOutCubic(s.gridPick.value)
                        val size = lerpF(cover * pickZoom, melodySize, m)
                        val x = lerpF(gridCx, melodyCx, m)
                        val y = lerpF(lerpF(gridCy, melodyCy, m), songCy, u)
                        translationX = x - melodySize / 2f + enterX(0) * (1f - m)
                        translationY = y - melodySize / 2f
                        scaleX = size / melodySize
                        scaleY = size / melodySize
                        rotationZ = GridTilt * (1f - m)
                        alpha = easeOutCubic(
                            stagger(
                                grid.enter.value,
                                GridCols,
                                2 * GridCols + 1,
                                length = 0.7f
                            )
                        )
                    },
        )
    }
}

@Composable
private fun SongReveal(
    s: StoryState,
    hero: RecapSong,
    anim: PageAnim,
    coverCx: Float,
    coverCy: Float,
    coverSize: Float,
    time: RecapTime,
    isYear: Boolean,
) {
    val geo = s.geo
    val density = LocalDensity.current
    val drag = { s.dragX }
    val n = 4
    val discD = geo.dp(160f)
    val discEndCx = geo.dp(47f) + discD / 2f
    val discEndCy = geo.fy(176f) + discD / 2f
    // the artist slides out from behind the cover (it's composed first, so it sits underneath)
    Picture(
        url = hero.artistThumbnailUrl ?: hero.thumbnailUrl,
        size = 400,
        shape = CircleShape,
        modifier =
            Modifier
                .requiredSize(with(density) { discD.toDp() })
                .at(0f, 0f)
                .graphicsLayer {
                    val e = easeOutCubic(stagger(anim.enter.value, 0, n, length = 0.6f))
                    translationX = lerpF(coverCx, discEndCx, e) - discD / 2f + drag()
                    translationY = lerpF(coverCy, discEndCy, e) - discD / 2f
                    val k = 0.75f + 0.25f * e
                    scaleX = k
                    scaleY = k
                    alpha = (e * 3f).coerceAtMost(1f) * 0.9f
                },
    )
    Text(
        stringResource(R.string.rc_story_title_by, hero.title, hero.artistName),
        style = recapBold(22f, lineHeight = 26f),
        textAlign = TextAlign.End,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .fillMaxWidth()
                .at(0f, coverCy + coverSize / 2f + geo.dp(14f))
                .padding(start = 80.dp, end = 42.dp)
                .lineMotion(anim, 1, n, enterFromDp = -60f, drag = drag),
    )
    Column(modifier = Modifier
        .at(geo.dp(33f), geo.fy(456f))
        .padding(end = 36.dp)) {
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.lineMotion(anim, 2, n, drag = drag)) {
            OdometerText("${hero.plays}", recapBold(46f), progress = { stagger(anim.enter.value, 2, n) })
            Text(" " + stringResource(R.string.rc_story_plays_bang), style = recapBold(46f))
        }
        Text(
            stringResource(if (isYear) R.string.rc_story_favourite_song_year else R.string.rc_story_favourite_song),
            style = recapBold(26f, lineHeight = 28f).copy(color = Color.White.copy(alpha = 0.72f)),
            modifier = Modifier
                .padding(top = 2.dp)
                .lineMotion(anim, 3, n, drag = drag),
        )
    }
}

@Composable
internal fun SongCountdownPage(
    s: StoryState,
    data: RecapStoryData,
    rank: Int,
    bottomInsetDp: Dp = 0.dp,
) {
    val song = data.songs.getOrNull(rank - 1) ?: return
    val pageId = when (rank) {
        3 -> P_SONG_3
        2 -> P_SONG_2
        else -> P_SONG_1
    }
    val geo = s.geo
    val anim = s.pages[pageId]
    val drag = { s.dragX }
    val canvasUrl = data.canvasUrls[song.id]
    val hasCanvas = !canvasUrl.isNullOrBlank()
    val n = 4

    Box(
        modifier = Modifier
            .fillMaxSize()
            .slideAway { anim.exit.value },
    ) {
        if (hasCanvas) {
            CanvasArtworkPlayer(
                primaryUrl = canvasUrl,
                fallbackUrl = null,
                isPlaying = !s.isPaused && !s.sheetOpen,
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = easeOutCubic(anim.enter.value) * (1f - easeInCubic(anim.exit.value))
                    },
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.48f),
                                Color.Black.copy(alpha = 0.22f),
                                Color.Black.copy(alpha = 0.84f),
                            ),
                        ),
                    ),
            )
        }

        val playsLabel = pluralStringResource(R.plurals.rc_story_plays, song.plays, song.plays)
            .replace(song.plays.toString(), "")
            .trim()
        val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
        val highlightText = when {
            song.peakDayPlays > 1 -> stringResource(R.string.rc_story_countdown_peak_day, song.peakDayPlays)
            song.peakMonth != null -> {
                val monthName = Month.of(song.peakMonth.coerceIn(1, 12))
                    .getDisplayName(TextStyle.FULL, locale)
                stringResource(R.string.rc_story_countdown_peak_month, monthName)
            }
            else -> null
        }

        if (hasCanvas) {
            Column(
                horizontalAlignment = Alignment.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .at(0f, geo.top + geo.dp(88f))
                    .padding(start = 36.dp, end = 36.dp, bottom = bottomInsetDp + 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.rc_story_countdown_rank, rank),
                    style = MonoHint.copy(fontSize = 15.sp, color = Color.White.copy(alpha = 0.78f)),
                    textAlign = TextAlign.Start,
                    modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
                )
                Spacer(Modifier.height(202.dp))
                BasicText(
                    text = song.title,
                    style = recapBold(40f, lineHeight = 44f, tracking = -1.6f).copy(textAlign = TextAlign.Start),
                    maxLines = 2,
                    autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 40.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .lineMotion(anim, 2, n, drag = drag),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = song.artistName,
                    style = recapBold(20f).copy(color = Color.White.copy(alpha = 0.76f)),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.lineMotion(anim, 2, n, drag = drag),
                )
                Spacer(Modifier.height(22.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Start,
                    modifier = Modifier.lineMotion(anim, 3, n, drag = drag),
                ) {
                    OdometerText(
                        text = "${song.plays}",
                        style = recapBold(54f),
                        progress = { stagger(anim.enter.value, 3, n) },
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "$playsLabel!",
                        style = recapBold(24f),
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                if (highlightText != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = highlightText,
                        style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.74f)),
                        textAlign = TextAlign.Start,
                        modifier = Modifier.lineMotion(anim, 3, n, drag = drag),
                    )
                }
            }
        } else {
            val topInsetDp = with(LocalDensity.current) { (geo.top + geo.dp(88f)).toDp() }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topInsetDp, bottom = bottomInsetDp + 16.dp, start = 36.dp, end = 36.dp),
            ) {
                Text(
                    text = stringResource(R.string.rc_story_countdown_rank, rank),
                    style = MonoHint.copy(fontSize = 15.sp, color = Color.White.copy(alpha = 0.78f)),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
                )
                Spacer(Modifier.height(16.dp))
                RecapSpotlightCard(
                    coverUrl = song.thumbnailUrl,
                    title = song.title,
                    subtitle = song.artistName,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .graphicsLayer { translationX = drag() },
                    coverModifier = Modifier.lineMotion(anim, 1, n),
                    titleModifier = Modifier.lineMotion(anim, 2, n),
                    subtitleModifier = Modifier.lineMotion(anim, 2, n),
                    titleAlignment = TextAlign.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    footer = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.lineMotion(anim, 3, n),
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                OdometerText(
                                    text = "${song.plays}",
                                    style = recapBold(44f),
                                    progress = { stagger(anim.enter.value, 3, n) },
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "$playsLabel!",
                                    style = recapBold(20f),
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                            }
                            if (highlightText != null) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = highlightText,
                                    style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.74f)),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}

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
                    modifier = Modifier.fillMaxSize(),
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

@Composable
internal fun GenresReelPage(
    s: StoryState,
    data: RecapStoryData,
    bottomInsetDp: Dp = 0.dp,
) {
    val genres = data.genres
    if (genres.isEmpty()) return
    val geo = s.geo
    val anim = s.pages[P_GENRES]
    val drag = { s.dragX }
    val measurer = rememberTextMeasurer()
    val n = 4

    val reelStyle = remember {
        recapBold(44f, lineHeight = 48f, tracking = -1.6f, weight = FontWeight.ExtraBold)
    }
    val measuredNames = remember(genres, reelStyle) {
        genres.map { measurer.measure(it.name, reelStyle, softWrap = false, maxLines = 1) }
    }
    val spins = remember(measuredNames.size) {
        (measuredNames.size * 2 + 3).coerceAtLeast(9)
    }
    val covers = remember(data.artists, data.songs) {
        (data.artists.mapNotNull { it.thumbnailUrl } + data.songs.mapNotNull { it.thumbnailUrl })
            .distinct()
            .take(4)
    }
    val topFive = remember(genres) { genres.take(5) }
    val topOffsetDp = with(LocalDensity.current) { (geo.top + geo.dp(82f)).toDp() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topOffsetDp, bottom = bottomInsetDp + 14.dp, start = 36.dp, end = 36.dp)
            .slideAway { anim.exit.value },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = stringResource(R.string.rc_story_genres_label),
                    style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.72f)),
                    modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.rc_story_genres_title),
                    style = recapBold(28f, lineHeight = 32f),
                    modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
                )
                Spacer(Modifier.height(10.dp))
                // Vertical slot-machine reel landing on the #1 genre (index 0)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .graphicsLayer {
                            val p = (anim.enter.value / 0.72f).coerceIn(0f, 1f)
                            val speed = (1f - p) * (1f - p)
                            val blurPx = (speed * 14f).coerceIn(0f, 16f)
                            renderEffect = if (blurPx > 0.6f) BlurEffectCache.get(blurPx) else null
                        }
                        .drawBehind {
                            val p = (anim.enter.value / 0.72f).coerceIn(0f, 1f)
                            val landed = ((anim.enter.value - 0.64f) / 0.24f).coerceIn(0f, 1f)
                            val u = -spins * (1f - easeOutCubic(p))
                            val gapPx = 56.dp.toPx()
                            val baselineY = size.height * 0.72f
                            val first = floor(u - (size.height - baselineY) / gapPx).toInt() - 1
                            val last = ceil(u + baselineY / gapPx).toInt() + 1
                            for (i in first..last) {
                                val alpha = if (i == 0) lerpF(0.55f, 1f, landed) else 0.45f * (1f - landed)
                                if (alpha <= 0.005f) continue
                                val layout = measuredNames[Math.floorMod(i, measuredNames.size)]
                                val y = baselineY + (u - i) * gapPx - layout.firstBaseline
                                drawText(layout, topLeft = Offset(0f, y), alpha = alpha)
                            }
                        },
                )
            }

            if (covers.isNotEmpty()) {
                val cardSize = 68.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .lineMotion(anim, 1, n, enterFromDp = 40f, drag = drag),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    covers.forEachIndexed { idx, url ->
                        val tilt = when (idx % 4) {
                            0 -> -7f
                            1 -> 5f
                            2 -> -4f
                            else -> 6f
                        }
                        Picture(
                            url = url,
                            size = 224,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .padding(start = (idx * 46).dp)
                                .size(cardSize)
                                .graphicsLayer {
                                    rotationZ = tilt
                                }
                                .border(1.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(16.dp)),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lineMotion(anim, 2, n, enterFromDp = 50f, drag = drag)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black.copy(alpha = 0.34f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.rc_story_genres_breakdown),
                    style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.68f)),
                )
                val maxFraction = topFive.firstOrNull()?.fraction?.coerceAtLeast(0.01f) ?: 1f
                topFive.forEachIndexed { idx, genre ->
                    val pct = (genre.fraction * 100f).roundToInt().coerceAtLeast(1)
                    val barTarget = (genre.fraction / maxFraction).coerceIn(0.08f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${idx + 1}. ${genre.name}",
                                style = recapBold(14f, lineHeight = 16f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "$pct%",
                                style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White.copy(alpha = 0.14f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .drawWithCache {
                                        onDrawBehind {
                                            val fill = easeOutCubic(((anim.enter.value - 0.35f) / 0.55f).coerceIn(0f, 1f))
                                            val w = size.width * barTarget * fill
                                            if (w > 0f) {
                                                drawRoundRect(
                                                    color = if (idx == 0) Color.White else Color.White.copy(alpha = 0.65f),
                                                    size = Size(w, size.height),
                                                    cornerRadius = CornerRadius(size.height / 2f),
                                                )
                                            }
                                        }
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}
