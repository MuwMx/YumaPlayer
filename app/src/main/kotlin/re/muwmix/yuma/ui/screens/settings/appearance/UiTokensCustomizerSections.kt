// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AppFontPreference
import re.muwmix.yuma.constants.PixelMascotOverlayEnabledKey
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.component.YumaElasticSlider
import re.muwmix.yuma.ui.component.YumaGooSwitch
import re.muwmix.yuma.ui.component.mascot.YumaMascotDismissStore
import re.muwmix.yuma.ui.theme.YumaDesignPreset
import re.muwmix.yuma.ui.theme.YumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaDesignTokensCodec
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.utils.rememberPreference
import kotlin.time.Duration.Companion.milliseconds

internal val CustomizerAccentSwatches = listOf(
    "ED5564", // Yuma red
    "4A90D9", // Blue
    "1DB954", // Green
    "9B59B6", // Purple
    "F4B8D4", // Pastel pink
    "A8D8EA", // Pastel sky
    "E0E0E0", // Light monochrome
    "2B2B2B", // Dark monochrome
)

@OptIn(ExperimentalLayoutApi::class)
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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PresetChip(
                label = stringResource(R.string.ui_customizer_preset_default),
                selected = draftTokens == YumaDesignPreset.DEFAULT.tokens,
                onClick = { onApplyPreset(YumaDesignPreset.DEFAULT) },
            )
            PresetChip(
                label = stringResource(R.string.ui_customizer_preset_monochrome),
                selected = draftTokens == YumaDesignPreset.STRICT_MONOCHROME.tokens,
                onClick = { onApplyPreset(YumaDesignPreset.STRICT_MONOCHROME) },
            )
            PresetChip(
                label = stringResource(R.string.ui_customizer_preset_pastel_pixel),
                selected = draftTokens == YumaDesignPreset.PASTEL_PIXEL.tokens,
                onClick = { onApplyPreset(YumaDesignPreset.PASTEL_PIXEL) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomizerAccentSection(
    draftTokens: YumaDesignTokens,
    hexInput: String,
    hexError: String?,
    onHexInputChange: (String) -> Unit,
    onApplyAccentHex: (String) -> Unit,
    onApplyHexInput: () -> Unit,
) {
    CustomizerSection(title = stringResource(R.string.ui_customizer_section_accent)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CustomizerAccentSwatches.forEach { hex ->
                val color = YumaDesignTokensCodec.hexToColorOrNull(hex) ?: Color.Gray
                val isSelected = draftTokens.customAccentHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .yumaClickable { onApplyAccentHex(hex) }
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            painter = painterResource(R.drawable.check),
                            contentDescription = null,
                            tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = hexInput,
                onValueChange = onHexInputChange,
                label = { Text(stringResource(R.string.ui_customizer_hex_label)) },
                prefix = { Text("#") },
                isError = hexError != null,
                supportingText = hexError?.let { msg -> { Text(msg) } },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            YumaButton(
                onClick = onApplyHexInput,
                variant = YumaButtonVariant.Primary,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text(stringResource(R.string.ui_customizer_apply))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomizerFontSection(
    draftTokens: YumaDesignTokens,
    fontPreference: AppFontPreference,
    customFontName: String,
    fontError: String?,
    onSelectFontPreference: (AppFontPreference) -> Unit,
    onPickFont: () -> Unit,
    onDotMatrixToggle: (Boolean) -> Unit,
) {
    CustomizerSection(title = stringResource(R.string.ui_customizer_section_font)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            YumaChip(
                label = stringResource(R.string.font_preference_default),
                selected = fontPreference == AppFontPreference.DEFAULT,
                onClick = { onSelectFontPreference(AppFontPreference.DEFAULT) },
            )
            YumaChip(
                label = stringResource(R.string.font_preference_system),
                selected = fontPreference == AppFontPreference.SYSTEM,
                onClick = { onSelectFontPreference(AppFontPreference.SYSTEM) },
            )
            YumaChip(
                label = stringResource(R.string.font_preference_custom),
                selected = fontPreference == AppFontPreference.CUSTOM,
                onClick = onPickFont,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = customFontName.ifBlank {
                    draftTokens.fontId?.takeUnless { it == "default" || it == "system" }
                        ?: stringResource(R.string.custom_font_desc)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            YumaButton(
                onClick = onPickFont,
                variant = YumaButtonVariant.Ghost,
            ) {
                Text(stringResource(R.string.ui_customizer_pick_font))
            }
        }

        fontError?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        CustomizerToggleRow(
            label = stringResource(R.string.dot_matrix_accents),
            checked = draftTokens.dotMatrixAccentsEnabled,
            onCheckedChange = onDotMatrixToggle,
        )
    }
}

@Composable
internal fun CustomizerStyleSection(
    draftTokens: YumaDesignTokens,
    onDraftChange: (YumaDesignTokens) -> Unit,
    onPersistTokens: (YumaDesignTokens) -> Unit,
) {
    var pixelMascotOverlayEnabled by rememberPreference(PixelMascotOverlayEnabledKey, defaultValue = true)
    val dismissedUntilMs by YumaMascotDismissStore.dismissedUntilMs.collectAsStateWithLifecycle()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(dismissedUntilMs) {
        val current = System.currentTimeMillis()
        nowMs = current
        val remainingMs = dismissedUntilMs - current
        if (remainingMs > 0L) {
            delay(remainingMs.milliseconds)
            nowMs = System.currentTimeMillis()
        }
    }
    val isMascotDismissed = dismissedUntilMs > nowMs

    CustomizerSection(title = stringResource(R.string.ui_customizer_section_style)) {
        CustomizerToggleRow(
            label = stringResource(R.string.pixel_mascot_overlay_title),
            checked = pixelMascotOverlayEnabled,
            onCheckedChange = { pixelMascotOverlayEnabled = it },
        )
        Text(
            text = stringResource(R.string.pixel_mascot_overlay_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isMascotDismissed) {
            YumaButton(
                onClick = { YumaMascotDismissStore.restoreNow() },
                variant = YumaButtonVariant.Secondary,
            ) {
                Text(stringResource(R.string.pixel_mascot_restore_now))
            }
        }
        CustomizerToggleRow(
            label = stringResource(R.string.ui_customizer_hard_shadow),
            checked = draftTokens.hardShadowEnabled,
            onCheckedChange = { enabled ->
                val updated = draftTokens.copy(hardShadowEnabled = enabled).sanitized()
                onDraftChange(updated)
                onPersistTokens(updated)
            },
        )
    }
}

@Composable
internal fun CustomizerSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        content()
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
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .yumaClickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        YumaGooSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
