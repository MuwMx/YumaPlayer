// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.YumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaDesignTokensCodec
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun CustomizerAdvancedSection(
    draftTokens: YumaDesignTokens,
    onDraftChange: (YumaDesignTokens) -> Unit,
    onPersistTokens: (YumaDesignTokens) -> Unit,
    importJsonInput: String,
    importError: String?,
    importSuccess: Boolean,
    fontError: String? = null,
    onImportJsonInputChange: (String) -> Unit,
    onPasteText: (String) -> Unit,
    onApplyImport: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val cardShape = rememberYumaCardShape(tokens = draftTokens)
    val isPixel = draftTokens.pixelCornersEnabled
    val hasBorder = draftTokens.borderWidthDp > 0.01f && draftTokens.surfaceBorderAlpha > 0.01f
    val borderColor = MaterialTheme.colorScheme.outline.copy(alpha = draftTokens.surfaceBorderAlpha)
    val surfaceBg = LocalYumaSurfaceColor.current
        .takeOrElse { MaterialTheme.colorScheme.surfaceContainer }
        .copy(alpha = 1f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 2.dp, bottom = 2.dp)
                .yumaClickable { expanded = !expanded }
                .yumaHardShadow(shape = cardShape, enabled = draftTokens.hardShadowEnabled)
                .then(
                    if (isPixel) {
                        Modifier.yumaPixelSurface(
                            backgroundColor = surfaceBg,
                            borderColor = if (hasBorder) borderColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0f),
                            borderWidth = draftTokens.borderWidthDp.dp,
                            cornerRadiusDp = draftTokens.cornerRadiusDp,
                            tokens = draftTokens,
                        )
                    } else {
                        Modifier.yumaGlassCard(shape = cardShape)
                    },
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.ui_customizer_section_advanced),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                painter = painterResource(
                    if (expanded) R.drawable.expand_less else R.drawable.expand_more,
                ),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                CustomizerGeometrySection(
                    draftTokens = draftTokens,
                    onDraftChange = onDraftChange,
                    onPersistTokens = onPersistTokens,
                )

                CustomizerIoSection(
                    draftTokens = draftTokens,
                    importJsonInput = importJsonInput,
                    importError = importError,
                    importSuccess = importSuccess,
                    fontError = fontError,
                    onImportJsonInputChange = onImportJsonInputChange,
                    onPasteText = onPasteText,
                    onApplyImport = onApplyImport,
                )
            }
        }
    }
}

