/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.audiolab

import androidx.compose.animation.animateContentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import re.muwmix.yuma.R
import re.muwmix.yuma.audiodsp.EightDParams
import re.muwmix.yuma.audiodsp.LoudnessParams
import re.muwmix.yuma.audiodsp.ReverbParams
import re.muwmix.yuma.audiodsp.SpatialMode
import re.muwmix.yuma.audiodsp.SpatialParams
import re.muwmix.yuma.ui.component.EnumListPreference
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.settings.SettingsAnimations
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun AudioLabSpatialSection(
    spatial: SpatialParams,
    isPlaying: Boolean,
    onUpdate: ((SpatialParams) -> SpatialParams) -> Unit,
    modifier: Modifier = Modifier,
) {
    PreferenceGroup(
        title = stringResource(R.string.audio_lab_spatial_title),
        modifier = modifier.animateContentSize(SettingsAnimations.resizeSpring()),
    ) {
        item {
            FxPictureSegment {
                SpatialPicture(spatial = spatial, isPlaying = isPlaying)
            }
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_lab_spatial_enabled)) },
                description = stringResource(R.string.audio_lab_spatial_subtitle),
                icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                checked = spatial.enabled,
                onCheckedChange = { enabled -> onUpdate { it.copy(enabled = enabled) } },
            )
        }
        item(visible = spatial.enabled) {
            EnumListPreference(
                title = { Text(stringResource(R.string.audio_lab_spatial_mode)) },
                icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                selectedValue = spatial.mode,
                valueText = { mode ->
                    when (mode) {
                        SpatialMode.Crossfeed -> stringResource(R.string.audio_lab_spatial_mode_crossfeed)
                        SpatialMode.Speakers -> stringResource(R.string.audio_lab_spatial_mode_speakers)
                    }
                },
                onValueSelected = { mode -> onUpdate { it.copy(mode = mode) } },
            )
        }
        item(visible = spatial.enabled && spatial.mode == SpatialMode.Crossfeed) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_spatial_cutoff),
                value = spatial.cutoffHz,
                range = 200f..2000f,
                valueText = "${spatial.cutoffHz.roundToInt()} Hz",
                onValueChange = { v -> onUpdate { it.copy(cutoffHz = v) } },
            )
        }
        item(visible = spatial.enabled && spatial.mode == SpatialMode.Crossfeed) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_spatial_feed),
                value = spatial.feedDb,
                range = 0f..12f,
                valueText = String.format(Locale.US, "%.1f dB", spatial.feedDb),
                onValueChange = { v -> onUpdate { it.copy(feedDb = v) } },
            )
        }
        item(visible = spatial.enabled && spatial.mode == SpatialMode.Speakers) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_spatial_speaker_angle),
                value = spatial.speakerAngle,
                range = 10f..60f,
                valueText = "${spatial.speakerAngle.roundToInt()}°",
                onValueChange = { v -> onUpdate { it.copy(speakerAngle = v) } },
            )
        }
        item(visible = spatial.enabled && spatial.mode == SpatialMode.Speakers) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_spatial_amount),
                value = spatial.amount,
                range = 0f..1f,
                valueText = "${(spatial.amount * 100).roundToInt()}%",
                onValueChange = { v -> onUpdate { it.copy(amount = v) } },
            )
        }
        item(visible = spatial.enabled) {
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_lab_spatial_surround)) },
                checked = spatial.surround,
                onCheckedChange = { surround -> onUpdate { it.copy(surround = surround) } },
            )
        }
        item(visible = spatial.enabled) {
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_lab_spatial_mono)) },
                checked = spatial.mono,
                onCheckedChange = { mono -> onUpdate { it.copy(mono = mono) } },
            )
        }
    }
}

