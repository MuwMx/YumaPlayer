// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

// RecapStoryPages.kt
//
// What each recap page shows. Every page is a pure function of its PageAnim (enter/exit 0..1) and
// the shared StoryState; nothing here starts an animation of its own.

package moe.rukamori.archivetune.ui.screens.recap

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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.component.BlurEffectCache
import moe.rukamori.archivetune.ui.theme.AppFontFamily
import moe.rukamori.archivetune.ui.utils.resize
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Shared bits

internal fun recapBold(
    size: Float,
    lineHeight: Float = size * 1.1f,
    tracking: Float = -0.035f * size,
    weight: FontWeight = FontWeight.Bold,
) = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
    color = Color.White,
)

internal val MonoHint = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 20.sp, color = Color.White)

internal fun Modifier.at(
    x: Float,
    y: Float,
): Modifier = offset { IntOffset(x.roundToInt(), y.roundToInt()) }

/** Line [index] of [count]: rises in (or slides in from [enterFromDp]) and slides out to [exitToDp]. */
internal fun Modifier.lineMotion(
    anim: PageAnim,
    index: Int,
    count: Int,
    enterFromDp: Float = 0f,
    exitToDp: Float = -110f,
    riseDp: Float = 26f,
    drag: () -> Float = { 0f },
): Modifier =
    graphicsLayer {
        val e = easeOutCubic(stagger(anim.enter.value, index, count))
        val x = easeInCubic(stagger(anim.exit.value, index, count, length = 0.7f))
        alpha = e * (1f - x)
        translationX = (1f - e) * enterFromDp.dp.toPx() + x * exitToDp.dp.toPx() + drag()
        translationY = (1f - e) * riseDp.dp.toPx()
    }

/** A page group that slides away to the left, fading as it goes, as [exit] rises. */
internal fun Modifier.slideAway(exit: () -> Float): Modifier =
    graphicsLayer {
        val x = exit()
        if (x <= 0f) return@graphicsLayer
        translationX = -easeInCubic(x) * size.width * 0.6f
        alpha = 1f - easeInCubic(((x - 0.1f) / 0.9f).coerceIn(0f, 1f))
    }

/** A page group that zooms out, blurs and fades as [exit] rises. */
internal fun Modifier.zoomBlurOut(exit: () -> Float): Modifier =
    graphicsLayer {
        val x = exit()
        if (x <= 0f) return@graphicsLayer
        val e = easeInOutCubic(x)
        scaleX = 1f - 0.2f * e
        scaleY = 1f - 0.2f * e
        alpha = 1f - e
        renderEffect = BlurEffectCache.get(e * 70f)
    }

@Composable
internal fun visible(vararg anims: PageAnim): Boolean {
    val state = remember(*anims) { derivedStateOf { anims.any { it.enter.value > 0f && it.exit.value < 1f } } }
    return state.value
}

@Composable
internal fun Picture(
    url: String?,
    size: Int,
    modifier: Modifier,
    shape: Shape,
) {
    AsyncImage(
        model = url?.resize(size, size),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        placeholder = ColorPainter(Color(0x33FFFFFF)),
        error = ColorPainter(Color(0x33FFFFFF)),
        modifier =
            modifier
                .clip(shape)
                .background(Color(0x22FFFFFF)),
    )
}

// ---------------------------------------------------------------------------------------------

