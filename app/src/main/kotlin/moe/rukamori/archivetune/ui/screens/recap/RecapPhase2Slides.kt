// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.ui.screens.recap

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.ui.AspectRatioFrameLayout
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.component.BlurEffectCache
import moe.rukamori.archivetune.ui.player.canvas.ui.CanvasArtworkPlayer
import java.text.NumberFormat
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
internal fun FirstSongPage(
    s: StoryState,
    data: RecapStoryData,
    bottomInsetDp: Dp = 0.dp,
) {
    val first = data.stats.firstSong ?: return
    val geo = s.geo
    val anim = s.pages[P_FIRST_SONG]
    val av = geo.avatar(P_FIRST_SONG)
    val drag = { s.dragX }
    val n = 4

    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val formattedTime = remember(first.timestampMs, is24Hour) {
        val pattern = if (is24Hour) "MMM d, HH:mm" else "MMM d, h:mm a"
        storedMillisToDateTime(first.timestampMs)
            .format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }
    val topOffsetDp = with(LocalDensity.current) { (av[1] + av[2] / 2f + geo.dp(26f)).toDp() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topOffsetDp, bottom = bottomInsetDp + 16.dp, start = 36.dp, end = 36.dp)
            .slideAway { anim.exit.value },
    ) {
        val coverSize = minOf(
            (maxWidth * 0.72f).coerceIn(200.dp, 300.dp),
            (maxHeight * 0.44f).coerceIn(170.dp, 300.dp),
        )
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = stringResource(R.string.rc_story_first_song_intro),
                style = recapBold(26f, lineHeight = 30f),
                modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.rc_story_first_song_time, formattedTime),
                style = MonoHint.copy(fontSize = 14.sp, color = Color.White.copy(alpha = 0.72f)),
                modifier = Modifier.lineMotion(anim, 1, n, drag = drag),
            )
            Spacer(Modifier.height(20.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .lineMotion(anim, 2, n, enterFromDp = 40f, drag = drag)
                        .clip(RoundedCornerShape(26.dp))
                        .background(Color.Black.copy(alpha = 0.34f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(26.dp))
                        .padding(20.dp),
                ) {
                    Picture(
                        url = first.song.thumbnailUrl,
                        size = 544,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.size(coverSize),
                    )
                    Spacer(Modifier.height(18.dp))
                    BasicText(
                        text = first.song.title,
                        style = recapBold(32f, lineHeight = 36f, tracking = -1.2f).copy(textAlign = TextAlign.Center),
                        maxLines = 2,
                        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 32.sp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = first.song.artistName,
                        style = recapBold(18f).copy(color = Color.White.copy(alpha = 0.72f)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${pluralStringResource(R.plurals.rc_story_plays, first.song.plays, first.song.plays)} · ${formatHoursMinutes(first.song.playTimeMs)}",
                        style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.68f)),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MinutesCascadePage(
    s: StoryState,
    data: RecapStoryData,
    time: RecapTime,
) {
    val geo = s.geo
    val anim = s.pages[P_MINUTES_CASCADE]
    val av = geo.avatar(P_MINUTES_CASCADE)
    val drag = { s.dragX }
    val stats = data.stats
    val totalMinutes = (stats.totalMs / 60_000L).coerceAtLeast(1L)
    val milestones = remember(totalMinutes) {
        val steps = listOf(100L, 500L, 2_000L, 5_000L, 10_000L, 25_000L, 50_000L, 100_000L)
            .filter { it < totalMinutes }
        steps + totalMinutes
    }
    val formatter = remember { NumberFormat.getIntegerInstance() }
    val displayMinutesText by remember(anim, milestones) {
        derivedStateOf {
            val t = easeOutCubic((anim.enter.value / 0.85f).coerceIn(0f, 1f))
            val idx = ((milestones.size - 1) * t).roundToInt().coerceIn(0, milestones.lastIndex)
            formatter.format(milestones[idx])
        }
    }
    val prev = stats.previousTotalMs
    val deltaPct = if (prev != null && prev > 0L) ((stats.totalMs - prev) * 100f / prev).roundToInt() else null
    val n = 4

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .at(0f, av[1] + av[2] / 2f + geo.dp(28f))
            .padding(horizontal = 36.dp)
            .slideAway { anim.exit.value },
    ) {
        Text(
            text = stringResource(R.string.rc_story_minutes_label),
            style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f)),
            modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
        )
        Spacer(Modifier.height(10.dp))
        val panBlurModifier = Modifier.graphicsLayer {
            val e = easeOutCubic(stagger(anim.enter.value, 1, n))
            val x = easeInCubic(stagger(anim.exit.value, 1, n, length = 0.7f))
            val blurPx = ((1f - e) * 14f + x * 18f).coerceIn(0f, 18f)
            renderEffect = if (blurPx > 0.6f) BlurEffectCache.get(blurPx) else null
        }
        BasicText(
            text = displayMinutesText,
            style = recapBold(76f, lineHeight = 80f, tracking = -3f, weight = FontWeight.ExtraBold),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 38.sp, maxFontSize = 76.sp),
            modifier = Modifier
                .fillMaxWidth()
                .lineMotion(anim, 1, n, enterFromDp = 120f, exitToDp = -160f, riseDp = 8f, drag = drag)
                .then(panBlurModifier),
        )
        Text(
            text = stringResource(R.string.rc_story_minutes_of_music),
            style = recapBold(24f, lineHeight = 28f).copy(color = Color.White.copy(alpha = 0.8f)),
            modifier = Modifier
                .lineMotion(anim, 1, n, enterFromDp = 120f, exitToDp = -160f, riseDp = 8f, drag = drag)
                .then(panBlurModifier),
        )
        Spacer(Modifier.height(22.dp))
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .lineMotion(anim, 2, n, drag = drag)
                .drawWithCache {
                    val r = CornerRadius(size.height / 2f)
                    val fill = Brush.horizontalGradient(listOf(Color(0xFF46E68F), Color(0xFF88FF76), Color(0xFFD4FF73)))
                    onDrawBehind {
                        drawRoundRect(Color.White.copy(alpha = 0.16f), cornerRadius = r)
                        val f = easeInOutCubic(((anim.enter.value - 0.15f) / 0.75f).coerceIn(0f, 1f))
                        if (f <= 0.001f) return@onDrawBehind
                        val w = maxOf(size.height, size.width * f)
                        val bar = Size(w, size.height)
                        drawRoundRect(fill, size = bar, cornerRadius = r)
                        val sweep = (((time.seconds * 0.55) % 1.5) - 0.25).toFloat() * w
                        drawRoundRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent),
                                start = Offset(sweep - size.height * 1.4f, 0f),
                                end = Offset(sweep + size.height * 0.4f, size.height),
                            ),
                            size = bar,
                            cornerRadius = r,
                        )
                    }
                },
        )
        if (deltaPct != null) {
            Spacer(Modifier.height(20.dp))
            val sign = if (deltaPct >= 0) "+" else ""
            Box(
                modifier = Modifier
                    .lineMotion(anim, 3, n, drag = drag)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.rc_story_minutes_vs_prev, "$sign$deltaPct%"),
                    style = recapBold(15f, lineHeight = 18f),
                )
            }
        }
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

        val textAlign = if (hasCanvas) TextAlign.Start else TextAlign.Center
        val innerDrag = if (hasCanvas) drag else { { 0f } }
        val playsLabel = pluralStringResource(R.plurals.rc_story_plays, song.plays, song.plays)
            .replace(song.plays.toString(), "")
            .trim()
        val detailsBlock: @Composable () -> Unit = {
            BasicText(
                text = song.title,
                style = recapBold(40f, lineHeight = 44f, tracking = -1.6f).copy(textAlign = textAlign),
                maxLines = 2,
                autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 40.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .lineMotion(anim, 2, n, drag = innerDrag),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = song.artistName,
                style = recapBold(20f).copy(color = Color.White.copy(alpha = 0.76f)),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = textAlign,
                modifier = Modifier.lineMotion(anim, 2, n, drag = innerDrag),
            )
            Spacer(Modifier.height(22.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = if (hasCanvas) Arrangement.Start else Arrangement.Center,
                modifier = Modifier.lineMotion(anim, 3, n, drag = innerDrag),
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
            val highlightText = when {
                song.peakDayPlays > 1 -> stringResource(R.string.rc_story_countdown_peak_day, song.peakDayPlays)
                song.peakMonth != null -> {
                    val monthName = Month.of(song.peakMonth.coerceIn(1, 12))
                        .getDisplayName(TextStyle.FULL, Locale.getDefault())
                    stringResource(R.string.rc_story_countdown_peak_month, monthName)
                }
                else -> null
            }
            if (highlightText != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = highlightText,
                    style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.74f)),
                    textAlign = textAlign,
                    modifier = Modifier.lineMotion(anim, 3, n, drag = innerDrag),
                )
            }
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
                    textAlign = textAlign,
                    modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
                )
                Spacer(Modifier.height(202.dp))
                detailsBlock()
            }
        } else {
            val topInsetDp = with(LocalDensity.current) { (geo.top + geo.dp(88f)).toDp() }
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topInsetDp, bottom = bottomInsetDp + 12.dp, start = 36.dp, end = 36.dp),
            ) {
                val coverSize = minOf(
                    (maxWidth * 0.64f).coerceIn(180.dp, 280.dp),
                    (maxHeight * 0.38f).coerceIn(160.dp, 280.dp),
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.rc_story_countdown_rank, rank),
                        style = MonoHint.copy(fontSize = 15.sp, color = Color.White.copy(alpha = 0.78f)),
                        textAlign = textAlign,
                        modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
                    )
                    Spacer(Modifier.height(16.dp))
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { translationX = drag() }
                            .clip(RoundedCornerShape(26.dp))
                            .background(Color.Black.copy(alpha = 0.34f))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(26.dp))
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                    ) {
                        Picture(
                            url = song.thumbnailUrl,
                            size = 544,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .size(coverSize)
                                .lineMotion(anim, 1, n, drag = innerDrag),
                        )
                        Spacer(Modifier.height(18.dp))
                        detailsBlock()
                    }
                }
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(26.dp))
                        .background(Color.Black.copy(alpha = 0.34f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(26.dp))
                        .padding(20.dp),
                ) {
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
                    Spacer(Modifier.height(14.dp))
                    BoxWithConstraints(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        val coverModifier = if (maxWidth <= maxHeight) {
                            Modifier.fillMaxWidth().aspectRatio(1f)
                        } else {
                            Modifier.size(maxHeight)
                        }
                        Picture(
                            url = album.thumbnailUrl,
                            size = 544,
                            shape = RoundedCornerShape(20.dp),
                            modifier = coverModifier,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = album.title,
                        style = recapBold(26f, lineHeight = 29f),
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = album.artistName,
                        style = recapBold(16f).copy(color = Color.White.copy(alpha = 0.72f)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = pluralStringResource(R.plurals.rc_story_plays, album.playCount, album.playCount),
                        style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.64f)),
                    )
                }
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
internal fun ArtistDeckSection(
    s: StoryState,
    data: RecapStoryData,
    anim: PageAnim,
    drag: () -> Float,
    heroCx: Float = 0f,
    heroCy: Float = 0f,
    heroD: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val topFive = remember(data.stats.topArtists) { data.stats.topArtists.take(5) }
    if (topFive.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { topFive.size })
    val deviceTilt = rememberDeviceTilt(maxDegrees = 10f)

    LaunchedEffect(pagerState.isScrollInProgress) {
        s.isInteracting = pagerState.isScrollInProgress
    }
    DisposableEffect(Unit) {
        onDispose { s.isInteracting = false }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = drag() },
    ) {
        Text(
            text = stringResource(R.string.rc_story_artist_deck_label),
            style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f)),
            modifier = Modifier
                .padding(horizontal = 36.dp)
                .lineMotion(anim, 5, 6, enterFromDp = 90f),
        )
        Spacer(Modifier.height(8.dp))
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 36.dp),
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { idx ->
            val artist = topFive[idx]
            val shape = RoundedCornerShape(18.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val handOff = s.artistListHandOff.value
                        if (idx == 0) {
                            alpha = easeOutCubic((handOff * 1.4f).coerceIn(0f, 1f))
                        } else {
                            val itemProgress = ((handOff - idx * 0.12f) / 0.65f).coerceIn(0f, 1f)
                            val e = easeOutCubic(itemProgress)
                            translationX = (1f - e) * 180.dp.toPx()
                            alpha = e
                        }
                        rotationX = deviceTilt.rotationX
                        rotationY = deviceTilt.rotationY
                        cameraDistance = 14f * density
                    }
                    .background(Color.Black.copy(alpha = 0.36f), shape)
                    .border(1.dp, Color.White.copy(alpha = 0.2f), shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (idx == 0) {
                    var avatarCx by remember { mutableFloatStateOf(0f) }
                    var avatarCy by remember { mutableFloatStateOf(0f) }
                    var avatarSizePx by remember { mutableFloatStateOf(0f) }
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .onGloballyPositioned { coords ->
                                val pos = coords.positionInRoot()
                                avatarSizePx = coords.size.width.toFloat()
                                avatarCx = pos.x + avatarSizePx / 2f
                                avatarCy = pos.y + coords.size.height / 2f
                            },
                    ) {
                        Picture(
                            url = artist.thumbnailUrl,
                            size = 160,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val handOff = s.artistListHandOff.value
                                    val t = easeOutCubic(handOff)
                                    if (heroD > 0f && avatarSizePx > 0f && t < 1f) {
                                        val scale = lerpF(heroD / avatarSizePx, 1f, t)
                                        translationX = (heroCx - avatarCx) * (1f - t)
                                        translationY = (heroCy - avatarCy) * (1f - t)
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = (handOff * 3f).coerceIn(0f, 1f)
                                    }
                                },
                        )
                    }
                } else {
                    Picture(
                        url = artist.thumbnailUrl,
                        size = 160,
                        shape = CircleShape,
                        modifier = Modifier.size(46.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#${idx + 1} · ${artist.name}",
                        style = recapBold(15f, lineHeight = 18f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val topTrack = artist.topSong?.title
                    if (!topTrack.isNullOrBlank()) {
                        Text(
                            text = topTrack,
                            style = recapBold(12f, lineHeight = 15f).copy(color = Color.White.copy(alpha = 0.68f)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = formatHoursMinutes(artist.playTimeMs),
                    style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.78f)),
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

    BoxWithConstraints(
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
