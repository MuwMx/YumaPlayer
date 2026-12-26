// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import android.net.Uri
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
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
import re.muwmix.yuma.ui.theme.YumaDesignPreset
import re.muwmix.yuma.ui.theme.YumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaDesignTokensCodec
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.utils.PreferenceStore
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.rememberPreference

@Composable
fun UiTokensCustomizerScreen(navController: NavController) {
    val context = LocalContext.current

    val (rawTokens) = rememberPreference(UiDesignTokensKey, defaultValue = "")
    val (dotMatrixAccents) = rememberPreference(DotMatrixAccentsKey, defaultValue = true)

    var draftTokens by remember {
        mutableStateOf(
            YumaDesignTokensCodec.decodeOrDefault(rawTokens).copy(dotMatrixAccentsEnabled = dotMatrixAccents),
        )
    }
    var fontError by remember { mutableStateOf<String?>(null) }
    var importJsonInput by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var importSuccess by remember { mutableStateOf(false) }

    LaunchedEffect(rawTokens, dotMatrixAccents) {
        draftTokens = YumaDesignTokensCodec.decodeOrDefault(rawTokens).copy(dotMatrixAccentsEnabled = dotMatrixAccents)
    }

    fun persistTokens(tokens: YumaDesignTokens) {
        val sanitized = tokens.sanitized()
        PreferenceStore.launchEdit(context.dataStore) {
            this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(sanitized)
        }
    }

    fun applyPreset(preset: YumaDesignPreset) {
        draftTokens = applyYumaDesignPreset(context, preset)
        fontError = null
        importError = null
        importSuccess = false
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
                    fontError = fontError,
                    onImportJsonInputChange = {
                        importJsonInput = it
                        importError = null
                        importSuccess = false
                        fontError = null
                    },
                    onPasteText = { text ->
                        importJsonInput = text
                        importError = null
                        importSuccess = false
                        fontError = null
                    },
                    onApplyImport = ::applyImport,
                )
            }
        }
    }
}
