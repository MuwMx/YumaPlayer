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
import androidx.compose.ui.platform.LocalConfiguration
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
import java.time.format.TextStyle as JavaTextStyle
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

@Composable
internal fun HeyPage(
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
internal fun JourneyPage(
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
internal fun MonthPage(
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
        Column(modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()) {
            Text(
                stringResource(R.string.rc_story_month_is, data.monthName),
                style = recapBold(44f),
                textAlign = TextAlign.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp)
                    .lineMotion(anim, 0, n, enterFromDp = 70f, drag = drag),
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
                modifier = Modifier
                    .padding(start = 6.dp)
                    .lineMotion(anim, 2, n, drag = drag),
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
                    val fill = Brush.horizontalGradient(
                        listOf(
                            Color(0xFF46E68F),
                            Color(0xFF88FF76),
                            Color(0xFFD4FF73)
                        )
                    )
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
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.55f),
                                    Color.Transparent
                                ),
                                start = Offset(sweep - size.height * 1.6f, 0f),
                                end = Offset(sweep + size.height * 0.4f, size.height),
                            ),
                            size = bar,
                            cornerRadius = r,
                        )
                        drawRoundRect(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.35f),
                                    Color.Transparent
                                ), endY = size.height * 0.6f
                            ),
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
internal fun WeekdayPage(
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
            modifier = Modifier
                .fillMaxWidth()
                .lineMotion(anim, 1, n, drag = drag),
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
internal fun RhythmPage(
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
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val peakMonthName = Month.of((peakMonthIdx % 12) + 1).getDisplayName(JavaTextStyle.FULL, locale)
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
                modifier = Modifier
                    .fillMaxWidth()
                    .lineMotion(anim, 1, n, drag = drag),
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
            modifier = Modifier
                .fillMaxWidth()
                .lineMotion(anim, 3, n, drag = drag),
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
internal fun HabitsPage(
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
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val is24Hour = DateFormat.is24HourFormat(context)
    val formattedTime = remember(first.timestampMs, is24Hour, locale) {
        val pattern = if (is24Hour) "MMM d, HH:mm" else "MMM d, h:mm a"
        storedMillisToDateTime(first.timestampMs)
            .format(DateTimeFormatter.ofPattern(pattern, locale))
    }
    val topOffsetDp = with(LocalDensity.current) { (av[1] + av[2] / 2f + geo.dp(26f)).toDp() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topOffsetDp, bottom = bottomInsetDp + 16.dp, start = 36.dp, end = 36.dp)
            .slideAway { anim.exit.value },
    ) {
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
        RecapSpotlightCard(
            coverUrl = first.song.thumbnailUrl,
            title = first.song.title,
            subtitle = first.song.artistName,
            titleAlignment = TextAlign.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .lineMotion(anim, 2, n, enterFromDp = 40f, drag = drag),
            footer = {
                Text(
                    text = "${pluralStringResource(R.plurals.rc_story_plays, first.song.plays, first.song.plays)} · ${formatHoursMinutes(first.song.playTimeMs)}",
                    style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.68f)),
                    textAlign = TextAlign.Center,
                )
            },
        )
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