@Composable
internal fun AudioLabReverbSection(
    reverb: ReverbParams,
    isPlaying: Boolean,
    onUpdate: ((ReverbParams) -> ReverbParams) -> Unit,
    modifier: Modifier = Modifier,
) {
    PreferenceGroup(
        title = stringResource(R.string.audio_lab_reverb_title),
        modifier = modifier.animateContentSize(SettingsAnimations.resizeSpring()),
    ) {
        item {
            FxPictureSegment {
                ReverbPicture(reverb = reverb, isPlaying = isPlaying)
            }
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_lab_reverb_enabled)) },
                description = stringResource(R.string.audio_lab_reverb_subtitle),
                icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                checked = reverb.enabled,
                onCheckedChange = { enabled -> onUpdate { it.copy(enabled = enabled) } },
            )
        }
        item(visible = reverb.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_reverb_mix),
                value = reverb.mix,
                range = 0f..1f,
                valueText = "${(reverb.mix * 100).roundToInt()}%",
                onValueChange = { v -> onUpdate { it.copy(mix = v) } },
            )
        }
        item(visible = reverb.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_reverb_room_size),
                value = reverb.roomSize,
                range = 0f..1f,
                valueText = "${(reverb.roomSize * 100).roundToInt()}%",
                onValueChange = { v -> onUpdate { it.copy(roomSize = v) } },
            )
        }
        item(visible = reverb.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_reverb_damping),
                value = reverb.damping,
                range = 0f..1f,
                valueText = "${(reverb.damping * 100).roundToInt()}%",
                onValueChange = { v -> onUpdate { it.copy(damping = v) } },
            )
        }
        item(visible = reverb.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_reverb_width),
                value = reverb.width,
                range = 0f..1f,
                valueText = "${(reverb.width * 100).roundToInt()}%",
                onValueChange = { v -> onUpdate { it.copy(width = v) } },
            )
        }
        item(visible = reverb.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_reverb_predelay),
                value = reverb.preDelayMs,
                range = 0f..100f,
                valueText = "${reverb.preDelayMs.roundToInt()} ms",
                onValueChange = { v -> onUpdate { it.copy(preDelayMs = v) } },
            )
        }
        item(visible = reverb.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_reverb_low_cut),
                value = reverb.lowCutHz,
                range = 20f..1000f,
                valueText = "${reverb.lowCutHz.roundToInt()} Hz",
                onValueChange = { v -> onUpdate { it.copy(lowCutHz = v) } },
            )
        }
    }
}

