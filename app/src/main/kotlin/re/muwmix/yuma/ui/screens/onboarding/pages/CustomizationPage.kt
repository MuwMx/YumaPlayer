/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.onboarding.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavHostController
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import re.muwmix.yuma.App.Companion.forgetAccount
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.EnableMonochromeKey
import re.muwmix.yuma.constants.EnableQobuzKey
import re.muwmix.yuma.constants.HomeBackgroundStyle
import re.muwmix.yuma.constants.MonochromeServersKey
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.constants.QobuzAppIdKey
import re.muwmix.yuma.constants.QobuzAppSecretKey
import re.muwmix.yuma.constants.QobuzUserAuthTokenKey
import re.muwmix.yuma.onboarding.OnboardingUiState
import re.muwmix.yuma.spotify.SpotifyAccountViewModel
import re.muwmix.yuma.ui.component.LocalPreferenceGroupPosition
import re.muwmix.yuma.ui.component.PreferenceEntry
import re.muwmix.yuma.ui.component.PreferenceGroupPosition
import re.muwmix.yuma.ui.component.SwitchPreference
import re.muwmix.yuma.ui.screens.audiolab.quality.MonochromeConfigSheet
import re.muwmix.yuma.ui.screens.audiolab.quality.QobuzConfigSheet
import re.muwmix.yuma.ui.screens.login.LoginScreen
import re.muwmix.yuma.ui.screens.onboarding.components.ExpressivePageHeader
import re.muwmix.yuma.ui.screens.onboarding.components.OnboardingContentMaxWidth
import re.muwmix.yuma.ui.screens.settings.DarkMode
import re.muwmix.yuma.ui.screens.settings.SpotifyLoginSheet
import re.muwmix.yuma.ui.screens.settings.account.component.ExpressiveSegmentedRow
import re.muwmix.yuma.ui.screens.settings.account.providers.TokenEditorDialog
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.utils.PreferenceStore
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.putLegacyPoToken
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.viewmodels.QobuzAccountViewModel

