// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AppFontPreference
import re.muwmix.yuma.constants.CustomFontNameKey
import re.muwmix.yuma.constants.CustomFontUriKey
import re.muwmix.yuma.constants.CustomThemeColorKey
import re.muwmix.yuma.constants.DotMatrixAccentsKey
import re.muwmix.yuma.constants.DynamicThemeKey
import re.muwmix.yuma.constants.FontPreferenceKey
import re.muwmix.yuma.constants.InnerTubeCookieKey
import re.muwmix.yuma.constants.PixelMascotOverlayEnabledKey
import re.muwmix.yuma.constants.SpotifyAccountAvatarUrlKey
import re.muwmix.yuma.constants.SpotifyAccountNameKey
import re.muwmix.yuma.constants.SpotifyConnectedKey
import re.muwmix.yuma.constants.UiDesignTokensKey
import re.muwmix.yuma.constants.UseSpotifyHomeKey
import re.muwmix.yuma.home.HomeViewModel
import re.muwmix.yuma.innertube.utils.hasYouTubeLoginCookie
import re.muwmix.yuma.ui.component.mascot.YumaMascotDismissStore
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.screens.settings.components.YumaSettingsScaffold
import re.muwmix.yuma.ui.screens.settings.components.playerAwareBottomPadding
import re.muwmix.yuma.ui.screens.settings.components.settingsHeaderHeight
import re.muwmix.yuma.ui.theme.YumaDesignPreset
import re.muwmix.yuma.ui.theme.YumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaDesignTokensCodec
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.utils.PreferenceStore
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.rememberPreference
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun UiTokensCustomizerScreen(navController: NavController) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val homeViewModel: HomeViewModel = hiltViewModel()
    val playerConnection = LocalPlayerConnection.current

    val accountName by homeViewModel.accountName.collectAsStateWithLifecycle()
    val accountImageUrl by homeViewModel.accountImageUrl.collectAsStateWithLifecycle()
    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")
    val isYtmLoggedIn = remember(innerTubeCookie) { hasYouTubeLoginCookie(innerTubeCookie) }
    val spotifyConnected by rememberPreference(SpotifyConnectedKey, false)
    val spotifyAccountName by rememberPreference(SpotifyAccountNameKey, "")
    val spotifyAvatarUrl by rememberPreference(SpotifyAccountAvatarUrlKey, "")
    val useSpotifyHome by rememberPreference(UseSpotifyHomeKey, false)
    val showSpotifyProfile = spotifyConnected && (useSpotifyHome || !isYtmLoggedIn)
    val resolvedAvatarUrl = if (showSpotifyProfile) spotifyAvatarUrl.ifBlank { accountImageUrl } else accountImageUrl
    val resolvedAccountName = if (showSpotifyProfile) spotifyAccountName.ifBlank { accountName } else accountName

    val mediaMetadataFlow = remember(playerConnection) {
        playerConnection?.mediaMetadata ?: flowOf(null)
    }
    val mediaMetadata by mediaMetadataFlow.collectAsStateWithLifecycle(initialValue = null)
    val trackTitle = mediaMetadata?.title
    val trackSubtitle = remember(mediaMetadata) {
        mediaMetadata?.artists?.joinToString { it.name }?.takeIf { it.isNotBlank() }
            ?: mediaMetadata?.album?.title?.takeIf { it.isNotBlank() }
    }
    val artworkUrl = mediaMetadata?.thumbnailUrl

    val (rawTokens) = rememberPreference(UiDesignTokensKey, defaultValue = "")
    val (dotMatrixAccents) = rememberPreference(DotMatrixAccentsKey, defaultValue = true)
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

    fun applyDotMatrixAccents(enabled: Boolean) {
        val updated = draftTokens.copy(dotMatrixAccentsEnabled = enabled).sanitized()
        draftTokens = updated
        PreferenceStore.launchEdit(context.dataStore) {
            this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
            this[DotMatrixAccentsKey] = enabled
        }
    }

    fun applyAccentHex(hex: String?) {
        val normalized = YumaDesignTokensCodec.normalizeHexOrNull(hex)
        val updated = draftTokens.copy(customAccentHex = normalized).sanitized()
        draftTokens = updated
        PreferenceStore.launchEdit(context.dataStore) {
            this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
            if (normalized != null) {
                this[DynamicThemeKey] = false
                this[CustomThemeColorKey] = "#$normalized"
            } else {
                this[DynamicThemeKey] = true
                this.remove(CustomThemeColorKey)
            }
        }
    }

    fun applyBuiltInFont(fontId: String) {
        val updated = draftTokens.copy(fontId = fontId).sanitized()
        draftTokens = updated
        fontError = null
        PreferenceStore.launchEdit(context.dataStore) {
            this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
            when (fontId) {
                "system" -> this[FontPreferenceKey] = AppFontPreference.SYSTEM.name
                else -> {
                    this[FontPreferenceKey] = AppFontPreference.DEFAULT.name
                    this[CustomFontUriKey] = ""
                    this[CustomFontNameKey] = ""
                }
            }
        }
    }

    fun applyCustomFont(fileName: String, uri: String) {
        val updated = draftTokens.copy(fontId = fileName).sanitized()
        draftTokens = updated
        fontError = null
        PreferenceStore.launchEdit(context.dataStore) {
            this[UiDesignTokensKey] = YumaDesignTokensCodec.encode(updated)
            this[FontPreferenceKey] = AppFontPreference.CUSTOM.name
            this[CustomFontUriKey] = uri
            this[CustomFontNameKey] = fileName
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

    val scrollState = rememberScrollState()
    var collapseRangePx by remember { mutableFloatStateOf(0f) }
    val scrollProgress: () -> Float = remember(scrollState) {
        {
            val range = collapseRangePx
            if (range > 0f) (scrollState.value / range).coerceIn(0f, 1f) else 0f
        }
    }

    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.ui_customizer)) },
        onBackClick = navController::navigateUp,
        onBackLongClick = navController::backToMain,
        scrollable = false,
        scrollProgress = scrollProgress,
    ) { headerPadding ->
        val expandedTopPadding = headerPadding.calculateTopPadding()
        val collapsedTopPadding = settingsHeaderHeight()
        val computedRangePx = remember(density, expandedTopPadding, collapsedTopPadding) {
            with(density) { (expandedTopPadding - collapsedTopPadding).toPx().coerceAtLeast(0f) }
        }
        SideEffect {
            if (collapseRangePx != computedRangePx) {
                collapseRangePx = computedRangePx
            }
        }
        val progress = scrollProgress()
        val currentTopPadding = lerp(expandedTopPadding, collapsedTopPadding, progress)

        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(Modifier.height(currentTopPadding))

            UiTokensCustomizerPreview(
                tokens = draftTokens,
                collapseProgress = progress,
                avatarUrl = resolvedAvatarUrl,
                accountName = resolvedAccountName,
                trackTitle = trackTitle,
                trackSubtitle = trackSubtitle,
                artworkUrl = artworkUrl,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clipToBounds()
                    .imePadding()
                    .verticalScroll(scrollState)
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
                    onDotMatrixAccentsChange = ::applyDotMatrixAccents,
                    pixelMascotOverlayEnabled = pixelMascotOverlayEnabled,
                    onPixelMascotOverlayEnabledChange = { pixelMascotOverlayEnabled = it },
                    isMascotDismissed = isMascotDismissed,
                    onRestoreMascotNow = YumaMascotDismissStore::restoreNow,
                )

                CustomizerAccentSection(
                    draftTokens = draftTokens,
                    onApplyAccentHex = ::applyAccentHex,
                )

                CustomizerFontSection(
                    draftTokens = draftTokens,
                    fontError = fontError,
                    onSelectBuiltInFont = ::applyBuiltInFont,
                    onCustomFontImported = ::applyCustomFont,
                    onFontError = { fontError = it },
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