@Composable
internal fun AudioLabLoudnessSection(
    loudness: LoudnessParams,
    reductionDbProvider: () -> Float,
    isPlaying: Boolean,
    onUpdate: ((LoudnessParams) -> LoudnessParams) -> Unit,
    modifier: Modifier = Modifier,
) {
    PreferenceGroup(
        title = stringResource(R.string.audio_lab_loudness_title),
        modifier = modifier.animateContentSize(SettingsAnimations.resizeSpring()),
    ) {
        item {
            FxPictureSegment {
                LoudnessPicture(
                    loudness = loudness,
                    reductionDbProvider = reductionDbProvider,
                    isPlaying = isPlaying,
                )
            }
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_lab_loudness_enabled)) },
                description = stringResource(R.string.audio_lab_loudness_subtitle),
                icon = { Icon(painterResource(R.drawable.volume_up), null) },
                checked = loudness.enabled,
                onCheckedChange = { enabled -> onUpdate { it.copy(enabled = enabled) } },
            )
        }
        item(visible = loudness.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_loudness_boost),
                value = loudness.boostDb,
                range = 0f..12f,
                valueText = String.format(Locale.US, "%.1f dB", loudness.boostDb),
                onValueChange = { v -> onUpdate { it.copy(boostDb = v) } },
            )
        }
        item(visible = loudness.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_loudness_compression),
                value = loudness.compression,
                range = 0f..1f,
                valueText = "${(loudness.compression * 100).roundToInt()}%",
                onValueChange = { v -> onUpdate { it.copy(compression = v) } },
            )
        }
        item(visible = loudness.enabled) {
            ReductionReadoutEntry(
                title = stringResource(R.string.audio_lab_loudness_reduction),
                isPlaying = isPlaying,
                reductionDbProvider = reductionDbProvider,
            )
        }
        item(visible = loudness.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_loudness_threshold),
                value = loudness.thresholdDb,
                range = -60f..0f,
                valueText = String.format(Locale.US, "%.1f dB", loudness.thresholdDb),
                onValueChange = { v -> onUpdate { it.copy(thresholdDb = v) } },
            )
        }
        item(visible = loudness.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_loudness_ratio),
                value = loudness.ratio,
                range = 1f..20f,
                valueText = String.format(Locale.US, "%.1f:1", loudness.ratio),
                onValueChange = { v -> onUpdate { it.copy(ratio = v) } },
            )
        }
        item(visible = loudness.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_loudness_attack),
                value = loudness.attackMs,
                range = 0.5f..200f,
                valueText = String.format(Locale.US, "%.0f ms", loudness.attackMs),
                onValueChange = { v -> onUpdate { it.copy(attackMs = v) } },
            )
        }
        item(visible = loudness.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_loudness_release),
                value = loudness.releaseMs,
                range = 5f..1000f,
                valueText = String.format(Locale.US, "%.0f ms", loudness.releaseMs),
                onValueChange = { v -> onUpdate { it.copy(releaseMs = v) } },
            )
        }
        item(visible = loudness.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_loudness_knee),
                value = loudness.kneeDb,
                range = 0f..24f,
                valueText = String.format(Locale.US, "%.1f dB", loudness.kneeDb),
                onValueChange = { v -> onUpdate { it.copy(kneeDb = v) } },
            )
        }
        item(visible = loudness.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_loudness_makeup),
                value = loudness.makeupDb,
                range = 0f..24f,
                valueText = String.format(Locale.US, "%.1f dB", loudness.makeupDb),
                onValueChange = { v -> onUpdate { it.copy(makeupDb = v) } },
            )
        }
        item(visible = loudness.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_loudness_sidechain),
                value = loudness.sidechainHz,
                range = 20f..2000f,
                valueText = "${loudness.sidechainHz.roundToInt()} Hz",
                onValueChange = { v -> onUpdate { it.copy(sidechainHz = v) } },
            )
        }
    }
}

@Composable
internal fun AudioLabEightDSection(
    eightD: EightDParams,
    isPlaying: Boolean,
    onUpdate: ((EightDParams) -> EightDParams) -> Unit,
    modifier: Modifier = Modifier,
) {
    PreferenceGroup(
        title = stringResource(R.string.audio_lab_eight_d_title),
        modifier = modifier.animateContentSize(SettingsAnimations.resizeSpring()),
    ) {
        item {
            FxPictureSegment {
                EightDPicture(eightD = eightD, isPlaying = isPlaying)
            }
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_lab_eight_d_enabled)) },
                description = stringResource(R.string.audio_lab_eight_d_subtitle),
                icon = { Icon(painterResource(R.drawable.speed), null) },
                checked = eightD.enabled,
                onCheckedChange = { enabled -> onUpdate { it.copy(enabled = enabled) } },
            )
        }
        item(visible = eightD.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_eight_d_speed),
                value = eightD.rotationSpeedHz,
                range = 0.05f..1f,
                valueText = String.format(Locale.US, "%.2f Hz", eightD.rotationSpeedHz),
                onValueChange = { v -> onUpdate { it.copy(rotationSpeedHz = v) } },
            )
        }
        item(visible = eightD.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_eight_d_depth),
                value = eightD.depth,
                range = 0f..1f,
                valueText = "${(eightD.depth * 100).roundToInt()}%",
                onValueChange = { v -> onUpdate { it.copy(depth = v) } },
            )
        }
        item(visible = eightD.enabled) {
            FxSliderEntry(
                title = stringResource(R.string.audio_lab_eight_d_reverb),
                value = eightD.reverbLevel,
                range = 0f..1f,
                valueText = "${(eightD.reverbLevel * 100).roundToInt()}%",
                onValueChange = { v -> onUpdate { it.copy(reverbLevel = v) } },
            )
        }
    }
}
