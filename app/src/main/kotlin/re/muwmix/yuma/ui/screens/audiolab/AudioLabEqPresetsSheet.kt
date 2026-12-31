// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.audiolab

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.audiodsp.AudioLabEqPreset
import re.muwmix.yuma.audiodsp.AudioLabEqPresets
import re.muwmix.yuma.audiodsp.EqMode
import re.muwmix.yuma.ui.component.PreferenceSelectionOption
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaPopupSheet
import re.muwmix.yuma.ui.screens.settings.components.segmentedSettingsItemShape
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaPixelActiveSurfaceColor
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaSegmentPosition

private val PresetsActionButtonPadding = PaddingValues(
    horizontal = SettingsDimensions.BannerButtonPaddingH,
    vertical = SettingsDimensions.BannerButtonPaddingV,
)

@Composable
internal fun AudioLabEqPresetsSheet(
    visible: Boolean,
    activePresetId: String,
    customPresets: List<AudioLabEqPreset>,
    onSelectPreset: (AudioLabEqPreset) -> Unit,
    onSelectCustomPreset: (AudioLabEqPreset) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onSaveClick: () -> Unit,
    onResetClick: () -> Unit,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit,
    onImportAutoEqClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val builtIns = remember { AudioLabEqPresets.All }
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
                Text(stringResource(R.string.eq_presets))
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YumaButton(
                    onClick = onSaveClick,
                    variant = YumaButtonVariant.Primary,
                    contentPadding = PresetsActionButtonPadding,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.eq_save),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                YumaButton(
                    onClick = onResetClick,
                    variant = YumaButtonVariant.Secondary,
                    contentPadding = PresetsActionButtonPadding,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.reset),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YumaButton(
                    onClick = onExportClick,
                    variant = YumaButtonVariant.Secondary,
                    contentPadding = PresetsActionButtonPadding,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.audio_lab_eq_export_json),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                YumaButton(
                    onClick = onImportClick,
                    variant = YumaButtonVariant.Secondary,
                    contentPadding = PresetsActionButtonPadding,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.audio_lab_eq_import_json),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            YumaButton(
                onClick = onImportAutoEqClick,
                variant = YumaButtonVariant.Secondary,
                contentPadding = PresetsActionButtonPadding,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.audio_lab_eq_import_autoeq),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(SettingsDimensions.BottomSheetTitleBottomPadding))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = SettingsDimensions.BottomSheetListMaxHeight),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
        ) {
            item(key = "builtin_header") {
                PresetsSectionLabel(stringResource(R.string.audio_lab_eq_presets_builtin))
            }
            itemsIndexed(
                items = builtIns,
                key = { _, item -> "builtin_${item.id}" },
            ) { index, preset ->
                val shape = segmentedSettingsItemShape(index, builtIns.size)
                val position = remember(index, builtIns.size) {
                    yumaSegmentPosition(index, builtIns.size)
                }
                PreferenceSelectionOption(
                    text = eqPresetLabel(preset),
                    description = if (preset.mode == EqMode.PARAMETRIC) eqPresetSummary(preset) else null,
                    selected = preset.id == activePresetId,
                    shape = shape,
                    position = position,
                    onClick = { onSelectPreset(preset) },
                )
            }
            if (customPresets.isNotEmpty()) {
                item(key = "custom_header") {
                    PresetsSectionLabel(
                        title = stringResource(R.string.audio_lab_eq_presets_custom),
                        topPadding = SettingsDimensions.SpaceM,
                    )
                }
                itemsIndexed(
                    items = customPresets,
                    key = { _, item -> "custom_${item.id}" },
                ) { index, preset ->
                    val shape = segmentedSettingsItemShape(index, customPresets.size)
                    val position = remember(index, customPresets.size) {
                        yumaSegmentPosition(index, customPresets.size)
                    }
                    CustomPresetOptionRow(
                        text = eqPresetLabel(preset),
                        description = eqPresetSummary(preset),
                        selected = preset.id == activePresetId,
                        shape = shape,
                        position = position,
                        onClick = { onSelectCustomPreset(preset) },
                        onDelete = { onDeleteCustomPreset(preset.id) },
                    )
                }
            }
        }

        Spacer(Modifier.height(SettingsDimensions.SegmentGap))
    }
}

@Composable
private fun PresetsSectionLabel(
    title: String,
    topPadding: Dp = SettingsDimensions.BadgeSpacing,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(
            top = topPadding,
            bottom = SettingsDimensions.SpaceXS,
        ),
    )
}

@Composable
private fun CustomPresetOptionRow(
    text: String,
    description: String?,
    selected: Boolean,
    shape: Shape,
    position: YumaSegmentPosition,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val descriptionColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val backgroundColor = when {
        selected && tokens.pixelCornersEnabled -> rememberYumaPixelActiveSurfaceColor()
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
        else -> colors.glassBackground
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        colors.glassBorder
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .yumaClickable(pressedScale = 0.985f, onClick = onClick)
            .yumaGlassCard(
                shape = shape,
                backgroundColor = backgroundColor,
                borderColor = borderColor,
                strokeWidth = SettingsDimensions.GlassBorderThickness,
                position = position,
            )
            .clip(shape)
            .padding(
                horizontal = SettingsDimensions.SegmentedItemPaddingHorizontal,
                vertical = SettingsDimensions.SegmentedItemPaddingVertical,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (description != null) {
                    Spacer(Modifier.height(SettingsDimensions.RowTextSpacing))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = descriptionColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.delete),
                    contentDescription = stringResource(R.string.audio_lab_eq_delete_preset),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
internal fun rememberAudioLabAutoEqImportLauncher(
    coroutineScope: CoroutineScope,
    context: Context,
    onImported: (rawText: String, name: String) -> AudioLabEqPreset?,
) = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    coroutineScope.launch {
        val raw = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.readBytes().toString(Charsets.UTF_8)
                }
            }.getOrNull()
        }
        if (raw.isNullOrBlank()) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    context.getString(R.string.eq_import_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            return@launch
        }
        val name = withContext(Dispatchers.IO) { queryAutoEqName(context, uri) } ?: "AutoEQ"
        val preset = withContext(Dispatchers.Main) { onImported(raw, name) }
        withContext(Dispatchers.Main) {
            val message = if (preset != null) {
                context.getString(R.string.audio_lab_eq_autoeq_import_success, preset.name)
            } else {
                context.getString(R.string.eq_import_failed)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}

private fun queryAutoEqName(context: Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        }
    }.getOrNull()