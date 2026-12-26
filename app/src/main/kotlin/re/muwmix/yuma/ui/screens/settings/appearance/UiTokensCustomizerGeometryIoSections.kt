// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.PixelMascotOverlayEnabledKey
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.component.mascot.YumaMascotDismissStore
import re.muwmix.yuma.ui.theme.YumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaDesignTokensCodec
import re.muwmix.yuma.utils.rememberPreference
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@Composable
internal fun CustomizerGeometrySection(
    draftTokens: YumaDesignTokens,
    onDraftChange: (YumaDesignTokens) -> Unit,
    onPersistTokens: (YumaDesignTokens) -> Unit,
) {
    CustomizerSection(title = stringResource(R.string.ui_customizer_section_geometry)) {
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
        CustomizerToggleRow(
            label = stringResource(R.string.ui_customizer_pixel_corners),
            checked = draftTokens.pixelCornersEnabled,
            onCheckedChange = { enabled ->
                val updated = draftTokens.copy(pixelCornersEnabled = enabled).sanitized()
                onDraftChange(updated)
                onPersistTokens(updated)
            },
        )
        if (draftTokens.pixelCornersEnabled) {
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
            Row(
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
internal fun CustomizerIoSection(
    draftTokens: YumaDesignTokens,
    importJsonInput: String,
    importError: String?,
    importSuccess: Boolean,
    onImportJsonInputChange: (String) -> Unit,
    onPasteText: (String) -> Unit,
    onApplyImport: () -> Unit,
) {
    val context = LocalContext.current

    CustomizerSection(title = stringResource(R.string.ui_customizer_section_io)) {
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

        OutlinedTextField(
            value = importJsonInput,
            onValueChange = onImportJsonInputChange,
            label = { Text(stringResource(R.string.ui_customizer_import_label)) },
            isError = importError != null,
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )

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

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            ) {
                Text(stringResource(R.string.ui_customizer_paste))
            }
            YumaButton(
                onClick = onApplyImport,
                variant = YumaButtonVariant.Primary,
            ) {
                Text(stringResource(R.string.ui_customizer_import_apply))
            }
        }
    }
}