@Composable
internal fun CustomizationPage(
    uiState: OnboardingUiState,
    pageIndex: Int,
) {
    val page = uiState.pages[pageIndex]
    val context = LocalContext.current

    val spotifyAccountViewModel: SpotifyAccountViewModel = hiltViewModel()
    val spotifyState by spotifyAccountViewModel.uiState.collectAsStateWithLifecycle()

    val qobuzAccountViewModel: QobuzAccountViewModel = hiltViewModel()
    val qobuzAccountState by qobuzAccountViewModel.uiState.collectAsStateWithLifecycle()

    val homeViewModel: re.muwmix.yuma.home.HomeViewModel = hiltViewModel()
    val accountNameFromViewModel by homeViewModel.accountName.collectAsStateWithLifecycle()
    val accountImageUrl by homeViewModel.accountImageUrl.collectAsStateWithLifecycle()

    val (accountNamePref, onAccountNameChange) = re.muwmix.yuma.utils.rememberPreference(re.muwmix.yuma.constants.AccountNameKey, "")
    val (accountEmail, onAccountEmailChange) = re.muwmix.yuma.utils.rememberPreference(re.muwmix.yuma.constants.AccountEmailKey, "")
    val (accountChannelHandle, onAccountChannelHandleChange) = re.muwmix.yuma.utils.rememberPreference(re.muwmix.yuma.constants.AccountChannelHandleKey, "")
    val (innerTubeCookie, onInnerTubeCookieChange) = re.muwmix.yuma.utils.rememberPreference(re.muwmix.yuma.constants.InnerTubeCookieKey, "")
    val (visitorData, onVisitorDataChange) = re.muwmix.yuma.utils.rememberPreference(re.muwmix.yuma.constants.VisitorDataKey, "")
    val (dataSyncId, onDataSyncIdChange) = re.muwmix.yuma.utils.rememberPreference(re.muwmix.yuma.constants.DataSyncIdKey, "")

    val isLoggedIn = remember(innerTubeCookie) {
        re.muwmix.yuma.innertube.utils.hasYouTubeLoginCookie(innerTubeCookie)
    }

    val displayName = when {
        accountNameFromViewModel.isNotBlank() -> accountNameFromViewModel
        accountNamePref.isNotBlank() -> accountNamePref
        isLoggedIn -> stringResource(R.string.account)
        else -> stringResource(R.string.login)
    }

    val (darkMode, onDarkModeChange) = re.muwmix.yuma.utils.rememberEnumPreference<DarkMode>(re.muwmix.yuma.constants.DarkModeKey, defaultValue = DarkMode.AUTO)
    val (homeBackgroundStyle, onHomeBackgroundStyleChange) = re.muwmix.yuma.utils.rememberEnumPreference<HomeBackgroundStyle>(re.muwmix.yuma.constants.HomeBackgroundStyleKey, defaultValue = HomeBackgroundStyle.PIXEL_SNOW)

    val (useSpotifyHome, onUseSpotifyHomeChange) = re.muwmix.yuma.utils.rememberPreference(re.muwmix.yuma.constants.UseSpotifyHomeKey, false)

    val (playbackSource, onPlaybackSourceChange) = re.muwmix.yuma.utils.rememberEnumPreference<PlaybackSource>(
        re.muwmix.yuma.constants.PlaybackSourceKey,
        defaultValue = PlaybackSource.YT_MUSIC,
    )
    val (enableLossless, onEnableLosslessChange) = re.muwmix.yuma.utils.rememberPreference(re.muwmix.yuma.constants.EnableLosslessKey, defaultValue = false)
    val (enableMonochrome, onEnableMonochromeChange) = rememberPreference(EnableMonochromeKey, true)
    val (monochromeServers, onMonochromeServersChange) = rememberPreference(MonochromeServersKey, "")
    val (enableQobuz, onEnableQobuzChange) = rememberPreference(EnableQobuzKey, true)
    val (qobuzAppId, onQobuzAppIdChange) = rememberPreference(QobuzAppIdKey, "")
    val (qobuzAppSecret, onQobuzAppSecretChange) = rememberPreference(QobuzAppSecretKey, "")
    val (qobuzUserAuthToken, onQobuzUserAuthTokenChange) = rememberPreference(QobuzUserAuthTokenKey, "")

    var activeLosslessSheet by remember { mutableStateOf<String?>(null) }
    var showTokenEditor by remember { mutableStateOf(false) }
    var showSpotifyLogin by rememberSaveable { mutableStateOf(false) }
    var showWebViewLogin by remember { mutableStateOf(false) }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            showWebViewLogin = false
        }
    }

    val onLegacyPoTokenChange: (String) -> Unit = { value ->
        PreferenceStore.launchEdit(context.dataStore) {
            putLegacyPoToken(value)
        }
    }

    val lazyListState = rememberLazyListState()

    LazyColumn(
        state = lazyListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = page.id.name, contentType = "header") {
            Box(modifier = Modifier.padding(horizontal = 24.dp)) {
                ExpressivePageHeader(
                    iconResId = page.iconResId,
                    titleResId = page.titleResId,
                    subtitleResId = page.subtitleResId,
                )
            }
        }

        item(key = "customization_group", contentType = "customizationGroup") {
            re.muwmix.yuma.ui.component.PreferenceGroup(
                modifier = Modifier.widthIn(max = OnboardingContentMaxWidth).fillMaxWidth()
            ) {
                item {
                    OnboardingAccountCard(
                        isLoggedIn = isLoggedIn,
                        accountName = displayName,
                        accountHandle = accountChannelHandle.ifBlank { accountEmail },
                        accountImageUrl = accountImageUrl,
                        onLoginClick = { showWebViewLogin = true },
                        onTokenLoginClick = { showTokenEditor = true },
                        onLogoutClick = {
                            onInnerTubeCookieChange("")
                            forgetAccount(context, clearWebAuthSession = true)
                        },
                    )
                }

                item {
                    ExpressiveSegmentedRow(
                        icon = painterResource(if (useSpotifyHome) R.drawable.spotify_icon else R.drawable.yt_music_icon),
                        title = stringResource(R.string.home_screen_provider),
                        subtitle = stringResource(R.string.home_screen_provider_desc),
                        selectedValue = useSpotifyHome,
                        onValueSelected = { isSpotify ->
                            if (isSpotify && !spotifyState.isAuthenticated) {
                                showSpotifyLogin = true
                            } else {
                                onUseSpotifyHomeChange(isSpotify)
                            }
                        },
                    )
                }

                item {
                    re.muwmix.yuma.ui.screens.settings.DarkModeSelector(
                        darkMode = darkMode,
                        onDarkModeChange = onDarkModeChange
                    )
                }

                item {
                    re.muwmix.yuma.ui.screens.settings.HomeBackgroundSelector(
                        homeBackgroundStyle = homeBackgroundStyle,
                        onHomeBackgroundStyleChange = onHomeBackgroundStyleChange
                    )
                }

                item {
                    SwitchPreference(
                        title = { Text(stringResource(R.string.enable_lossless)) },
                        description = stringResource(R.string.monochrome_streaming_notice),
                        icon = { Icon(painterResource(R.drawable.album), null) },
                        checked = enableLossless || playbackSource == PlaybackSource.FLAC,
                        onCheckedChange = { enabled ->
                            onEnableLosslessChange(enabled)
                            onPlaybackSourceChange(if (enabled) PlaybackSource.FLAC else PlaybackSource.YT_MUSIC)
                        },
                    )
                }

                item(visible = enableLossless || playbackSource == PlaybackSource.FLAC) {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.provider_monochrome)) },
                        icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                        onClick = { activeLosslessSheet = "monochrome" },
                        showChevron = true,
                    )
                }

                item(visible = enableLossless || playbackSource == PlaybackSource.FLAC) {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.provider_qobuz)) },
                        description = qobuzAccountState.connectedEmail.takeIf { it.isNotBlank() },
                        icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                        onClick = { activeLosslessSheet = "qbdlx" },
                        showChevron = true,
                    )
                }
            }
        }
    }

    if (showTokenEditor) {
        TokenEditorDialog(
            innerTubeCookie = innerTubeCookie,
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            accountNamePref = accountNamePref,
            accountEmail = accountEmail,
            accountChannelHandle = accountChannelHandle,
            onInnerTubeCookieChange = onInnerTubeCookieChange,
            onPoTokenChange = onLegacyPoTokenChange,
            onVisitorDataChange = onVisitorDataChange,
            onDataSyncIdChange = onDataSyncIdChange,
            onAccountNameChange = onAccountNameChange,
            onAccountEmailChange = onAccountEmailChange,
            onAccountChannelHandleChange = onAccountChannelHandleChange,
            onDismiss = { showTokenEditor = false },
        )
    }

    if (showSpotifyLogin) {
        SpotifyLoginSheet(
            uiState = spotifyState,
            onLoginWithEmail = spotifyAccountViewModel::loginWithEmail,
            onLoginWithPassword = spotifyAccountViewModel::loginWithPassword,
            onSubmitOtpCode = spotifyAccountViewModel::submitOtpCode,
            onCancelLogin = spotifyAccountViewModel::cancelLogin,
            onDismiss = { showSpotifyLogin = false },
            onLoginWithGoogle = spotifyAccountViewModel::loginWithGoogle,
            onConnected = { onUseSpotifyHomeChange(true) },
        )
    }

    if (activeLosslessSheet == "monochrome") {
        MonochromeConfigSheet(enableMonochrome, onEnableMonochromeChange, monochromeServers, onMonochromeServersChange) { activeLosslessSheet = null }
    }

    if (activeLosslessSheet == "qbdlx") {
        QobuzConfigSheet(
            enabled = enableQobuz,
            onEnabledChange = onEnableQobuzChange,
            connectedEmail = qobuzAccountState.connectedEmail,
            isLoading = qobuzAccountState.isLoading,
            error = qobuzAccountState.error,
            onConnect = qobuzAccountViewModel::connect,
            onDisconnect = qobuzAccountViewModel::disconnect,
            onClearError = qobuzAccountViewModel::clearError,
            appId = qobuzAppId,
            onAppIdChange = onQobuzAppIdChange,
            appSecret = qobuzAppSecret,
            onAppSecretChange = onQobuzAppSecretChange,
            userAuthToken = qobuzUserAuthToken,
            onUserAuthTokenChange = onQobuzUserAuthTokenChange,
        ) { activeLosslessSheet = null }
    }

    if (showWebViewLogin) {
        Dialog(
            onDismissRequest = { showWebViewLogin = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val loginNavController = remember(context) {
                object : NavHostController(context) {
                    override fun navigateUp(): Boolean {
                        showWebViewLogin = false
                        return true
                    }
                    override fun popBackStack(): Boolean {
                        showWebViewLogin = false
                        return true
                    }
                }.apply {
                    navigatorProvider.addNavigator(androidx.navigation.compose.ComposeNavigator())
                    navigatorProvider.addNavigator(androidx.navigation.compose.DialogNavigator())
                }
            }
            LoginScreen(
                navController = loginNavController,
            )
        }
    }
}