@Composable
internal fun StoryPages(
    s: StoryState,
    data: RecapStoryData,
    time: RecapTime,
    bottomInsetDp: Dp = 0.dp,
    onPreviewSong: (String?) -> Unit,
    onPrebufferSongs: (List<String>) -> Unit = {},
    onSelectPalette: (RecapPalette?) -> Unit = {},
) {
    val p = s.pages
    Box(modifier = Modifier.fillMaxSize()) {
        if (visible(p[P_HEY])) HeyPage(s, data)
        if (visible(p[P_JOURNEY])) JourneyPage(s, data, time)
        if (data.stats.totalMs > 0L && visible(p[P_MINUTES_CASCADE])) MinutesCascadePage(s, data, time)
        if (data.stats.firstSong != null && visible(p[P_FIRST_SONG])) FirstSongPage(s, data, bottomInsetDp = bottomInsetDp)
        if (visible(p[P_MONTH])) MonthPage(s, data, time)
        if (visible(p[P_WEEKDAY])) WeekdayPage(s, data, time)
        if (visible(p[P_RHYTHM])) RhythmPage(s, data)
        if (data.stats.habits != null && visible(p[P_HABITS])) HabitsPage(s, data)
        if (data.heroArtist != null && visible(p[P_ARTISTS], p[P_ARTIST])) {
            ArtistSequence(s, data, time, bottomInsetDp = bottomInsetDp)
        }
        if (data.genres.isNotEmpty() && visible(p[P_GENRES])) {
            GenresReelPage(s, data, bottomInsetDp = bottomInsetDp)
        }
        if (visible(p[P_SONGS], p[P_MELODY], p[P_SONG])) SongSequence(s, data, time)
        if (data.songs.size >= 3 && visible(p[P_SONG_3])) SongCountdownPage(s, data, rank = 3, bottomInsetDp = bottomInsetDp)
        if (data.songs.size >= 2 && visible(p[P_SONG_2])) SongCountdownPage(s, data, rank = 2, bottomInsetDp = bottomInsetDp)
        if (data.songs.isNotEmpty() && visible(p[P_SONG_1])) SongCountdownPage(s, data, rank = 1, bottomInsetDp = bottomInsetDp)
        if (data.stats.topAlbums.isNotEmpty() && visible(p[P_ALBUMS])) {
            AlbumsDeckPage(
                s,
                data,
                bottomInsetDp = bottomInsetDp,
                onPreviewSong = onPreviewSong,
                onPrebufferSongs = onPrebufferSongs,
                onSelectPalette = onSelectPalette,
            )
        }
        if (data.stats.repeat != null && visible(p[P_REPEAT])) RepeatPage(s, data, bottomInsetDp = bottomInsetDp)
        if (data.stats.newSongCount > 0 && visible(p[P_DISCOVERIES])) DiscoveriesPage(s, data)
        if (visible(p[P_RECEIPT])) ReceiptPage(s, data)
        if (visible(p[P_END])) EndPage(s, data, time)
    }
}

@Composable
private fun HeyPage(
    s: StoryState,
    data: RecapStoryData,
) {
    val geo = s.geo
    val anim = s.pages[P_HEY]
    val av = geo.avatar(P_HEY)
    Text(
        text = stringResource(R.string.rc_story_hey, data.name),
        style = recapBold(26f),
        textAlign = TextAlign.Center,
        maxLines = 2,
        modifier =
            Modifier
                .fillMaxWidth()
                .at(0f, av[1] + av[2] / 2f + geo.dp(34f))
                .padding(horizontal = 36.dp)
                .graphicsLayer {
                    val e = easeOutCubic(anim.enter.value)
                    val x = easeInCubic(anim.exit.value)
                    alpha = e * (1f - x)
                    translationY = (1f - e) * 22.dp.toPx() - x * 36.dp.toPx()
                },
    )
}

