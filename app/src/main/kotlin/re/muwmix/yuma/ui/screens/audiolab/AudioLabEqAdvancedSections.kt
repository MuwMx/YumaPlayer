// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.audiolab

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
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
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val ReductionMeterHeight = 3.dp
private const val ReductionMeterMaxDb = 24f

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
                bipolar = true,
            )
        }
        item(visible = expanded) {
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_lab_stereo_width_enabled)) },
                description = stringResource(R.string.audio_lab_stereo_width_subtitle),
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
                icon = null,
                selectedValue = filterMode,
                valueText = { mode ->
                    when (mode) {
                        EqFilterMode.RBJ -> stringResource(R.string.audio_lab_filter_mode_rbj)
                        EqFilterMode.MATCHED_VICANEK -> stringResource(R.string.audio_lab_filter_mode_matched)
                    }
                },
                onValueSelected = onFilterModeChange,
                inlineValue = true,
            )
        }
        item(visible = expanded) {
            PreferenceEntry(
                title = { Text(stringResource(R.string.eq_open_system_equalizer)) },
                trailingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                },
                onClick = onOpenSystemEqualizer,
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
    val reductionState = rememberLiveReductionState(isPlaying, reductionDbProvider)
    val tokens = LocalYumaDesignTokens.current
    val colorScheme = MaterialTheme.colorScheme
    val meterShape = remember(tokens.pixelCornersEnabled) {
        if (tokens.pixelCornersEnabled) RectangleShape else RoundedCornerShape(percent = 50)
    }
    val meterTrackColor = colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
    val meterFillColor = colorScheme.primary

    PreferenceEntry(
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = title, modifier = Modifier.weight(1f))
                ReductionReadoutText(reductionState)
            }
        },
        content = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = SettingsDimensions.SpaceXS)
                    .height(ReductionMeterHeight)
                    .clip(meterShape)
                    .drawBehind {
                        val fraction = (reductionState.value / ReductionMeterMaxDb).coerceIn(0f, 1f)
                        drawRect(color = meterTrackColor)
                        if (fraction > 0f) {
                            drawRect(
                                color = meterFillColor,
                                topLeft = Offset.Zero,
                                size = Size(size.width * fraction, size.height),
                            )
                        }
                    },
            )
        },
    )
}

@Composable
private fun ReductionReadoutText(reductionState: State<Float>) {
    val reduction = reductionState.value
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
}

@Composable
private fun rememberLiveReductionState(
    isPlaying: Boolean,
    provider: () -> Float,
): State<Float> {
    val currentProvider by rememberUpdatedState(provider)
    return produceState(initialValue = 0f, key1 = isPlaying) {
        if (!isPlaying) {
            value = 0f
            return@produceState
        }
        while (true) {
            val raw = currentProvider()
            value = if (raw.isFinite()) raw.coerceIn(0f, ReductionMeterMaxDb) else 0f
            delay(66L)
        }
    }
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