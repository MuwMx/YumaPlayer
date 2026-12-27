// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AppFontPreference
import re.muwmix.yuma.constants.CustomFontNameKey
import re.muwmix.yuma.constants.CustomFontUriKey
import re.muwmix.yuma.constants.CustomThemeColorKey
import re.muwmix.yuma.constants.DotMatrixAccentsKey
import re.muwmix.yuma.constants.DynamicThemeKey
import re.muwmix.yuma.constants.FontPreferenceKey
import re.muwmix.yuma.constants.SliderStyle
import re.muwmix.yuma.constants.SliderStyleKey
import re.muwmix.yuma.constants.UiDesignTokensKey
import re.muwmix.yuma.ui.component.PreferenceGroup
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.component.YumaElasticSlider
import re.muwmix.yuma.ui.component.YumaGooSwitch
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.YumaDesignPreset
import re.muwmix.yuma.ui.theme.YumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaDesignTokensCodec
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.utils.PreferenceStore
import re.muwmix.yuma.utils.dataStore

internal fun applyYumaDesignPreset(
    context: Context,
    preset: YumaDesignPreset,
): YumaDesignTokens {
    val updated = preset.tokens.sanitized()
    PreferenceStore.launchEdit(context.dataStore) {
        this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
        this[DotMatrixAccentsKey] = updated.dotMatrixAccentsEnabled
        if (updated.customAccentHex != null) {
            this[DynamicThemeKey] = false
            this[CustomThemeColorKey] = "#${updated.customAccentHex}"
        } else {
            this[DynamicThemeKey] = true
            this.remove(CustomThemeColorKey)
        }
        when (updated.fontId) {
            "default", null -> {
                this[FontPreferenceKey] = AppFontPreference.DEFAULT.name
                this[CustomFontUriKey] = ""
                this[CustomFontNameKey] = ""
            }
            "system" -> this[FontPreferenceKey] = AppFontPreference.SYSTEM.name
        }
        this[SliderStyleKey] =
            when (preset) {
                YumaDesignPreset.DEFAULT -> SliderStyle.Stardust.name
                YumaDesignPreset.STRICT_MONOCHROME -> SliderStyle.Standard.name
                YumaDesignPreset.PASTEL_PIXEL -> SliderStyle.Pixel.name
            }
    }
    return updated
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PresetChipRow(
    selectedTokens: YumaDesignTokens,
    onApplyPreset: (YumaDesignPreset) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PresetChip(
            label = stringResource(R.string.ui_customizer_preset_default),
            selected = selectedTokens == YumaDesignPreset.DEFAULT.tokens,
            onClick = { onApplyPreset(YumaDesignPreset.DEFAULT) },
        )
        PresetChip(
            label = stringResource(R.string.ui_customizer_preset_monochrome),
            selected = selectedTokens == YumaDesignPreset.STRICT_MONOCHROME.tokens,
            onClick = { onApplyPreset(YumaDesignPreset.STRICT_MONOCHROME) },
        )
        PresetChip(
            label = stringResource(R.string.ui_customizer_preset_pastel_pixel),
            selected = selectedTokens == YumaDesignPreset.PASTEL_PIXEL.tokens,
            onClick = { onApplyPreset(YumaDesignPreset.PASTEL_PIXEL) },
        )
    }
}

@Composable
internal fun CustomizerPresetsSection(
    draftTokens: YumaDesignTokens,
    onApplyPreset: (YumaDesignPreset) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.ui_customizer_section_presets),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            YumaButton(
                onClick = { onApplyPreset(YumaDesignPreset.DEFAULT) },
                variant = YumaButtonVariant.Ghost,
            ) {
                Icon(
                    painter = painterResource(R.drawable.restore),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(stringResource(R.string.ui_customizer_reset))
            }
        }
        PresetChipRow(
            selectedTokens = draftTokens,
            onApplyPreset = onApplyPreset,
        )
    }
}

@Composable
internal fun CustomizerStyleSection(
    draftTokens: YumaDesignTokens,
    onDraftChange: (YumaDesignTokens) -> Unit,
    onPersistTokens: (YumaDesignTokens) -> Unit,
    onDotMatrixAccentsChange: (Boolean) -> Unit,
    pixelMascotOverlayEnabled: Boolean,
    onPixelMascotOverlayEnabledChange: (Boolean) -> Unit,
    isMascotDismissed: Boolean,
    onRestoreMascotNow: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.ui_customizer_section_style),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        PreferenceGroup(horizontalPadding = 0.dp) {
            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.ui_customizer_hard_shadow)) },
                    checked = draftTokens.hardShadowEnabled,
                    onCheckedChange = { enabled ->
                        val updated = draftTokens.copy(hardShadowEnabled = enabled).sanitized()
                        onDraftChange(updated)
                        onPersistTokens(updated)
                    },
                )
            }
            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.dot_matrix_accents)) },
                    description = stringResource(R.string.dot_matrix_accents_desc),
                    checked = draftTokens.dotMatrixAccentsEnabled,
                    onCheckedChange = { enabled ->
                        val updated = draftTokens.copy(dotMatrixAccentsEnabled = enabled).sanitized()
                        onDraftChange(updated)
                        onDotMatrixAccentsChange(enabled)
                    },
                )
            }
            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.pixel_mascot_overlay_title)) },
                    description = stringResource(R.string.pixel_mascot_overlay_subtitle),
                    checked = pixelMascotOverlayEnabled,
                    onCheckedChange = onPixelMascotOverlayEnabledChange,
                )
            }
        }
        if (isMascotDismissed) {
            YumaButton(
                onClick = onRestoreMascotNow,
                variant = YumaButtonVariant.Secondary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    painter = painterResource(R.drawable.auto_awesome),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(stringResource(R.string.pixel_mascot_restore_now))
            }
        }
    }
}

@Composable
internal fun CustomizerSection(
    title: String,
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
    content: @Composable () -> Unit,
) {
    val cardShape = rememberYumaCardShape(tokens = tokens)
    val isPixel = tokens.pixelCornersEnabled
    val hasBorder = tokens.borderWidthDp > 0.01f && tokens.surfaceBorderAlpha > 0.01f
    val borderColor = MaterialTheme.colorScheme.outline.copy(alpha = tokens.surfaceBorderAlpha)
    val surfaceBg = LocalYumaSurfaceColor.current
        .takeOrElse { MaterialTheme.colorScheme.surfaceContainer }
        .copy(alpha = 1f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 2.dp, bottom = 2.dp)
                .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
                .then(
                    if (isPixel) {
                        Modifier.yumaPixelSurface(
                            backgroundColor = surfaceBg,
                            borderColor = if (hasBorder) borderColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0f),
                            borderWidth = tokens.borderWidthDp.dp,
                            cornerRadiusDp = tokens.cornerRadiusDp,
                            tokens = tokens,
                        )
                    } else {
                        Modifier.yumaGlassCard(shape = cardShape)
                    },
                )
                .padding(tokens.cardPaddingDp.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun PresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    YumaChip(
        label = label,
        selected = selected,
        onClick = onClick,
    )
}

@Composable
internal fun CustomizerSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        YumaElasticSlider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            onValueChangeFinished = onValueChangeFinished,
        )
    }
}

@Composable
internal fun CustomizerToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .yumaClickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        YumaGooSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
