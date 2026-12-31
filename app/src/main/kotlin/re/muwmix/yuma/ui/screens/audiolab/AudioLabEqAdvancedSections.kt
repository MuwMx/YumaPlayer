// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.audiolab

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import re.muwmix.yuma.R
import re.muwmix.yuma.audiodsp.EqFilterMode
import re.muwmix.yuma.audiodsp.LimiterParams
import re.muwmix.yuma.audiodsp.StereoWidthParams
import re.muwmix.yuma.ui.component.EnumListPreference
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.settings.SettingsAnimations
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun AudioLabLimiterSection(
    limiter: LimiterParams,
    isPlaying: Boolean,
    reductionDbProvider: () -> Float,
    onUpdate: (LimiterParams) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val summary = if (limiter.enabled) {
        String.format(Locale.US, "%.1f dB · %.0f ms", limiter.ceilingDb, limiter.releaseMs)
    } else {
        stringResource(R.string.disabled)
    }
    PreferenceGroup(
        modifier = modifier.animateContentSize(SettingsAnimations.resizeSpring()),
    ) {
        item {
            CollapsibleSectionHeader(
                title = stringResource(R.string.audio_lab_limiter_title),
                summary = summary,
                iconRes = R.drawable.graphic_eq,
                expanded = expanded,
                onToggle = { expanded = !expanded },
            )
        }
        item(visible = expanded) {
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_lab_limiter_enabled)) },
                description = stringResource(R.string.audio_lab_limiter_subtitle),
                icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                checked = limiter.enabled,
                onCheckedChange = { enabled -> onUpdate(limiter.copy(enabled = enabled)) },
            )
        }
        item(visible = expanded && limiter.enabled) {
            ReductionReadoutEntry(
                title = stringResource(R.string.audio_lab_limiter_reduction),
                isPlaying = isPlaying,
                reductionDbProvider = reductionDbProvider,
            )
        }
        item(visible = expanded && limiter.enabled) {
            EqSliderEntry(
                title = stringResource(R.string.audio_lab_limiter_ceiling),
                value = limiter.ceilingDb,
                range = -6f..0f,
                valueText = { String.format(Locale.US, "%.1f dB", it) },
                onValueChangeFinished = { value ->
                    onUpdate(limiter.copy(ceilingDb = value.coerceIn(-6f, 0f)))
                },
            )
        }
        item(visible = expanded && limiter.enabled) {
            EqSliderEntry(
                title = stringResource(R.string.audio_lab_limiter_release),
                value = limiter.releaseMs,
                range = 20f..500f,
                valueText = { "${it.roundToInt()} ms" },
                onValueChangeFinished = { value ->
                    onUpdate(limiter.copy(releaseMs = value.coerceIn(20f, 500f)))
                },
            )
        }
    }
}

@Composable
internal fun AudioLabBalanceStereoSection(
    balance: Float,
    stereoWidth: StereoWidthParams,
    onBalanceChange: (Float) -> Unit,
    onUpdateStereoWidth: (StereoWidthParams) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val centerLabel = stringResource(R.string.audio_lab_balance_center)
    val balanceSummary = formatBalanceValue(balance, centerLabel)
    val widthSummary = if (stereoWidth.enabled) {
        String.format(Locale.US, "%d%%", (stereoWidth.width * 100f).roundToInt())
    } else {
        stringResource(R.string.disabled)
    }
    PreferenceGroup(
        modifier = modifier.animateContentSize(SettingsAnimations.resizeSpring()),
    ) {
        item {
            CollapsibleSectionHeader(
                title = stringResource(R.string.audio_lab_balance_width_title),
                summary = "$balanceSummary · $widthSummary",
                iconRes = R.drawable.equalizer,
                expanded = expanded,
                onToggle = { expanded = !expanded },
            )
        }
        item(visible = expanded) {
            EqSliderEntry(
                title = stringResource(R.string.audio_lab_balance_label),
                value = balance,
                range = -1f..1f,
                valueText = { value -> formatBalanceValue(value, centerLabel) },
                onValueChangeFinished = { value -> onBalanceChange(value.coerceIn(-1f, 1f)) },
                detent = 0f,
                detentThreshold = 0.04f,
            )
        }
        item(visible = expanded) {
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_lab_stereo_width_enabled)) },
                description = stringResource(R.string.audio_lab_stereo_width_subtitle),
                icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                checked = stereoWidth.enabled,
                onCheckedChange = { enabled -> onUpdateStereoWidth(stereoWidth.copy(enabled = enabled)) },
            )
        }
        item(visible = expanded && stereoWidth.enabled) {
            EqSliderEntry(
                title = stringResource(R.string.audio_lab_stereo_width_width),
                value = stereoWidth.width,
                range = 0f..1.5f,
                valueText = { String.format(Locale.US, "%.2f", it) },
                onValueChangeFinished = { value ->
                    onUpdateStereoWidth(stereoWidth.copy(width = value.coerceIn(0f, 1.5f)))
                },
            )
        }
        item(visible = expanded && stereoWidth.enabled) {
            EqSliderEntry(
                title = stringResource(R.string.audio_lab_stereo_width_crossover),
                value = stereoWidth.crossoverHz,
                range = 60f..300f,
                valueText = { "${it.roundToInt()} Hz" },
                onValueChangeFinished = { value ->
                    onUpdateStereoWidth(stereoWidth.copy(crossoverHz = value.coerceIn(60f, 300f)))
                },
            )
        }
    }
}

