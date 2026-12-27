// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.launch
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.YumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaDesignTokensCodec
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

private fun queryDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) {
                    val value = cursor.getString(index)
                    if (!value.isNullOrBlank()) return value
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "custom_font.ttf" }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomizerAccentSection(
    draftTokens: YumaDesignTokens,
    onApplyAccentHex: (String?) -> Unit,
) {
    var hexInput by rememberSaveable { mutableStateOf(draftTokens.customAccentHex.orEmpty()) }
    var hexError by rememberSaveable { mutableStateOf(false) }
    var isFocused by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(draftTokens.customAccentHex) {
        hexInput = draftTokens.customAccentHex.orEmpty()
        hexError = false
    }

    val fieldShape = rememberYumaCardShape(tokens = draftTokens)
    val swatchShape = rememberYumaArtistShape(tokens = draftTokens)
    val isPixel = draftTokens.pixelCornersEnabled
    val surfaceBg = LocalYumaSurfaceColor.current
        .takeOrElse { MaterialTheme.colorScheme.surfaceContainer }
        .copy(alpha = 1f)
    val borderColor = when {
        hexError -> MaterialTheme.colorScheme.error
        isFocused -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline.copy(
            alpha = draftTokens.surfaceBorderAlpha.coerceAtLeast(0.35f),
        )
    }
    val borderWidth = if (isFocused || hexError) {
        draftTokens.borderWidthDp.coerceAtLeast(1.5f).dp
    } else {
        draftTokens.borderWidthDp.coerceAtLeast(1f).dp
    }

    CustomizerSection(
        title = stringResource(R.string.ui_customizer_section_accent),
        tokens = draftTokens,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            YumaChip(
                label = stringResource(R.string.ui_customizer_preset_default),
                selected = draftTokens.customAccentHex == null,
                onClick = { onApplyAccentHex(null) },
            )
            TargetAccentColors.forEach { color ->
                val hex = String.format(Locale.US, "%06X", 0xFFFFFF and color.toArgb())
                val selected = draftTokens.customAccentHex.equals(hex, ignoreCase = true)
                val swatchBorderWidth = if (selected) 2.5.dp else 1.dp
                val swatchBorderColor = if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .semantics {
                            contentDescription = "#$hex"
                            role = Role.RadioButton
                            this.selected = selected
                        }
                        .yumaClickable { onApplyAccentHex(hex) }
                        .yumaHardShadow(
                            shape = swatchShape,
                            enabled = draftTokens.hardShadowEnabled,
                            offsetX = 2.dp,
                            offsetY = 2.dp,
                        )
                        .then(
                            if (isPixel) {
                                Modifier.yumaPixelSurface(
                                    backgroundColor = color,
                                    borderColor = swatchBorderColor,
                                    borderWidth = swatchBorderWidth,
                                    cornerRadiusDp = draftTokens.artistCornerRadiusDp,
                                    tokens = draftTokens,
                                )
                            } else {
                                Modifier
                                    .clip(swatchShape)
                                    .background(color)
                                    .border(
                                        width = swatchBorderWidth,
                                        color = swatchBorderColor,
                                        shape = swatchShape,
                                    )
                            },
                        ),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .yumaHardShadow(shape = fieldShape, enabled = draftTokens.hardShadowEnabled)
                    .then(
                        if (isPixel) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = surfaceBg,
                                borderColor = borderColor,
                                borderWidth = borderWidth,
                                cornerRadiusDp = draftTokens.cornerRadiusDp,
                                tokens = draftTokens,
                            )
                        } else {
                            Modifier
                                .clip(fieldShape)
                                .background(surfaceBg)
                                .border(borderWidth, borderColor, fieldShape)
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (hexInput.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ui_customizer_hex_label),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
                BasicTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        hexInput = raw.removePrefix("#").take(6).uppercase()
                        hexError = false
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = FontFamily.Monospace,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused },
                )
            }
            YumaButton(
                onClick = {
                    val normalized = YumaDesignTokensCodec.normalizeHexOrNull(hexInput)
                    if (normalized != null) {
                        hexError = false
                        onApplyAccentHex(normalized)
                    } else {
                        hexError = true
                    }
                },
                variant = YumaButtonVariant.Secondary,
            ) {
                Text(stringResource(R.string.ui_customizer_apply))
            }
        }

        if (hexError) {
            Text(
                text = stringResource(R.string.ui_customizer_hex_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomizerFontSection(
    draftTokens: YumaDesignTokens,
    fontError: String?,
    onSelectBuiltInFont: (String) -> Unit,
    onCustomFontImported: (fileName: String, uri: String) -> Unit,
    onFontError: (String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val displayName = queryDisplayName(context, uri)
            val result = UiTokensFontStorage.copyAndValidateFont(context, uri, displayName)
            result.onSuccess { file ->
                onFontError(null)
                onCustomFontImported(file.name, Uri.fromFile(file).toString())
            }.onFailure {
                onFontError(context.getString(R.string.ui_customizer_font_load_error))
            }
        }
    }

    val currentFontId = draftTokens.fontId
    val isDefault = currentFontId == null || currentFontId == "default"
    val isSystem = currentFontId == "system"
    val isCustom = !isDefault && !isSystem

    CustomizerSection(
        title = stringResource(R.string.ui_customizer_section_font),
        tokens = draftTokens,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            YumaChip(
                label = stringResource(R.string.font_preference_default),
                selected = isDefault,
                onClick = { onSelectBuiltInFont("default") },
            )
            YumaChip(
                label = stringResource(R.string.font_preference_system),
                selected = isSystem,
                onClick = { onSelectBuiltInFont("system") },
            )
            if (isCustom) {
                YumaChip(
                    label = currentFontId,
                    selected = true,
                    onClick = {},
                )
            }
        }

        YumaButton(
            onClick = {
                fontPickerLauncher.launch(arrayOf("font/*", "application/octet-stream", "*/*"))
            },
            variant = YumaButtonVariant.Secondary,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.ui_customizer_pick_font))
        }

        fontError?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