@Composable
internal fun CustomizerGeometrySection(
    draftTokens: YumaDesignTokens,
    onDraftChange: (YumaDesignTokens) -> Unit,
    onPersistTokens: (YumaDesignTokens) -> Unit,
) {
    CustomizerSection(
        title = stringResource(R.string.ui_customizer_section_geometry),
        tokens = draftTokens,
    ) {
        CustomizerSliderRow(
            label = stringResource(R.string.ui_customizer_card_spacing),
            value = draftTokens.cardSpacingDp,
            valueRange = 0f..24f,
            valueText = "${draftTokens.cardSpacingDp.roundToInt()} dp",
            onValueChange = { onDraftChange(draftTokens.copy(cardSpacingDp = it)) },
            onValueChangeFinished = { onPersistTokens(draftTokens) },
        )
        CustomizerSliderRow(
            label = stringResource(R.string.ui_customizer_card_padding),
            value = draftTokens.cardPaddingDp,
            valueRange = 4f..28f,
            valueText = "${draftTokens.cardPaddingDp.roundToInt()} dp",
            onValueChange = { onDraftChange(draftTokens.copy(cardPaddingDp = it)) },
            onValueChangeFinished = { onPersistTokens(draftTokens) },
        )
        CustomizerSliderRow(
            label = stringResource(R.string.ui_customizer_section_spacing),
            value = draftTokens.sectionSpacingDp,
            valueRange = 4f..32f,
            valueText = "${draftTokens.sectionSpacingDp.roundToInt()} dp",
            onValueChange = { onDraftChange(draftTokens.copy(sectionSpacingDp = it)) },
            onValueChangeFinished = { onPersistTokens(draftTokens) },
        )
        CustomizerSliderRow(
            label = stringResource(R.string.ui_customizer_corner_radius),
            value = draftTokens.cornerRadiusDp,
            valueRange = 0f..32f,
            valueText = "${draftTokens.cornerRadiusDp.roundToInt()} dp",
            onValueChange = { onDraftChange(draftTokens.copy(cornerRadiusDp = it)) },
            onValueChangeFinished = { onPersistTokens(draftTokens) },
        )
        CustomizerSliderRow(
            label = stringResource(R.string.ui_customizer_artist_corner_radius),
            value = draftTokens.artistCornerRadiusDp,
            valueRange = 0f..64f,
            valueText = "${draftTokens.artistCornerRadiusDp.roundToInt()} dp",
            onValueChange = { onDraftChange(draftTokens.copy(artistCornerRadiusDp = it)) },
            onValueChangeFinished = { onPersistTokens(draftTokens) },
        )
        CustomizerSliderRow(
            label = stringResource(R.string.ui_customizer_border_width),
            value = draftTokens.borderWidthDp,
            valueRange = 0f..4f,
            valueText = String.format(Locale.US, "%.1f dp", draftTokens.borderWidthDp),
            onValueChange = { onDraftChange(draftTokens.copy(borderWidthDp = it)) },
            onValueChangeFinished = { onPersistTokens(draftTokens) },
        )
        CustomizerSliderRow(
            label = stringResource(R.string.ui_customizer_border_alpha),
            value = draftTokens.surfaceBorderAlpha,
            valueRange = 0f..1f,
            valueText = String.format(Locale.US, "%.2f", draftTokens.surfaceBorderAlpha),
            onValueChange = { onDraftChange(draftTokens.copy(surfaceBorderAlpha = it)) },
            onValueChangeFinished = { onPersistTokens(draftTokens) },
        )
        CustomizerSliderRow(
            label = stringResource(R.string.ui_customizer_bg_effect_alpha),
            value = draftTokens.bgEffectAlpha,
            valueRange = 0f..0.25f,
            valueText = String.format(Locale.US, "%.2f", draftTokens.bgEffectAlpha),
            onValueChange = { onDraftChange(draftTokens.copy(bgEffectAlpha = it)) },
            onValueChangeFinished = { onPersistTokens(draftTokens) },
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CustomizerToggleRow(
                label = stringResource(R.string.ui_customizer_pixel_corners),
                checked = draftTokens.pixelCornersEnabled,
                onCheckedChange = { enabled ->
                    val updated = draftTokens.copy(pixelCornersEnabled = enabled).sanitized()
                    onDraftChange(updated)
                    onPersistTokens(updated)
                },
            )
            AnimatedVisibility(visible = draftTokens.pixelCornersEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.ui_customizer_pixel_step),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    YumaDesignTokens.ALLOWED_PIXEL_STEPS.forEach { step ->
                        YumaChip(
                            label = "${step.roundToInt()} dp",
                            selected = draftTokens.pixelStepDp == step,
                            onClick = {
                                val updated = draftTokens.copy(pixelStepDp = step).sanitized()
                                onDraftChange(updated)
                                onPersistTokens(updated)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CustomizerIoSection(
    draftTokens: YumaDesignTokens,
    importJsonInput: String,
    importError: String?,
    importSuccess: Boolean,
    fontError: String? = null,
    onImportJsonInputChange: (String) -> Unit,
    onPasteText: (String) -> Unit,
    onApplyImport: () -> Unit,
) {
    val context = LocalContext.current

    CustomizerSection(
        title = stringResource(R.string.ui_customizer_section_io),
        tokens = draftTokens,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            YumaButton(
                onClick = {
                    val encoded = YumaDesignTokensCodec.encode(draftTokens)
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("YumaDesignTokens", encoded))
                    Toast.makeText(context, R.string.ui_customizer_copied, Toast.LENGTH_SHORT).show()
                },
                variant = YumaButtonVariant.Secondary,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    painter = painterResource(R.drawable.copy),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(stringResource(R.string.ui_customizer_copy_json))
            }

            YumaButton(
                onClick = {
                    val encoded = YumaDesignTokensCodec.encode(draftTokens)
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, encoded)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(sendIntent, null))
                    }
                },
                variant = YumaButtonVariant.Secondary,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(stringResource(R.string.ui_customizer_share_json))
            }
        }

        val fieldShape = rememberYumaCardShape(tokens = draftTokens)
        var isFocused by rememberSaveable { mutableStateOf(false) }
        val isPixel = draftTokens.pixelCornersEnabled
        val surfaceBg = LocalYumaSurfaceColor.current
            .takeOrElse { MaterialTheme.colorScheme.surfaceContainer }
            .copy(alpha = 1f)
        val fieldBorderColor = when {
            importError != null -> MaterialTheme.colorScheme.error
            isFocused -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outline.copy(
                alpha = draftTokens.surfaceBorderAlpha.coerceAtLeast(0.35f),
            )
        }
        val fieldBorderWidth = remember(draftTokens.borderWidthDp, isFocused, importError) {
            if (isFocused || importError != null) {
                draftTokens.borderWidthDp.coerceAtLeast(1.5f).dp
            } else {
                draftTokens.borderWidthDp.coerceAtLeast(1f).dp
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.ui_customizer_import_label),
                style = MaterialTheme.typography.labelMedium,
                color = if (importError != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .yumaHardShadow(shape = fieldShape, enabled = draftTokens.hardShadowEnabled)
                    .then(
                        if (isPixel) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = surfaceBg,
                                borderColor = fieldBorderColor,
                                borderWidth = fieldBorderWidth,
                                cornerRadiusDp = draftTokens.cornerRadiusDp,
                                tokens = draftTokens,
                            )
                        } else {
                            Modifier
                                .clip(fieldShape)
                                .background(surfaceBg)
                                .border(fieldBorderWidth, fieldBorderColor, fieldShape)
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (importJsonInput.isEmpty()) {
                    Text(
                        text = "{ ... }",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
                BasicTextField(
                    value = importJsonInput,
                    onValueChange = onImportJsonInputChange,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = FontFamily.Monospace,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused },
                )
            }
        }

        importError?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (importSuccess) {
            Text(
                text = stringResource(R.string.ui_customizer_import_success),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        fontError?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            YumaButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clip = clipboard?.primaryClip
                    val text = if (clip != null && clip.itemCount > 0) {
                        clip.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    } else {
                        ""
                    }
                    if (text.isNotBlank()) {
                        onPasteText(text)
                    }
                },
                variant = YumaButtonVariant.Secondary,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.ui_customizer_paste))
            }
            YumaButton(
                onClick = onApplyImport,
                variant = YumaButtonVariant.Primary,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.ui_customizer_import_apply))
            }
        }
    }
}
