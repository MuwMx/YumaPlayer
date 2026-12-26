// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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

    fun applyImport() {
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
                    .padding(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                CustomizerPresetsSection(
                    draftTokens = draftTokens,
                    onApplyPreset = ::applyPreset,
                )

                CustomizerAccentSection(
                    draftTokens = draftTokens,
                    hexInput = hexInput,
                    hexError = hexError,
                    onHexInputChange = {
                        hexInput = it
                        hexError = null
                    },
                    onApplyAccentHex = ::applyAccentHex,
                    onApplyHexInput = {
                        val normalized = YumaDesignTokensCodec.normalizeHexOrNull(hexInput)
                        if (normalized == null) {
                            hexError = context.getString(R.string.ui_customizer_hex_error)
                        } else {
                            applyAccentHex(normalized)
                        }
                    },
                )

                CustomizerFontSection(
                    draftTokens = draftTokens,
                    fontPreference = fontPreference,
                    customFontName = customFontName,
                    fontError = fontError,
                    onSelectFontPreference = { pref ->
                        val fontId = if (pref == AppFontPreference.DEFAULT) "default" else "system"
                        val updated = draftTokens.copy(fontId = fontId).sanitized()
                        draftTokens = updated
                        fontError = null
                        PreferenceStore.launchEdit(context.dataStore) {
                            this[FontPreferenceKey] = pref.name
                            this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
                        }
                    },
                    onPickFont = { launchFontPicker() },
                    onDotMatrixToggle = { enabled ->
                        val updated = draftTokens.copy(dotMatrixAccentsEnabled = enabled).sanitized()
                        draftTokens = updated
                        PreferenceStore.launchEdit(context.dataStore) {
                            this[DotMatrixAccentsKey] = enabled
                            this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
                        }
                    },
                )

                CustomizerStyleSection(
                    draftTokens = draftTokens,
                    onDraftChange = { draftTokens = it },
                    onPersistTokens = ::persistTokens,
                )

                CustomizerAdvancedSection(
                    draftTokens = draftTokens,
                    onDraftChange = { draftTokens = it },
                    onPersistTokens = ::persistTokens,
                    importJsonInput = importJsonInput,
                    importError = importError,
                    importSuccess = importSuccess,
                    onImportJsonInputChange = {
                        importJsonInput = it
                        importError = null
                        importSuccess = false
                    },
                    onPasteText = { text ->
                        importJsonInput = text
                        importError = null
                        importSuccess = false
                    },
                    onApplyImport = ::applyImport,
                )
            }
        }
    }
}
