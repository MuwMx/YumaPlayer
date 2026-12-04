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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.ui.AspectRatioFrameLayout
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.player.canvas.ui.CanvasArtworkPlayer
import java.text.NumberFormat
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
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
            (maxWidth * 0.58f).coerceIn(160.dp, 260.dp),
            (maxHeight * 0.34f).coerceIn(140.dp, 260.dp),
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
                        .clip(RoundedCornerShape(26.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(26.dp))
                        .padding(20.dp)
                        .lineMotion(anim, 2, n, enterFromDp = 40f, drag = drag),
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
        BasicText(
            text = displayMinutesText,
            style = recapBold(76f, lineHeight = 80f, tracking = -3f, weight = FontWeight.ExtraBold),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 38.sp, maxFontSize = 76.sp),
            modifier = Modifier
                .fillMaxWidth()
                .lineMotion(anim, 1, n, drag = drag),
        )
        Text(
            text = stringResource(R.string.rc_story_minutes_of_music),
            style = recapBold(24f, lineHeight = 28f).copy(color = Color.White.copy(alpha = 0.8f)),
            modifier = Modifier.lineMotion(anim, 1, n, drag = drag),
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
                    .lineMotion(anim, 2, n, drag = drag),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = song.artistName,
                style = recapBold(20f).copy(color = Color.White.copy(alpha = 0.76f)),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = textAlign,
                modifier = Modifier.lineMotion(anim, 2, n, drag = drag),
            )
            Spacer(Modifier.height(22.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = if (hasCanvas) Arrangement.Start else Arrangement.Center,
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
                    modifier = Modifier.lineMotion(anim, 3, n, drag = drag),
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
                    (maxWidth * 0.58f).coerceIn(160.dp, 260.dp),
                    (maxHeight * 0.34f).coerceIn(140.dp, 260.dp),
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
                            .clip(RoundedCornerShape(26.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(26.dp))
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                    ) {
                        Picture(
                            url = song.thumbnailUrl,
                            size = 544,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .size(coverSize)
                                .lineMotion(anim, 1, n, drag = drag),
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

    LaunchedEffect(pagerState.currentPage, albums) {
        val current = pagerState.currentPage
        onPreviewSong(albums.getOrNull(current)?.previewSong?.id)
        val upcoming = (current..minOf(current + 2, albums.lastIndex))
            .mapNotNull { albums.getOrNull(it)?.previewSong?.id }
        if (upcoming.isNotEmpty()) {
            onPrebufferSongs(upcoming)
        }
    }

    val topOffsetDp = with(LocalDensity.current) { (geo.top + geo.dp(82f)).toDp() }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topOffsetDp, bottom = bottomInsetDp + 12.dp)
            .slideAway { anim.exit.value },
    ) {
        val coverSize = minOf(
            (maxWidth * 0.50f).coerceIn(136.dp, 200.dp),
            (maxHeight * 0.34f).coerceIn(120.dp, 200.dp),
        )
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
                    .lineMotion(anim, 1, n, enterFromDp = 60f, drag = drag),
            ) { idx ->
                val album = albums[idx]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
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
                    Picture(
                        url = album.thumbnailUrl,
                        size = 544,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .size(coverSize)
                            .align(Alignment.CenterHorizontally),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = album.title,
                        style = recapBold(24f, lineHeight = 27f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = album.artistName,
                        style = recapBold(15f).copy(color = Color.White.copy(alpha = 0.72f)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = pluralStringResource(R.plurals.rc_story_plays, album.playCount, album.playCount),
                        style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.64f)),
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
            .lineMotion(anim, 5, 6, enterFromDp = 90f, drag = drag),
    ) {
        Text(
            text = stringResource(R.string.rc_story_artist_deck_label),
            style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f)),
            modifier = Modifier.padding(horizontal = 36.dp),
        )
        Spacer(Modifier.height(8.dp))
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 36.dp),
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { idx ->
            val artist = topFive[idx]
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        rotationX = deviceTilt.rotationX
                        rotationY = deviceTilt.rotationY
                        cameraDistance = 14f * density
                    }
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black.copy(alpha = 0.36f))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Picture(
                    url = artist.thumbnailUrl,
                    size = 160,
                    shape = CircleShape,
                    modifier = Modifier.size(46.dp),
                )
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