@Composable
internal fun AudioLabEngineSection(
    filterMode: EqFilterMode,
    onFilterModeChange: (EqFilterMode) -> Unit,
    onOpenSystemEqualizer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val modeLabel = when (filterMode) {
        EqFilterMode.RBJ -> stringResource(R.string.audio_lab_filter_mode_rbj)
        EqFilterMode.MATCHED_VICANEK -> stringResource(R.string.audio_lab_filter_mode_matched)
    }
    PreferenceGroup(
        modifier = modifier.animateContentSize(SettingsAnimations.resizeSpring()),
    ) {
        item {
            CollapsibleSectionHeader(
                title = stringResource(R.string.audio_lab_engine_title),
                summary = modeLabel,
                iconRes = R.drawable.tune,
                expanded = expanded,
                onToggle = { expanded = !expanded },
            )
        }
        item(visible = expanded) {
            EnumListPreference(
                title = { Text(stringResource(R.string.audio_lab_filter_mode)) },
                icon = { Icon(painterResource(R.drawable.tune), null) },
                selectedValue = filterMode,
                valueText = { mode ->
                    when (mode) {
                        EqFilterMode.RBJ -> stringResource(R.string.audio_lab_filter_mode_rbj)
                        EqFilterMode.MATCHED_VICANEK -> stringResource(R.string.audio_lab_filter_mode_matched)
                    }
                },
                onValueSelected = onFilterModeChange,
            )
        }
        item(visible = expanded) {
            PreferenceEntry(
                title = { Text(stringResource(R.string.eq_open_system_equalizer)) },
                icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                onClick = onOpenSystemEqualizer,
                showChevron = true,
            )
        }
    }
}

@Composable
private fun CollapsibleSectionHeader(
    title: String,
    summary: String?,
    iconRes: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    PreferenceEntry(
        title = { Text(title) },
        description = summary,
        icon = { Icon(painterResource(iconRes), null) },
        trailingContent = {
            Icon(
                painter = painterResource(
                    if (expanded) R.drawable.expand_less else R.drawable.expand_more,
                ),
                contentDescription = stringResource(
                    if (expanded) R.string.audio_lab_collapse_section else R.string.audio_lab_expand_section,
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        onClick = onToggle,
    )
}

@Composable
internal fun ReductionReadoutEntry(
    title: String,
    isPlaying: Boolean,
    reductionDbProvider: () -> Float,
) {
    val reduction = rememberLiveReductionDb(isPlaying, reductionDbProvider)
    PreferenceEntry(
        title = { Text(title) },
        trailingContent = {
            Text(
                text = String.format(Locale.US, "%.1f dB", reduction),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = if (reduction >= 0.05f) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.widthIn(min = 64.dp),
            )
        },
    )
}

@Composable
private fun rememberLiveReductionDb(
    isPlaying: Boolean,
    provider: () -> Float,
): Float {
    val currentProvider by rememberUpdatedState(provider)
    val state = produceState(initialValue = 0f, key1 = isPlaying) {
        if (!isPlaying) {
            value = 0f
            return@produceState
        }
        while (true) {
            val raw = currentProvider()
            value = if (raw.isFinite()) raw.coerceIn(0f, 24f) else 0f
            delay(66L)
        }
    }
    return state.value
}

private fun formatBalanceValue(value: Float, centerLabel: String): String {
    val clean = if (value.isFinite()) value.coerceIn(-1f, 1f) else 0f
    val percent = (abs(clean) * 100f).roundToInt()
    return when {
        percent == 0 -> centerLabel
        clean < 0f -> "L $percent%"
        else -> "R $percent%"
    }
}