/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.audiolab

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.audiodsp.AudioLabEqPreset
import re.muwmix.yuma.audiodsp.AudioLabEqPresets
import re.muwmix.yuma.audiodsp.AudioLabEqSettings
import re.muwmix.yuma.audiodsp.StandardEqFrequencies
import re.muwmix.yuma.ui.component.ListPreference
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import java.util.Locale

@Composable
internal fun AudioLabEqSection(
    eq: AudioLabEqSettings,
    onEnabledChange: (Boolean) -> Unit,
    onPresetSelected: (AudioLabEqPreset) -> Unit,
    onPreampChange: (Float) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onReset: () -> Unit,
    customPresets: List<AudioLabEqPreset> = emptyList(),
    onCustomPresetSelected: (AudioLabEqPreset) -> Unit = onPresetSelected,
    onSaveProfileClick: () -> Unit = {},
    onExportClick: () -> Unit = {},
    onImportClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val builtinIds = AudioLabEqPresets.All.map { it.id }.toSet()
    val customIds = customPresets.map { it.id }.toSet()
    val allPresets = AudioLabEqPresets.All + customPresets.filterNot { it.id in builtinIds }
    PreferenceGroup(
        title = stringResource(R.string.audio_lab_eq_title),
        modifier = modifier.animateContentSize(SettingsAnimations.resizeSpring()),
    ) {
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_lab_eq_enabled)) },
                description = stringResource(
                    if (eq.enabled) R.string.audio_lab_eq_status_dsp_active else R.string.audio_lab_eq_status_system_active,
                ),
                icon = { Icon(painterResource(R.drawable.equalizer), null) },
                checked = eq.enabled,
                onCheckedChange = onEnabledChange,
            )
        }
        item(visible = eq.enabled) {
            ListPreference(
                title = { Text(stringResource(R.string.audio_lab_eq_preset)) },
                icon = { Icon(painterResource(R.drawable.tune), null) },
                selectedValue = allPresets.firstOrNull { it.id == eq.presetId } ?: AudioLabEqPresets.Flat,
                values = allPresets,
                valueText = { preset -> eqPresetLabel(preset) },
                onValueSelected = { preset ->
                    if (preset.id in customIds) {
                        onCustomPresetSelected(preset)
                    } else {
                        onPresetSelected(preset)
                    }
                },
            )
        }
        item(visible = eq.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_eq_preamp),
                value = eq.preampDb,
                range = -12f..12f,
                valueText = String.format(Locale.US, "%+.1f dB", eq.preampDb),
                onValueChange = onPreampChange,
            )
        }
        item(visible = eq.enabled) {
            EqBandsCard(
                bandGainsDb = eq.bandGainsDb,
                onBandGainChange = onBandGainChange,
            )
        }
        item(visible = eq.enabled) {
            PreferenceEntry(
                title = { Text(stringResource(R.string.audio_lab_eq_reset)) },
                icon = { Icon(painterResource(R.drawable.replay), null) },
                onClick = onReset,
            )
        }
        item(visible = eq.enabled) {
            PreferenceEntry(
                title = { Text(stringResource(R.string.eq_save_profile)) },
                icon = { Icon(painterResource(R.drawable.bookmark), null) },
                onClick = onSaveProfileClick,
            )
        }
        item(visible = eq.enabled) {
            PreferenceEntry(
                title = { Text(stringResource(R.string.eq_export)) },
                icon = { Icon(painterResource(R.drawable.download), null) },
                onClick = onExportClick,
            )
        }
        item(visible = eq.enabled) {
            PreferenceEntry(
                title = { Text(stringResource(R.string.eq_import)) },
                icon = { Icon(painterResource(R.drawable.playlist_import), null) },
                onClick = onImportClick,
            )
        }
    }
}

@Composable
private fun EqBandsCard(
    bandGainsDb: List<Float>,
    onBandGainChange: (Int, Float) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    val surfaceColor = MaterialTheme.colorScheme.surface

    PreferenceEntry(
        title = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = SettingsDimensions.RowTextSpacing, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StandardEqFrequencies.forEachIndexed { index, freq ->
                    val gain = bandGainsDb.getOrElse(index) { 0f }.coerceIn(-12f, 12f)
                    val label = if (freq >= 1000) "${freq / 1000}k" else "$freq"
                    Column(
                        modifier = Modifier.width(42.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(128.dp)
                                .pointerInput(index) {
                                    detectTapGestures { offset ->
                                        val norm = (1f - offset.y / size.height).coerceIn(0f, 1f)
                                        onBandGainChange(index, (norm * 24f - 12f).coerceIn(-12f, 12f))
                                    }
                                }
                                .pointerInput(index) {
                                    detectVerticalDragGestures { change, _ ->
                                        change.consume()
                                        val norm = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                                        onBandGainChange(index, (norm * 24f - 12f).coerceIn(-12f, 12f))
                                    }
                                },
                        ) {
                            val cx = size.width * 0.5f
                            val top = 12.dp.toPx()
                            val bottom = size.height - 12.dp.toPx()
                            val midY = (top + bottom) * 0.5f
                            val norm = ((gain + 12f) / 24f).coerceIn(0f, 1f)
                            val thumbY = bottom - norm * (bottom - top)
                            drawLine(
                                color = trackColor,
                                start = Offset(cx, top),
                                end = Offset(cx, bottom),
                                strokeWidth = 6.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = primary,
                                start = Offset(cx, midY),
                                end = Offset(cx, thumbY),
                                strokeWidth = 6.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            drawCircle(color = surfaceColor, radius = 10.dp.toPx(), center = Offset(cx, thumbY))
                            drawCircle(color = primary, radius = 7.dp.toPx(), center = Offset(cx, thumbY))
                        }
                        Spacer(Modifier.height(SettingsDimensions.RowTextSpacing))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun eqPresetLabel(preset: AudioLabEqPreset): String = when (preset.id) {
    "flat" -> stringResource(R.string.audio_lab_preset_flat)
    "bass_boost" -> stringResource(R.string.audio_lab_preset_bass_boost)
    "vocal" -> stringResource(R.string.audio_lab_preset_vocal)
    "treble_boost" -> stringResource(R.string.audio_lab_preset_treble_boost)
    "warm" -> stringResource(R.string.audio_lab_preset_warm)
    "studio" -> stringResource(R.string.audio_lab_preset_studio)
    "club" -> stringResource(R.string.audio_lab_preset_club)
    "acoustic" -> stringResource(R.string.audio_lab_preset_acoustic)
    else -> preset.name
}
