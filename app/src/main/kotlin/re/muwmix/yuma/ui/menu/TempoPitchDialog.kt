/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package re.muwmix.yuma.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackParameters
import re.muwmix.yuma.R
import re.muwmix.yuma.audiodsp.VarispeedEffect
import re.muwmix.yuma.audiodsp.VarispeedEffectsState
import re.muwmix.yuma.audiodsp.VarispeedPreset
import re.muwmix.yuma.audiodsp.VarispeedPresets
import re.muwmix.yuma.ui.component.YumaAlertDialog
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.component.YumaElasticSlider
import re.muwmix.yuma.ui.component.YumaGooSwitch
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.theme.yumaToggleable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

private const val SliderStep = 0.01f

@Composable
fun TempoPitchDialog(onDismiss: () -> Unit) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val effect by VarispeedEffectsState.state.collectAsStateWithLifecycle()
    val scopedMediaId by VarispeedEffectsState.scopedMediaId.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val currentMediaId = mediaMetadata?.id ?: playerConnection.player.currentMediaItem?.mediaId
    val thisTrackOnly = currentMediaId != null && scopedMediaId == currentMediaId

    val clearLegacyPlaybackParameters: () -> Unit =
        remember(playerConnection) {
            {
                val player = playerConnection.player
                if (player.playbackParameters != PlaybackParameters.DEFAULT) {
                    player.playbackParameters = PlaybackParameters.DEFAULT
                }
            }
        }

    val applyEffect: (VarispeedEffect) -> Unit =
        remember(playerConnection, clearLegacyPlaybackParameters) {
            { updated ->
                VarispeedEffectsState.setEffect(updated)
                clearLegacyPlaybackParameters()
            }
        }

    val applyPreset: (VarispeedPreset) -> Unit =
        remember(playerConnection, clearLegacyPlaybackParameters) {
            { preset ->
                VarispeedEffectsState.applyPreset(preset)
                clearLegacyPlaybackParameters()
            }
        }

    YumaAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.tempo_and_pitch))
        },
        dismissButton = {
            YumaButton(
                onClick = {
                    VarispeedEffectsState.reset()
                    clearLegacyPlaybackParameters()
                },
                variant = YumaButtonVariant.Ghost,
            ) {
                Text(stringResource(R.string.reset))
            }
        },
        confirmButton = {
            YumaButton(
                onClick = onDismiss,
                variant = YumaButtonVariant.Primary,
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.varispeed_presets_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        VarispeedPresets.All.forEach { preset ->
                            val labelRes = presetLabelRes(preset)
                            YumaChip(
                                label = if (labelRes != null) stringResource(labelRes) else preset.label,
                                selected = VarispeedPresets.matching(effect)?.id == preset.id,
                                onClick = { applyPreset(preset) },
                            )
                        }
                    }
                }

                HorizontalDivider()

                VarispeedParameterControl(
                    iconRes = R.drawable.speed,
                    title = stringResource(R.string.varispeed_speed_and_pitch),
                    valueText = String.format(Locale.US, "x%.2f", effect.speed),
                    value = effect.speed,
                    valueRange = VarispeedEffect.MIN_SPEED..VarispeedEffect.MAX_SPEED,
                    buttonStep = 0.01f,
                    onValueChange = { speed -> applyEffect(effect.copy(speed = speed)) },
                )

                HorizontalDivider()

                VarispeedParameterControl(
                    iconRes = R.drawable.waves,
                    title = stringResource(R.string.varispeed_reverb),
                    valueText = String.format(Locale.US, "%.0f%%", effect.reverb * 100f),
                    value = effect.reverb,
                    valueRange = VarispeedEffect.MIN_REVERB..VarispeedEffect.MAX_REVERB,
                    buttonStep = 0.05f,
                    onValueChange = { reverb -> applyEffect(effect.copy(reverb = reverb)) },
                )

                HorizontalDivider()

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .yumaToggleable(
                                value = thisTrackOnly,
                                enabled = currentMediaId != null,
                                role = Role.Switch,
                                onValueChange = { checked ->
                                    VarispeedEffectsState.setTrackScope(currentMediaId, checked)
                                },
                            )
                            .padding(vertical = 4.dp),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.varispeed_this_track_only),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (thisTrackOnly) {
                            Text(
                                text = stringResource(R.string.varispeed_this_track_only_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    YumaGooSwitch(
                        checked = thisTrackOnly,
                        onCheckedChange = null,
                        enabled = currentMediaId != null,
                    )
                }
            }
        },
    )
}

@Composable
private fun VarispeedParameterControl(
    iconRes: Int,
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    buttonStep: Float,
    onValueChange: (Float) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.End,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(
                enabled = value > valueRange.start,
                onClick = {
                    onValueChange(snapValue(value - buttonStep, SliderStep, valueRange))
                },
            ) {
                Icon(
                    painter = painterResource(R.drawable.remove),
                    contentDescription = null,
                )
            }
            YumaElasticSlider(
                value = value,
                onValueChange = { raw ->
                    val updated = snapValue(raw, SliderStep, valueRange)
                    if (abs(updated - value) >= SliderStep * 0.5f) {
                        onValueChange(updated)
                    }
                },
                valueRange = valueRange,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                enabled = value < valueRange.endInclusive,
                onClick = {
                    onValueChange(snapValue(value + buttonStep, SliderStep, valueRange))
                },
            ) {
                Icon(
                    painter = painterResource(R.drawable.add),
                    contentDescription = null,
                )
            }
        }
    }
}

private fun snapValue(
    value: Float,
    step: Float,
    range: ClosedFloatingPointRange<Float>,
): Float = (round(value / step) * step).coerceIn(range.start, range.endInclusive)

private fun presetLabelRes(preset: VarispeedPreset): Int? =
    when (preset) {
        VarispeedPresets.Original -> R.string.varispeed_preset_original
        VarispeedPresets.ReverbOnly -> R.string.varispeed_preset_reverb_only
        VarispeedPresets.SpedUp -> R.string.varispeed_preset_sped_up
        VarispeedPresets.SpedUpReverb -> R.string.varispeed_preset_sped_up_reverb
        VarispeedPresets.Slowed -> R.string.varispeed_preset_slowed
        VarispeedPresets.SlowedReverb -> R.string.varispeed_preset_slowed_reverb
        else -> null
    }