@Composable
private fun JourneyPage(
    s: StoryState,
    data: RecapStoryData,
    time: RecapTime,
) {
    val geo = s.geo
    val anim = s.pages[P_JOURNEY]
    val av = geo.avatar(P_JOURNEY)
    val drag = { s.dragX }
    val n = 5
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .at(0f, av[1] + av[2] / 2f + geo.dp(44f))
                .padding(horizontal = 36.dp),
    ) {
        Text(
            stringResource(R.string.rc_story_journey_started, data.name),
            style = recapBold(22f),
            modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
        )
        Spacer(Modifier.height(4.dp))
        OdometerText(
            text = DateLong.format(data.joinedDate),
            style = recapBold(44f),
            progress = { stagger(anim.enter.value, 1, n) },
            modifier = Modifier.lineMotion(anim, 1, n, drag = drag),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.rc_story_journey_listening),
            style = recapBold(22f),
            modifier = Modifier.lineMotion(anim, 2, n, drag = drag),
        )
        Spacer(Modifier.height(4.dp))
        OdometerText(
            text = formatHoursMinutes(data.allTimeMs),
            style = recapBold(44f),
            progress = { stagger(anim.enter.value, 3, n) },
            modifier = Modifier.lineMotion(anim, 3, n, drag = drag),
        )
        Spacer(Modifier.height(22.dp))
        Text(stringResource(R.string.rc_story_journey_bye), style = recapBold(22f), modifier = Modifier.lineMotion(anim, 4, n, drag = drag))
    }
    val hintY = geo.height - geo.dp(144f)
    Text(
        stringResource(R.string.rc_story_tap),
        style = MonoHint,
        modifier =
            Modifier
                .at(geo.dp(52f), hintY - geo.dp(13f))
                .graphicsLayer {
                    val e = ((anim.enter.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
                    alpha = e * (1f - anim.exit.value)
                },
    )
}

@Composable
private fun MonthPage(
    s: StoryState,
    data: RecapStoryData,
    time: RecapTime,
) {
    val geo = s.geo
    val anim = s.pages[P_MONTH]
    val density = LocalDensity.current
    val drag = { s.dragX }
    val n = 4
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(with(density) { geo.fy(702f).toDp() })
                .padding(horizontal = 30.dp),
    ) {
        Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
            Text(
                stringResource(R.string.rc_story_month_is, data.monthName),
                style = recapBold(44f),
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().padding(end = 6.dp).lineMotion(anim, 0, n, enterFromDp = 70f, drag = drag),
            )
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                OdometerText(
                    text = "${data.monthProgress}%",
                    style = recapBold(104f, lineHeight = 112f, tracking = -4f, weight = FontWeight.ExtraBold),
                    progress = { stagger(anim.enter.value, 1, n) },
                    modifier = Modifier.lineMotion(anim, 1, n, enterFromDp = 70f, drag = drag),
                )
            }
            Text(
                stringResource(R.string.rc_story_out_of_100),
                style = recapBold(15f),
                modifier = Modifier.padding(start = 6.dp).lineMotion(anim, 2, n, drag = drag),
            )
            Spacer(Modifier.height(12.dp))
            MonthBar(
                fraction = data.monthProgress / 100f,
                progress = { easeInOutCubic(((anim.enter.value - 0.4f) / 0.6f).coerceIn(0f, 1f)) },
                time = time,
                modifier = Modifier.lineMotion(anim, 3, n, drag = drag),
            )
        }
    }
}

/** The month bar: a white track and a green fill that grows in, with a sheen that never stops moving. */
@Composable
private fun MonthBar(
    fraction: Float,
    progress: () -> Float,
    time: RecapTime,
    modifier: Modifier,
) {
    Spacer(
        modifier =
            modifier
                .fillMaxWidth()
                .height(46.dp)
                .drawWithCache {
                    val r = CornerRadius(size.height / 2f)
                    val fill = Brush.horizontalGradient(listOf(Color(0xFF46E68F), Color(0xFF88FF76), Color(0xFFD4FF73)))
                    onDrawBehind {
                        drawRoundRect(Color.White, cornerRadius = r)
                        val f = fraction * progress()
                        if (f <= 0.001f) return@onDrawBehind
                        val w = maxOf(size.height, size.width * f)
                        val bar = Size(w, size.height)
                        drawRoundRect(fill, size = bar, cornerRadius = r)
                        val sweep = (((time.seconds * 0.55) % 1.5) - 0.25).toFloat() * w
                        drawRoundRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                                start = Offset(sweep - size.height * 1.6f, 0f),
                                end = Offset(sweep + size.height * 0.4f, size.height),
                            ),
                            size = bar,
                            cornerRadius = r,
                        )
                        drawRoundRect(
                            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), endY = size.height * 0.6f),
                            size = bar,
                            cornerRadius = r,
                        )
                        // a soft glow at the leading edge while it's still growing
                        val growing = 1f - progress()
                        if (growing > 0.01f) {
                            drawCircle(
                                Color.White,
                                radius = size.height * 0.32f,
                                center = Offset(w - size.height / 2f, size.height / 2f),
                                alpha =
                                    0.5f * growing,
                            )
                        }
                    }
                },
    )
}

