// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.rukamori.archivetune.R
import java.time.DayOfWeek
import kotlin.math.roundToInt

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
