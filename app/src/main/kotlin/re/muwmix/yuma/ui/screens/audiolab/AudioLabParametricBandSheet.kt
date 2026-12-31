// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.audiolab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.audiodsp.EqChannel
import re.muwmix.yuma.audiodsp.FilterType
import re.muwmix.yuma.audiodsp.ParametricEQ
import re.muwmix.yuma.audiodsp.ParametricEQBand
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.component.YumaPopupSheet
import re.muwmix.yuma.ui.settings.SettingsDimensions
import kotlin.math.ln
import kotlin.math.pow

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioLabParametricBandSheet(
    visible: Boolean,
    band: ParametricEQBand?,
    onUpdate: (ParametricEQBand) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var lastBand by remember { mutableStateOf(band) }
    LaunchedEffect(band) {
        if (band != null) lastBand = band
    }
    val displayed = band ?: lastBand
    if (displayed == null) return

    YumaPopupSheet(
        visible = visible,
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        ProvideTextStyle(
            MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = SettingsDimensions.BottomSheetTitleBottomPadding),
            ) {
                Text(stringResource(R.string.audio_lab_eq_band_edit_title))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = SettingsDimensions.BottomSheetListMaxHeight)
                .verticalScroll(rememberScrollState()),
        ) {
            PreferenceGroup(horizontalPadding = 0.dp) {
                item {
                    SwitchPreference(
                        title = { Text(stringResource(R.string.audio_lab_eq_band_enabled)) },
                        icon = { Icon(painterResource(R.drawable.equalizer), null) },
                        checked = displayed.enabled,
                        onCheckedChange = { enabled -> onUpdate(displayed.copy(enabled = enabled)) },
                    )
                }
                item {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.audio_lab_eq_band_type)) },
                        content = {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = SettingsDimensions.RowTextSpacing),
                                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.BadgeSpacing),
                                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BadgeSpacing),
                            ) {
                                FilterType.entries.forEach { type ->
                                    YumaChip(
                                        label = type.name,
                                        selected = displayed.filterType == type,
                                        onClick = { onUpdate(displayed.copy(filterType = type)) },
                                    )
                                }
                            }
                        },
                    )
                }
                item {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.audio_lab_eq_band_channel)) },
                        content = {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = SettingsDimensions.RowTextSpacing),
                                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.BadgeSpacing),
                                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BadgeSpacing),
                            ) {
                                EqChannel.entries.forEach { channel ->
                                    YumaChip(
                                        label = channel.name,
                                        selected = displayed.channel == channel,
                                        onClick = { onUpdate(displayed.copy(channel = channel)) },
                                    )
                                }
                            }
                        },
                    )
                }
                item {
                    EqSliderEntry(
                        title = stringResource(R.string.audio_lab_eq_band_frequency),
                        value = frequencyToSlider(displayed.frequency),
                        range = 0f..1f,
                        valueText = { norm -> formatEqFrequency(sliderToFrequency(norm)) },
                        onValueChangeFinished = { norm ->
                            onUpdate(displayed.copy(frequency = sliderToFrequency(norm)))
                        },
                    )
                }
                item {
                    EqSliderEntry(
                        title = stringResource(R.string.audio_lab_eq_band_gain),
                        value = displayed.gain.toFloat().coerceIn(
                            ParametricEQ.EDITOR_MIN_GAIN_DB.toFloat(),
                            ParametricEQ.EDITOR_MAX_GAIN_DB.toFloat(),
                        ),
                        range = ParametricEQ.EDITOR_MIN_GAIN_DB.toFloat()..ParametricEQ.EDITOR_MAX_GAIN_DB.toFloat(),
                        valueText = { formatEqDbWithUnit(it) },
                        onValueChangeFinished = { gain ->
                            onUpdate(
                                displayed.copy(
                                    gain = gain.coerceIn(
                                        ParametricEQ.EDITOR_MIN_GAIN_DB.toFloat(),
                                        ParametricEQ.EDITOR_MAX_GAIN_DB.toFloat(),
                                    ).toDouble(),
                                ),
                            )
                        },
                        detent = 0f,
                    )
                }
                item {
                    EqSliderEntry(
                        title = stringResource(R.string.audio_lab_eq_band_q),
                        value = displayed.q.toFloat().coerceIn(
                            ParametricEQ.EDITOR_MIN_Q.toFloat(),
                            ParametricEQ.EDITOR_MAX_Q.toFloat(),
                        ),
                        range = ParametricEQ.EDITOR_MIN_Q.toFloat()..ParametricEQ.EDITOR_MAX_Q.toFloat(),
                        valueText = { formatEqQ(it.toDouble()) },
                        onValueChangeFinished = { q ->
                            onUpdate(
                                displayed.copy(
                                    q = q.coerceIn(
                                        ParametricEQ.EDITOR_MIN_Q.toFloat(),
                                        ParametricEQ.EDITOR_MAX_Q.toFloat(),
                                    ).toDouble(),
                                ),
                            )
                        },
                    )
                }
            }

            Spacer(Modifier.height(SettingsDimensions.SpaceM))

            YumaButton(
                onClick = onDelete,
                variant = YumaButtonVariant.Destructive,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(painterResource(R.drawable.delete), contentDescription = null)
                Text(stringResource(R.string.audio_lab_eq_delete_band))
            }

            Spacer(Modifier.height(SettingsDimensions.SegmentGap))
        }
    }
}

private fun frequencyToSlider(frequencyHz: Double): Float {
    val clamped = if (frequencyHz.isFinite()) {
        frequencyHz.coerceIn(
            ParametricEQ.EDITOR_MIN_FREQUENCY_HZ,
            ParametricEQ.EDITOR_MAX_FREQUENCY_HZ,
        )
    } else {
        1000.0
    }
    return (
        ln(clamped / ParametricEQ.EDITOR_MIN_FREQUENCY_HZ) /
            ln(ParametricEQ.EDITOR_MAX_FREQUENCY_HZ / ParametricEQ.EDITOR_MIN_FREQUENCY_HZ)
        ).toFloat()
        .coerceIn(0f, 1f)
}

private fun sliderToFrequency(norm: Float): Double {
    val clamped = norm.coerceIn(0f, 1f).toDouble()
    return ParametricEQ.EDITOR_MIN_FREQUENCY_HZ *
        (ParametricEQ.EDITOR_MAX_FREQUENCY_HZ / ParametricEQ.EDITOR_MIN_FREQUENCY_HZ).pow(clamped)
}