@Composable
private fun OnboardingAccountCard(
    isLoggedIn: Boolean,
    accountName: String,
    accountHandle: String,
    accountImageUrl: String?,
    onLoginClick: () -> Unit,
    onTokenLoginClick: () -> Unit,
    onLogoutClick: () -> Unit,
) {
    val colors = LocalYumaColors.current
    val context = LocalContext.current
    val groupPosition = LocalPreferenceGroupPosition.current
    val shape =
        when (groupPosition) {
            null,
            PreferenceGroupPosition.Single -> RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)
            PreferenceGroupPosition.First ->
                RoundedCornerShape(
                    topStart = SettingsDimensions.SegmentedCornerLarge,
                    topEnd = SettingsDimensions.SegmentedCornerLarge,
                    bottomStart = SettingsDimensions.SegmentedCornerSmall,
                    bottomEnd = SettingsDimensions.SegmentedCornerSmall,
                )
            PreferenceGroupPosition.Middle -> RoundedCornerShape(SettingsDimensions.SegmentedCornerSmall)
            PreferenceGroupPosition.Last ->
                RoundedCornerShape(
                    topStart = SettingsDimensions.SegmentedCornerSmall,
                    topEnd = SettingsDimensions.SegmentedCornerSmall,
                    bottomStart = SettingsDimensions.SegmentedCornerLarge,
                    bottomEnd = SettingsDimensions.SegmentedCornerLarge,
                )
        }
    val buttonShape = RoundedCornerShape(14.dp)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor = colors.glassBackground,
                    borderColor = colors.glassBorder,
                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                )
                .clip(shape)
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val avatarRequest =
                remember(accountImageUrl, context) {
                    val url = accountImageUrl
                    if (url.isNullOrBlank()) {
                        null
                    } else {
                        ImageRequest.Builder(context)
                            .data(url)
                            .crossfade(true)
                            .build()
                    }
                }

            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (isLoggedIn && avatarRequest != null) {
                    AsyncImage(
                        model = avatarRequest,
                        placeholder = painterResource(R.drawable.person),
                        error = painterResource(R.drawable.person),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        painter = painterResource(if (isLoggedIn) R.drawable.account else R.drawable.person),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (isLoggedIn) accountName else stringResource(R.string.login),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = LocalArchiveTuneFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle =
                    if (isLoggedIn) {
                        accountHandle.ifBlank { stringResource(R.string.account) }
                    } else {
                        stringResource(R.string.not_logged_in)
                    }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (isLoggedIn) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .yumaClickable(onClick = onLogoutClick)
                        .yumaGlassCard(
                            shape = buttonShape,
                            backgroundColor = colors.glassBackground,
                            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.40f),
                            strokeWidth = SettingsDimensions.GlassBorderThickness,
                        )
                        .clip(buttonShape)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.action_logout),
                    fontFamily = LocalArchiveTuneFontFamily.current,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .yumaClickable(onClick = onLoginClick)
                            .clip(buttonShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.login),
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .yumaClickable(onClick = onTokenLoginClick)
                            .yumaGlassCard(
                                shape = buttonShape,
                                backgroundColor = colors.glassBackground,
                                borderColor = colors.glassBorder,
                                strokeWidth = SettingsDimensions.GlassBorderThickness,
                            )
                            .clip(buttonShape)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.advanced_login),
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
