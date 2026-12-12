/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.StatPeriod
import moe.rukamori.archivetune.db.entities.EventWithSong
import moe.rukamori.archivetune.ui.component.YumaChip
import moe.rukamori.archivetune.ui.component.YumaDropdownMenu
import moe.rukamori.archivetune.ui.component.YumaDropdownMenuItem
import moe.rukamori.archivetune.ui.screens.OptionStats
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
internal fun StatsPeriodSelector(
    selectedOption: OptionStats,
    indexChips: Int,
    firstEvent: EventWithSong?,
    onSelectionChange: (OptionStats) -> Unit,
    onValueUpdate: (Int) -> Unit,
    modifier: Modifier = Modifier,
    currentDate: LocalDateTime = remember { LocalDateTime.now() },
) {
    val weeklyDates =
        remember(currentDate, firstEvent) {
            val first = firstEvent ?: return@remember emptyList<Pair<Int, String>>()
            generateSequence(currentDate) { it.minusWeeks(1) }
                .takeWhile { it.isAfter(first.event.timestamp.minusWeeks(1)) }
                .mapIndexed { index, date ->
                    val endDate = date.plusWeeks(1).minusDays(1).coerceAtMost(currentDate)
                    val formatter = DateTimeFormatter.ofPattern("dd MMM")
                    val startDateFormatted = formatter.format(date)
                    val endDateFormatted = formatter.format(endDate)
                    val text =
                        when {
                            date.year != currentDate.year -> "$startDateFormatted, ${date.year} - $endDateFormatted, ${endDate.year}"
                            date.month != endDate.month -> "$startDateFormatted - $endDateFormatted"
                            else -> "${date.dayOfMonth} - $endDateFormatted"
                        }
                    Pair(index, text)
                }.toList()
        }

    val monthlyDates =
        remember(currentDate, firstEvent) {
            val first = firstEvent ?: return@remember emptyList<Pair<Int, String>>()
            generateSequence(currentDate.plusMonths(1).withDayOfMonth(1).minusDays(1)) { it.minusMonths(1) }
                .takeWhile { it.isAfter(first.event.timestamp.withDayOfMonth(1)) }
                .mapIndexed { index, date ->
                    val formatter = DateTimeFormatter.ofPattern("MMM")
                    val text = if (date.year != currentDate.year) "${formatter.format(date)} ${date.year}" else formatter.format(date)
                    Pair(index, text)
                }.toList()
        }

    val yearlyDates =
        remember(currentDate, firstEvent) {
            val first = firstEvent ?: return@remember emptyList<Pair<Int, String>>()
            generateSequence(currentDate.plusYears(1).withDayOfYear(1).minusDays(1)) { it.minusYears(1) }
                .takeWhile { it.isAfter(first.event.timestamp) }
                .mapIndexed { index, date -> Pair(index, "${date.year}") }
                .toList()
        }

    val chips = when (selectedOption) {
        OptionStats.WEEKS -> weeklyDates
        OptionStats.MONTHS -> monthlyDates
        OptionStats.YEARS -> yearlyDates
        OptionStats.CONTINUOUS -> listOf(
            StatPeriod.WEEK_1.ordinal to pluralStringResource(R.plurals.n_week, 1, 1),
            StatPeriod.MONTH_1.ordinal to pluralStringResource(R.plurals.n_month, 1, 1),
            StatPeriod.MONTH_3.ordinal to pluralStringResource(R.plurals.n_month, 3, 3),
            StatPeriod.MONTH_6.ordinal to pluralStringResource(R.plurals.n_month, 6, 6),
            StatPeriod.YEAR_1.ordinal to pluralStringResource(R.plurals.n_year, 1, 1),
            StatPeriod.ALL.ordinal to stringResource(R.string.filter_all),
        )
    }
    val options = listOf(
        OptionStats.CONTINUOUS to stringResource(id = R.string.continuous),
        OptionStats.WEEKS to stringResource(R.string.weeks),
        OptionStats.MONTHS to stringResource(R.string.months),
        OptionStats.YEARS to stringResource(R.string.years),
    )

    val animationsDisabled = LocalAnimationsDisabled.current
    var expandIconDegree by remember { mutableFloatStateOf(0f) }
    val rotationState = animateFloatAsState(
        targetValue = expandIconDegree,
        animationSpec = if (animationsDisabled) snap() else tween(durationMillis = 400),
        label = "statsOptionExpandRotation",
    )
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            YumaChip(
                label = when (selectedOption) {
                    OptionStats.WEEKS -> stringResource(id = R.string.weeks)
                    OptionStats.MONTHS -> stringResource(id = R.string.months)
                    OptionStats.YEARS -> stringResource(id = R.string.years)
                    OptionStats.CONTINUOUS -> stringResource(id = R.string.continuous)
                },
                selected = expanded,
                onClick = {
                    expanded = !expanded
                    expandIconDegree -= 180f
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.expand_more),
                        contentDescription = null,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { rotationZ = rotationState.value },
                    )
                },
            )

            YumaDropdownMenu(
                expanded = expanded,
                onDismissRequest = {
                    expanded = false
                    expandIconDegree -= 180f
                },
            ) {
                options.forEach { option ->
                    YumaDropdownMenuItem(
                        text = option.second,
                        selected = selectedOption == option.first,
                        onClick = {
                            onSelectionChange(option.first)
                            expandIconDegree -= 180f
                            expanded = false
                        },
                    )
                }
            }
        }

        AnimatedContent(
            targetState = selectedOption,
            transitionSpec = { slideInHorizontally() + fadeIn() togetherWith slideOutHorizontally() + fadeOut() },
            label = "statsPeriodChips",
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Spacer(Modifier.width(0.dp))
                chips.forEach { (value, label) ->
                    YumaChip(
                        label = label,
                        selected = indexChips == value,
                        onClick = { onValueUpdate(value) },
                    )
                }
                Spacer(Modifier.width(4.dp))
            }
        }
    }
}