@Composable
private fun WeekdayPage(
    s: StoryState,
    data: RecapStoryData,
    time: RecapTime,
) {
    val geo = s.geo
    val anim = s.pages[P_WEEKDAY]
    val av = geo.avatar(P_WEEKDAY)
    val drag = { s.dragX }
    val n = 5
    val day = DayOfWeek.of(data.favouriteDay + 1).displayName()
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .at(0f, av[1] + av[2] / 2f + geo.dp(22f))
                .padding(horizontal = 36.dp),
    ) {
        Text(
            stringResource(R.string.rc_story_weekday_at_this_time),
            style = recapBold(34f),
            modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
        )
        BasicText(
            text = day.uppercase(),
            style = recapBold(62f, lineHeight = 66f, tracking = -2.4f, weight = FontWeight.ExtraBold),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 30.sp, maxFontSize = 62.sp),
            modifier = Modifier.fillMaxWidth().lineMotion(anim, 1, n, drag = drag),
        )
        Text(
            stringResource(R.string.rc_story_weekday_favourite),
            style = recapBold(22f),
            modifier = Modifier.lineMotion(anim, 2, n, drag = drag),
        )
    }
    val hoursMs = data.favouriteDayMs
    val isHours = hoursMs >= 3_600_000L
    val timeCount = if (isHours) (hoursMs / 3_600_000L).toInt() else (hoursMs / 60_000L).coerceAtLeast(1L).toInt()
    val amount = "$timeCount"
    val unitStr =
        if (isHours) {
            pluralStringResource(
                R.plurals.rc_story_hours,
                timeCount,
            )
        } else {
            pluralStringResource(R.plurals.rc_story_minutes, timeCount)
        }
    val unit = " $unitStr"
    val more = if (data.runnerUpMs > 0L) ((data.favouriteDayMs - data.runnerUpMs) * 100f / data.runnerUpMs).roundToInt() else -1
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .at(0f, geo.fy(546f))
                .padding(horizontal = 36.dp),
    ) {
        val big = recapBold(36f)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.lineMotion(anim, 3, n, drag = drag)) {
            OdometerText(amount, big, progress = { stagger(anim.enter.value, 3, n) })
            Text(if (more >= 0) "$unit," else unit, style = big)
            if (more >= 0) {
                Spacer(Modifier.width(10.dp))
                OdometerText("$more%", big, progress = { stagger(anim.enter.value, 4, n) })
            }
        }
        Text(
            if (more >= 0) stringResource(R.string.rc_story_more_than_second) else stringResource(R.string.rc_story_nothing_close),
            style = big,
            modifier = Modifier.lineMotion(anim, 4, n, drag = drag),
        )
    }
}

@Composable
private fun RhythmPage(
    s: StoryState,
    data: RecapStoryData,
) {
    val geo = s.geo
    val anim = s.pages[P_RHYTHM]
    val av = geo.avatar(P_RHYTHM)
    val drag = { s.dragX }
    val stats = data.stats
    val isYear = stats.range.kind == StatsRange.Kind.Year
    val peakMonthIdx = stats.bucketMs.indices.maxByOrNull { stats.bucketMs[it] } ?: 0
    val peakMonthName = Month.of((peakMonthIdx % 12) + 1).getDisplayName(JavaTextStyle.FULL, Locale.getDefault())
    val peakMonthMs = stats.bucketMs.getOrElse(peakMonthIdx) { 0L }
    val peakHour = stats.hourMs.indices.maxByOrNull { stats.hourMs[it] } ?: 12
    val tod = timeOfDayName(peakHour)
    val prev = stats.previousTotalMs
    val deltaPct = if (prev != null && prev > 0L) ((stats.totalMs - prev) * 100f / prev).roundToInt() else null
    val n = 5

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .at(0f, av[1] + av[2] / 2f + geo.dp(24f))
            .padding(horizontal = 36.dp),
    ) {
        if (isYear && peakMonthMs > 0L) {
            Text(
                stringResource(R.string.rc_story_rhythm_peak_month),
                style = recapBold(22f),
                modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
            )
            BasicText(
                text = peakMonthName.uppercase(),
                style = recapBold(54f, lineHeight = 58f, tracking = -2.2f, weight = FontWeight.ExtraBold),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 28.sp, maxFontSize = 54.sp),
                modifier = Modifier.fillMaxWidth().lineMotion(anim, 1, n, drag = drag),
            )
            OdometerText(
                text = formatHoursMinutes(peakMonthMs),
                style = recapBold(32f).copy(color = Color.White.copy(alpha = 0.8f)),
                progress = { stagger(anim.enter.value, 1, n) },
                modifier = Modifier.lineMotion(anim, 1, n, drag = drag),
            )
            Spacer(Modifier.height(24.dp))
        }
        Text(
            stringResource(R.string.rc_story_rhythm_time_of_day),
            style = recapBold(22f),
            modifier = Modifier.lineMotion(anim, 2, n, drag = drag),
        )
        BasicText(
            text = tod.uppercase(),
            style = recapBold(48f, lineHeight = 52f, tracking = -2f, weight = FontWeight.ExtraBold),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 26.sp, maxFontSize = 48.sp),
            modifier = Modifier.fillMaxWidth().lineMotion(anim, 3, n, drag = drag),
        )
        if (deltaPct != null) {
            Spacer(Modifier.height(24.dp))
            val sign = if (deltaPct >= 0) "+" else ""
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.lineMotion(anim, 4, n, drag = drag)) {
                OdometerText("$sign$deltaPct%", recapBold(36f), progress = { stagger(anim.enter.value, 4, n) })
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.rc_story_rhythm_vs_prev),
                    style = recapBold(18f).copy(color = Color.White.copy(alpha = 0.72f)),
                )
            }
        }
    }
}

