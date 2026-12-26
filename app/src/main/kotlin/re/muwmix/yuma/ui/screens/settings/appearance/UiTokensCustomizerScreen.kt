// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AppFontPreference
import re.muwmix.yuma.constants.CustomFontNameKey
import re.muwmix.yuma.constants.CustomFontUriKey
import re.muwmix.yuma.constants.CustomThemeColorKey
import re.muwmix.yuma.constants.DotMatrixAccentsKey
import re.muwmix.yuma.constants.DynamicThemeKey
import re.muwmix.yuma.constants.FontPreferenceKey
import re.muwmix.yuma.constants.UiDesignTokensKey
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.screens.settings.components.YumaSettingsScaffold
import re.muwmix.yuma.ui.screens.settings.components.playerAwareBottomPadding
import re.muwmix.yuma.ui.theme.CustomFontLoader
import re.muwmix.yuma.ui.theme.YumaDesignPreset
import re.muwmix.yuma.ui.theme.YumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaDesignTokensCodec
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.utils.PreferenceStore
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference
import java.util.Locale
import kotlin.math.roundToInt

private val CustomizerAccentSwatches = listOf(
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
fun UiTokensCustomizerScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val (rawTokens) = rememberPreference(UiDesignTokensKey, defaultValue = "")
    val (fontPreference) = rememberEnumPreference(FontPreferenceKey, defaultValue = AppFontPreference.DEFAULT)
    val (customFontName) = rememberPreference(CustomFontNameKey, defaultValue = "")
    val (dotMatrixAccents) = rememberPreference(DotMatrixAccentsKey, defaultValue = true)

    var draftTokens by remember {
        mutableStateOf(
            YumaDesignTokensCodec.decodeOrDefault(rawTokens).copy(dotMatrixAccentsEnabled = dotMatrixAccents),
        )
    }
    var hexInput by remember { mutableStateOf(draftTokens.customAccentHex.orEmpty()) }
    var hexError by remember { mutableStateOf<String?>(null) }
    var fontError by remember { mutableStateOf<String?>(null) }
    var importJsonInput by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var importSuccess by remember { mutableStateOf(false) }

    LaunchedEffect(rawTokens, dotMatrixAccents) {
        val decoded = YumaDesignTokensCodec.decodeOrDefault(rawTokens).copy(dotMatrixAccentsEnabled = dotMatrixAccents)
        draftTokens = decoded
        hexInput = decoded.customAccentHex.orEmpty()
    }

    fun persistTokens(tokens: YumaDesignTokens) {
        val sanitized = tokens.sanitized()
        PreferenceStore.launchEdit(context.dataStore) {
            this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(sanitized)
        }
    }

    fun applyAccentHex(hex: String) {
        val updated = draftTokens.copy(customAccentHex = hex).sanitized()
        draftTokens = updated
        hexInput = hex
        hexError = null
        PreferenceStore.launchEdit(context.dataStore) {
            this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
            this[DynamicThemeKey] = false
            this[CustomThemeColorKey] = "#$hex"
        }
    }

    fun applyPreset(preset: YumaDesignPreset) {
        val updated = preset.tokens.sanitized()
        draftTokens = updated
        hexInput = updated.customAccentHex.orEmpty()
        hexError = null
        fontError = null
        importError = null
        importSuccess = false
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
        }
    }

    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val (displayName, result) = withContext(Dispatchers.IO) {
                val name = CustomFontLoader.displayName(context, uri)
                name to UiTokensFontStorage.copyAndValidateFont(context, uri, name)
            }
            result.onSuccess { destFile ->
                val updated = draftTokens.copy(fontId = destFile.name).sanitized()
                draftTokens = updated
                fontError = null
                PreferenceStore.launchEdit(context.dataStore) {
                    this[CustomFontUriKey] = Uri.fromFile(destFile).toString()
                    this[CustomFontNameKey] = displayName
                    this[FontPreferenceKey] = AppFontPreference.CUSTOM.name
                    this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
                }
            }.onFailure {
                val updated = draftTokens.copy(fontId = "system").sanitized()
                draftTokens = updated
                fontError = context.getString(R.string.ui_customizer_font_load_error)
                PreferenceStore.launchEdit(context.dataStore) {
                    this[FontPreferenceKey] = AppFontPreference.SYSTEM.name
                    this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
                }
            }
        }
    }

    val launchFontPicker = {
        runCatching {
            fontPickerLauncher.launch(
                arrayOf(
                    "font/ttf",
                    "font/otf",
                    "font/opentype",
                    "application/x-font-ttf",
                    "application/x-font-otf",
                    "application/font-sfnt",
                    "application/octet-stream",
                ),
            )
        }
    }

    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.ui_customizer)) },
        onBackClick = navController::navigateUp,
        onBackLongClick = navController::backToMain,
        scrollable = false,
    ) { headerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(Modifier.height(headerPadding.calculateTopPadding()))

            UiTokensCustomizerPreview(
                tokens = draftTokens,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .playerAwareBottomPadding()
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // a) Presets
                CustomizerSection(title = stringResource(R.string.ui_customizer_section_presets)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PresetChip(
                            label = stringResource(R.string.ui_customizer_preset_default),
                            selected = draftTokens == YumaDesignPreset.DEFAULT.tokens,
                            onClick = { applyPreset(YumaDesignPreset.DEFAULT) },
                        )
                        PresetChip(
                            label = stringResource(R.string.ui_customizer_preset_monochrome),
                            selected = draftTokens == YumaDesignPreset.STRICT_MONOCHROME.tokens,
                            onClick = { applyPreset(YumaDesignPreset.STRICT_MONOCHROME) },
                        )
                        PresetChip(
                            label = stringResource(R.string.ui_customizer_preset_pastel_pixel),
                            selected = draftTokens == YumaDesignPreset.PASTEL_PIXEL.tokens,
                            onClick = { applyPreset(YumaDesignPreset.PASTEL_PIXEL) },
                        )
                    }
                    YumaButton(
                        onClick = { applyPreset(YumaDesignPreset.DEFAULT) },
                        variant = YumaButtonVariant.Secondary,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.restore),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(stringResource(R.string.ui_customizer_reset))
                    }
                }

                // b) Accent Color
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
                                    )
                                    .clickable { applyAccentHex(hex) },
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
                            onValueChange = {
                                hexInput = it
                                hexError = null
                            },
                            label = { Text(stringResource(R.string.ui_customizer_hex_label)) },
                            prefix = { Text("#") },
                            isError = hexError != null,
                            supportingText = hexError?.let { msg -> { Text(msg) } },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        YumaButton(
                            onClick = {
                                val normalized = YumaDesignTokensCodec.normalizeHexOrNull(hexInput)
                                if (normalized == null) {
                                    hexError = context.getString(R.string.ui_customizer_hex_error)
                                } else {
                                    applyAccentHex(normalized)
                                }
                            },
                            variant = YumaButtonVariant.Primary,
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            Text(stringResource(R.string.ui_customizer_apply))
                        }
                    }
                }

                // c) Font & Accents
                CustomizerSection(title = stringResource(R.string.ui_customizer_section_font)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        YumaChip(
                            label = stringResource(R.string.font_preference_default),
                            selected = fontPreference == AppFontPreference.DEFAULT,
                            onClick = {
                                val updated = draftTokens.copy(fontId = "default").sanitized()
                                draftTokens = updated
                                fontError = null
                                PreferenceStore.launchEdit(context.dataStore) {
                                    this[FontPreferenceKey] = AppFontPreference.DEFAULT.name
                                    this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
                                }
                            },
                        )
                        YumaChip(
                            label = stringResource(R.string.font_preference_system),
                            selected = fontPreference == AppFontPreference.SYSTEM,
                            onClick = {
                                val updated = draftTokens.copy(fontId = "system").sanitized()
                                draftTokens = updated
                                fontError = null
                                PreferenceStore.launchEdit(context.dataStore) {
                                    this[FontPreferenceKey] = AppFontPreference.SYSTEM.name
                                    this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
                                }
                            },
                        )
                        YumaChip(
                            label = stringResource(R.string.font_preference_custom),
                            selected = fontPreference == AppFontPreference.CUSTOM,
                            onClick = { launchFontPicker() },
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
                            onClick = { launchFontPicker() },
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
                        onCheckedChange = { enabled ->
                            val updated = draftTokens.copy(dotMatrixAccentsEnabled = enabled).sanitized()
                            draftTokens = updated
                            PreferenceStore.launchEdit(context.dataStore) {
                                this[DotMatrixAccentsKey] = enabled
                                this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
                            }
                        },
                    )
                }

                // d) Geometry & Grid
                CustomizerSection(title = stringResource(R.string.ui_customizer_section_geometry)) {
                    CustomizerSliderRow(
                        label = stringResource(R.string.ui_customizer_card_spacing),
                        value = draftTokens.cardSpacingDp,
                        valueRange = 0f..24f,
                        valueText = "${draftTokens.cardSpacingDp.roundToInt()} dp",
                        onValueChange = { draftTokens = draftTokens.copy(cardSpacingDp = it) },
                        onValueChangeFinished = { persistTokens(draftTokens) },
                    )
                    CustomizerSliderRow(
                        label = stringResource(R.string.ui_customizer_card_padding),
                        value = draftTokens.cardPaddingDp,
                        valueRange = 4f..28f,
                        valueText = "${draftTokens.cardPaddingDp.roundToInt()} dp",
                        onValueChange = { draftTokens = draftTokens.copy(cardPaddingDp = it) },
                        onValueChangeFinished = { persistTokens(draftTokens) },
                    )
                    CustomizerSliderRow(
                        label = stringResource(R.string.ui_customizer_section_spacing),
                        value = draftTokens.sectionSpacingDp,
                        valueRange = 4f..32f,
                        valueText = "${draftTokens.sectionSpacingDp.roundToInt()} dp",
                        onValueChange = { draftTokens = draftTokens.copy(sectionSpacingDp = it) },
                        onValueChangeFinished = { persistTokens(draftTokens) },
                    )
                    CustomizerSliderRow(
                        label = stringResource(R.string.ui_customizer_corner_radius),
                        value = draftTokens.cornerRadiusDp,
                        valueRange = 0f..32f,
                        valueText = "${draftTokens.cornerRadiusDp.roundToInt()} dp",
                        onValueChange = { draftTokens = draftTokens.copy(cornerRadiusDp = it) },
                        onValueChangeFinished = { persistTokens(draftTokens) },
                    )
                    CustomizerSliderRow(
                        label = stringResource(R.string.ui_customizer_artist_corner_radius),
                        value = draftTokens.artistCornerRadiusDp,
                        valueRange = 0f..64f,
                        valueText = "${draftTokens.artistCornerRadiusDp.roundToInt()} dp",
                        onValueChange = { draftTokens = draftTokens.copy(artistCornerRadiusDp = it) },
                        onValueChangeFinished = { persistTokens(draftTokens) },
                    )
                    CustomizerSliderRow(
                        label = stringResource(R.string.ui_customizer_border_width),
                        value = draftTokens.borderWidthDp,
                        valueRange = 0f..4f,
                        valueText = String.format(Locale.US, "%.1f dp", draftTokens.borderWidthDp),
                        onValueChange = { draftTokens = draftTokens.copy(borderWidthDp = it) },
                        onValueChangeFinished = { persistTokens(draftTokens) },
                    )
                    CustomizerSliderRow(
                        label = stringResource(R.string.ui_customizer_border_alpha),
                        value = draftTokens.surfaceBorderAlpha,
                        valueRange = 0f..1f,
                        valueText = String.format(Locale.US, "%.2f", draftTokens.surfaceBorderAlpha),
                        onValueChange = { draftTokens = draftTokens.copy(surfaceBorderAlpha = it) },
                        onValueChangeFinished = { persistTokens(draftTokens) },
                    )
                    CustomizerSliderRow(
                        label = stringResource(R.string.ui_customizer_bg_effect_alpha),
                        value = draftTokens.bgEffectAlpha,
                        valueRange = 0f..0.25f,
                        valueText = String.format(Locale.US, "%.2f", draftTokens.bgEffectAlpha),
                        onValueChange = { draftTokens = draftTokens.copy(bgEffectAlpha = it) },
                        onValueChangeFinished = { persistTokens(draftTokens) },
                    )

                    CustomizerToggleRow(
                        label = stringResource(R.string.ui_customizer_pixel_corners),
                        checked = draftTokens.pixelCornersEnabled,
                        onCheckedChange = { enabled ->
                            val updated = draftTokens.copy(pixelCornersEnabled = enabled).sanitized()
                            draftTokens = updated
                            persistTokens(updated)
                        },
                    )

                    if (draftTokens.pixelCornersEnabled) {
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
                                        draftTokens = updated
                                        persistTokens(updated)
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
                            draftTokens = updated
                            persistTokens(updated)
                        },
                    )
                }

                // e) Import / Export Preset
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
                        onValueChange = {
                            importJsonInput = it
                            importError = null
                            importSuccess = false
                        },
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
                                    importJsonInput = text
                                    importError = null
                                    importSuccess = false
                                }
                            },
                            variant = YumaButtonVariant.Secondary,
                        ) {
                            Text(stringResource(R.string.ui_customizer_paste))
                        }
                        YumaButton(
                            onClick = {
                                val parsed = YumaDesignTokensCodec.decodeResult(importJsonInput)
                                parsed.onSuccess { decoded ->
                                    var resolvedTokens = decoded
                                    val resolvedFontPref: AppFontPreference
                                    var resolvedFontUri: String? = null
                                    var resolvedFontName: String? = null
                                    when (val fid = decoded.fontId) {
                                        "default", null -> {
                                            resolvedFontPref = AppFontPreference.DEFAULT
                                            fontError = null
                                        }
                                        "system" -> {
                                            resolvedFontPref = AppFontPreference.SYSTEM
                                            fontError = null
                                        }
                                        else -> {
                                            val file = UiTokensFontStorage.resolveFontFile(context, fid)
                                            if (file != null) {
                                                resolvedFontPref = AppFontPreference.CUSTOM
                                                resolvedFontUri = Uri.fromFile(file).toString()
                                                resolvedFontName = file.name
                                                fontError = null
                                            } else {
                                                resolvedTokens = decoded.copy(fontId = "system").sanitized()
                                                resolvedFontPref = AppFontPreference.SYSTEM
                                                fontError = context.getString(R.string.ui_customizer_font_missing)
                                            }
                                        }
                                    }

                                    draftTokens = resolvedTokens
                                    hexInput = resolvedTokens.customAccentHex.orEmpty()
                                    hexError = null
                                    importError = null
                                    importSuccess = true

                                    PreferenceStore.launchEdit(context.dataStore) {
                                        this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(resolvedTokens)
                                        this[DotMatrixAccentsKey] = resolvedTokens.dotMatrixAccentsEnabled
                                        if (resolvedTokens.customAccentHex != null) {
                                            this[DynamicThemeKey] = false
                                            this[CustomThemeColorKey] = "#${resolvedTokens.customAccentHex}"
                                        } else {
                                            this[DynamicThemeKey] = true
                                            this.remove(CustomThemeColorKey)
                                        }
                                        this[FontPreferenceKey] = resolvedFontPref.name
                                        if (resolvedFontUri != null) {
                                            this[CustomFontUriKey] = resolvedFontUri
                                        }
                                        if (resolvedFontName != null) {
                                            this[CustomFontNameKey] = resolvedFontName
                                        }
                                    }
                                }.onFailure { err ->
                                    importSuccess = false
                                    importError = context.getString(
                                        R.string.ui_customizer_import_error,
                                        err.message ?: "malformed JSON",
                                    )
                                }
                            },
                            variant = YumaButtonVariant.Primary,
                        ) {
                            Text(stringResource(R.string.ui_customizer_import_apply))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomizerSection(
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
private fun PresetChip(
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
private fun CustomizerSliderRow(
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
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            onValueChangeFinished = onValueChangeFinished,
        )
    }
}

@Composable
private fun CustomizerToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