@Composable
private fun HabitsPage(
    s: StoryState,
    data: RecapStoryData,
) {
    val habits = data.stats.habits ?: return
    val geo = s.geo
    val anim = s.pages[P_HABITS]
    val av = geo.avatar(P_HABITS)
    val drag = { s.dragX }
    val n = 5

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .at(0f, av[1] + av[2] / 2f + geo.dp(24f))
            .padding(horizontal = 36.dp),
    ) {
        Text(
            stringResource(R.string.rc_story_habits_title),
            style = recapBold(34f, lineHeight = 36f),
            modifier = Modifier.lineMotion(anim, 0, n, drag = drag),
        )
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.lineMotion(anim, 1, n, drag = drag)) {
            OdometerText("${habits.activeDays}", recapBold(48f), progress = { stagger(anim.enter.value, 1, n) })
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.rc_story_habits_active_days, habits.elapsedDays),
                style = recapBold(20f).copy(color = Color.White.copy(alpha = 0.78f)),
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.lineMotion(anim, 2, n, drag = drag)) {
            OdometerText("${habits.longestStreak}", recapBold(48f), progress = { stagger(anim.enter.value, 2, n) })
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.rc_story_habits_streak),
                style = recapBold(20f).copy(color = Color.White.copy(alpha = 0.78f)),
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Spacer(Modifier.height(22.dp))
        habits.biggestDay?.let { biggestDay ->
            Text(
                stringResource(
                    R.string.rc_story_habits_biggest_day,
                    DateLong.format(biggestDay),
                    formatHoursMinutes(habits.biggestDayMs),
                ),
                style = recapBold(20f, lineHeight = 26f),
                modifier = Modifier.lineMotion(anim, 3, n, drag = drag),
            )
            Spacer(Modifier.height(10.dp))
        }
        if (habits.longestSessionMs > 0L) {
            Text(
                stringResource(
                    R.string.rc_story_habits_longest_session,
                    formatHoursMinutes(habits.longestSessionMs),
                ),
                style = recapBold(20f, lineHeight = 26f).copy(color = Color.White.copy(alpha = 0.78f)),
                modifier = Modifier.lineMotion(anim, 4, n, drag = drag),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Artists: the slot machine, then the reveal

@Composable
private fun ArtistSequence(
    s: StoryState,
    data: RecapStoryData,
    time: RecapTime,
    bottomInsetDp: Dp = 0.dp,
) {
    val geo = s.geo
    val spinAnim = s.pages[P_ARTISTS]
    val reveal = s.pages[P_ARTIST]
    val artists = data.artists
    val hero = data.heroArtist ?: return
    val n = artists.size.coerceAtLeast(1)
    val heroIndex = 3 * n
    val d = geo.dp(229f)
    val pitch = geo.dp(254f)
    val colCx = geo.width / 2f + d / 2f
    val heroEndD = (geo.width * 0.36f).coerceIn(geo.dp(116f), geo.dp(156f))
    val heroEndCx = geo.dp(40f) + heroEndD / 2f
    val heroEndCy = geo.fy(381f) + heroEndD / 2f
    val density = LocalDensity.current
    val discDp = with(density) { d.toDp() }

    fun heroCenter(): FloatArray {
        val m = s.heroArtist.value
        val startCy = geo.height / 2f + (heroIndex - s.spin.value) * pitch
        return floatArrayOf(lerpF(colCx, heroEndCx, m), lerpF(startCy, heroEndCy, m), lerpF(d, heroEndD, m))
    }

    // the artist page leaves sliding left, every piece of it; the covers come in from the right
    Box(modifier = Modifier.fillMaxSize().slideAway { reveal.exit.value }) {
        if (visible(spinAnim)) {
            Text(
                stringResource(R.string.rc_story_again),
                style = recapBold(48f, lineHeight = 46f),
                modifier = Modifier.at(geo.inset, geo.top + geo.dp(118f)).lineMotion(spinAnim, 0, 2, exitToDp = -140f),
            )
            Text(
                stringResource(R.string.rc_story_this_artist),
                style = recapBold(62f, lineHeight = 58f),
                modifier = Modifier.at(geo.inset, geo.fy(578f)).lineMotion(spinAnim, 1, 2, exitToDp = -140f),
            )
            // the column, endlessly climbing; the hero slot is drawn on its own below
            val first by remember { derivedStateOf { floor(s.spin.value).toInt() - 3 } }
            for (j in first..first + 6) {
                if (j == heroIndex) continue
                key(j) {
                    val artist = artists[Math.floorMod(j, n)]
                    Picture(
                        url = artist.thumbnailUrl,
                        size = 544,
                        shape = CircleShape,
                        modifier =
                            Modifier
                                .requiredSize(discDp)
                                .at(0f, 0f)
                                .graphicsLayer {
                                    val e = easeOutCubic(spinAnim.enter.value)
                                    val x = easeInCubic(spinAnim.exit.value)
                                    translationX = colCx - d / 2f + (1f - e) * geo.dp(120f) + x * geo.width * 0.6f
                                    translationY = geo.height / 2f + (j - s.spin.value) * pitch - d / 2f
                                    alpha = e * (1f - x)
                                },
                    )
                }
            }
        }

        // the highlight: rings breaking out of the chosen circle
        Spacer(
            modifier =
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val g = s.spinGlow.value
                        if (g <= 0f || g >= 1f || s.heroArtist.value > 0.6f) return@drawBehind
                        val c = heroCenter()
                        for (k in 0 until 3) {
                            val t = ((g - k * 0.16f) / 0.68f).coerceIn(0f, 1f)
                            if (t <= 0f || t >= 1f) continue
                            drawCircle(
                                Color.White,
                                radius = c[2] / 2f * (1f + 0.9f * easeOutCubic(t)),
                                center = Offset(c[0], c[1]),
                                style = Stroke(width = geo.dp(5f) * (1f - t) + 1f),
                                alpha = 0.7f * (1f - t),
                            )
                        }
                    },
        )

        if (visible(reveal)) {
            ArtistReveal(
                s = s,
                data = data,
                hero = hero,
                anim = reveal,
                cx = heroEndCx,
                cy = heroEndCy,
                d = heroEndD,
                time = time,
                isYear = data.stats.range.kind == StatsRange.Kind.Year,
                bottomInsetDp = bottomInsetDp,
            )
        }

        // the hero itself
        Picture(
            url = hero.thumbnailUrl,
            size = 544,
            shape = CircleShape,
            modifier =
                Modifier
                    .requiredSize(discDp)
                    .at(0f, 0f)
                    .graphicsLayer {
                        val c = heroCenter()
                        val pulse = 1f + 0.07f * sin(PI.toFloat() * s.spinGlow.value.coerceIn(0f, 0.5f) * 2f)
                        val k = c[2] / d * pulse
                        translationX = c[0] - d / 2f + (1f - easeOutCubic(spinAnim.enter.value)) * geo.dp(120f)
                        translationY = c[1] - d / 2f
                        scaleX = k
                        scaleY = k
                        alpha = easeOutCubic(spinAnim.enter.value)
                    },
        )
    }
}

@Composable
private fun ArtistReveal(
    s: StoryState,
    data: RecapStoryData,
    hero: RecapArtist,
    anim: PageAnim,
    cx: Float,
    cy: Float,
    d: Float,
    time: RecapTime,
    isYear: Boolean,
    bottomInsetDp: Dp = 0.dp,
) {
    val geo = s.geo
    val drag = { s.dragX }
    val n = 6
    val density = LocalDensity.current
    val song = hero.topSong

    Column(modifier = Modifier.at(geo.inset, geo.top + geo.dp(92f)).padding(end = 36.dp)) {
        Text(
            stringResource(R.string.rc_story_recognize_artist),
            style = recapBold(34f, lineHeight = 37f),
            modifier = Modifier.lineMotion(anim, 0, n, enterFromDp = 90f, drag = drag),
        )
        Text(
            stringResource(if (isYear) R.string.rc_story_favorite_artist_year else R.string.rc_story_favorite_artist),
            style = recapBold(26f, lineHeight = 28f).copy(color = Color.White.copy(alpha = 0.72f)),
            modifier = Modifier.padding(top = 4.dp).lineMotion(anim, 1, n, enterFromDp = 90f, drag = drag),
        )
    }

    // the most played song slides out from behind the photo, tilted, with its label
    if (song != null) {
        val coverD = d * 0.62f
        val endCx = cx + coverD
        val endCy = cy - coverD * 0.75f
        Picture(
            url = song.thumbnailUrl,
            size = 240,
            shape = RoundedCornerShape(16.dp),
            modifier =
                Modifier
                    .requiredSize(with(density) { coverD.toDp() })
                    .at(0f, 0f)
                    .graphicsLayer {
                        val t = stagger(anim.enter.value, 2, n)
                        val e = easeOutCubic(t)
                        translationX = lerpF(cx, endCx, e) - coverD / 2f + drag()
                        translationY = lerpF(cy, endCy, e) - coverD / 2f
                        rotationZ = CoverTilt * e
                        val k = 0.85f + 0.15f * e
                        scaleX = k
                        scaleY = k
                        alpha = (t * 2.5f).coerceAtMost(1f)
                    },
        )
        // the label sits off the cover's right edge, turned with it: the cover's own corner,
        // rotated the same way, is where it starts
        val turn = Math.toRadians(CoverTilt.toDouble())
        val ax = coverD / 2f + geo.dp(10f)
        val ay = -coverD / 2f + geo.dp(2f)
        val labelX = endCx + ax * cos(turn).toFloat() - ay * sin(turn).toFloat()
        val labelY = endCy + ax * sin(turn).toFloat() + ay * cos(turn).toFloat()
        Column(
            modifier =
                Modifier
                    .at(labelX, labelY)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        rotationZ = CoverTilt
                        val e = easeOutCubic(stagger(anim.enter.value, 3, n))
                        alpha = e
                        // slides out along its own line, from the cover
                        val back = (1f - e) * geo.dp(24f)
                        translationX = -back * cos(turn).toFloat() + drag()
                        translationY = -back * sin(turn).toFloat()
                    },
        ) {
            Text(song.title, style = recapBold(12f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(120.dp))
            Text(pluralStringResource(R.plurals.rc_story_plays, song.plays, song.plays), style = recapBold(12f))
        }
    }

    val palette = remember(s.paletteTo) { s.paletteTo.textColors() }
    val topOffsetDp = with(density) { (cy + d / 2f + geo.dp(10f)).toDp() }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topOffsetDp, bottom = bottomInsetDp + 12.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 36.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) {
                BasicText(
                    text = hero.name,
                    style = recapBold(64f, lineHeight = 66f, tracking = -2.6f),
                    maxLines = 2,
                    autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 64.sp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .lineMotion(anim, 4, n, enterFromDp = 90f, drag = drag)
                            .gradientToWhite(
                                colors = { palette },
                                whiteness = { ((anim.enter.value - 0.62f) / 0.38f).coerceIn(0f, 1f) },
                                time = time,
                            ),
                )
            }
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.lineMotion(anim, 5, n, enterFromDp = 90f, drag = drag)) {
                OdometerText("${hero.plays}", recapBold(26f), progress = { stagger(anim.enter.value, 5, n) })
                Text(" " + stringResource(R.string.rc_story_x_plays), style = recapBold(26f))
            }
        }
        ArtistDeckSection(
            s = s,
            data = data,
            anim = anim,
            drag = drag,
            heroCx = cx,
            heroCy = cy,
            heroD = d,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Songs: the tilted grid, then "Hear the melody..", then the #1 song

private const val GridTilt = -30f

// the top song's cover on the artist page leans like the song grid that follows it
private const val CoverTilt = -30f
private const val GridCols = 2
private const val GridRows = 4

@Composable
private fun SongSequence(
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

    Box(modifier = Modifier.fillMaxSize().zoomBlurOut { songPage.exit.value }) {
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
                                        val gy = ((r + if (c % 2 != 0) 0.5f else 0f) * rowPitch + column(c)) * zoomSpread
                                        translationX = cx + gx * cosT - gy * sinT - cover / 2f + enterX(c)
                                        translationY = cy + gx * sinT + gy * cosT - cover / 2f
                                        rotationZ = GridTilt
                                        // magnifying zoom: surrounding tiles dim and recede as #1 zooms in
                                        val dist = hypot(c.toFloat(), r.toFloat()) / 5f
                                        val p = ((s.gridPick.value - (1f - dist) * 0.35f) / 0.65f).coerceIn(0f, 1f)
                                        val k = 1f - 0.25f * easeInCubic(p)
                                        scaleX = k
                                        scaleY = k
                                        alpha = (1f - p) * (1f - 0.55f * pickEase)
                                    },
                        )
                    }
                }
            }
            Column(modifier = Modifier.at(geo.inset, geo.fy(628f)).padding(end = 36.dp)) {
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
                        alpha = easeOutCubic(stagger(grid.enter.value, GridCols, 2 * GridCols + 1, length = 0.7f))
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
    Column(modifier = Modifier.at(geo.dp(33f), geo.fy(456f)).padding(end = 36.dp)) {
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.lineMotion(anim, 2, n, drag = drag)) {
            OdometerText("${hero.plays}", recapBold(46f), progress = { stagger(anim.enter.value, 2, n) })
            Text(" " + stringResource(R.string.rc_story_plays_bang), style = recapBold(46f))
        }
        Text(
            stringResource(if (isYear) R.string.rc_story_favourite_song_year else R.string.rc_story_favourite_song),
            style = recapBold(26f, lineHeight = 28f).copy(color = Color.White.copy(alpha = 0.72f)),
            modifier = Modifier.padding(top = 2.dp).lineMotion(anim, 3, n, drag = drag),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Obsession & Discoveries

@Composable
private fun RepeatPage(
    s: StoryState,
    data: RecapStoryData,
    bottomInsetDp: Dp = 0.dp,
) {
    val repeat = data.stats.repeat ?: return
    val geo = s.geo
    val anim = s.pages[P_REPEAT]
    val drag = { s.dragX }
    val innerDrag = { 0f }
    val n = 4
    val topInsetDp = with(LocalDensity.current) { (geo.top + geo.dp(88f)).toDp() }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topInsetDp, bottom = bottomInsetDp + 16.dp, start = 36.dp, end = 36.dp)
            .slideAway { anim.exit.value },
    ) {
        val coverSize = minOf(
            (maxWidth * 0.72f).coerceIn(200.dp, 300.dp),
            (maxHeight * 0.44f).coerceIn(170.dp, 300.dp),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = drag() }
                .clip(RoundedCornerShape(26.dp))
                .background(Color.Black.copy(alpha = 0.34f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(26.dp))
                .padding(20.dp),
        ) {
            Text(
                stringResource(R.string.rc_story_repeat_label),
                style = MonoHint.copy(fontSize = 15.sp, color = Color.White.copy(alpha = 0.72f)),
                textAlign = TextAlign.Center,
                modifier = Modifier.lineMotion(anim, 0, n, exitToDp = 0f, drag = innerDrag),
            )
            Spacer(Modifier.height(18.dp))
            Picture(
                url = repeat.song.thumbnailUrl,
                size = 544,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .size(coverSize)
                    .lineMotion(anim, 1, n, exitToDp = 0f, drag = innerDrag),
            )
            Spacer(Modifier.height(18.dp))
            BasicText(
                text = repeat.song.title,
                style = recapBold(34f, lineHeight = 38f, tracking = -1.3f).copy(textAlign = TextAlign.Center),
                maxLines = 2,
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 34.sp),
                modifier = Modifier.fillMaxWidth().lineMotion(anim, 2, n, exitToDp = 0f, drag = innerDrag),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                repeat.song.artistName,
                style = recapBold(18f).copy(color = Color.White.copy(alpha = 0.72f)),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.lineMotion(anim, 2, n, exitToDp = 0f, drag = innerDrag),
            )
            Spacer(Modifier.height(18.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.lineMotion(anim, 3, n, exitToDp = 0f, drag = innerDrag),
            ) {
                OdometerText("${repeat.plays}", recapBold(50f), progress = { stagger(anim.enter.value, 3, n) })
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.rc_story_repeat_plays_on, DateLong.format(repeat.date)),
                    style = recapBold(17f, lineHeight = 21f).copy(color = Color.White.copy(alpha = 0.8f)),
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun DiscoveriesPage(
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
private fun SharePillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Share,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.rc_story_share),
            style = recapBold(14f, lineHeight = 16f),
        )
    }
}

@Composable
private fun ReceiptPage(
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
                    translationY = (1f - e) * size.height + easeInCubic(anim.exit.value) * size.height * 1.1f
                },
    ) {
        Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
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
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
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
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        AsyncImage(
            model = url?.resize(96, 96),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            placeholder = ColorPainter(Color(0xFFE53935)),
            error = ColorPainter(Color(0xFFE53935)),
            modifier = Modifier.size(18.dp).clip(shape),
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
private fun EndPage(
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