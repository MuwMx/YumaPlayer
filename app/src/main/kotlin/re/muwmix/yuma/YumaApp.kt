/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma

import android.app.UiModeManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.first
import re.muwmix.yuma.app.init.rememberAppSplashState
import re.muwmix.yuma.constants.AmbientCanvasPresetKey
import re.muwmix.yuma.constants.AnimationLevelKey
import re.muwmix.yuma.constants.AppFontPreference
import re.muwmix.yuma.constants.CustomFontUriKey
import re.muwmix.yuma.constants.CustomThemeColorKey
import re.muwmix.yuma.constants.DarkModeKey
import re.muwmix.yuma.constants.DisableAnimationsKey
import re.muwmix.yuma.constants.DotMatrixAccentsKey
import re.muwmix.yuma.constants.DynamicThemeKey
import re.muwmix.yuma.constants.FontPreferenceKey
import re.muwmix.yuma.constants.HomeBackgroundBrightnessKey
import re.muwmix.yuma.constants.HomeBackgroundParallaxEnabledKey
import re.muwmix.yuma.constants.HomeBackgroundParallaxStrengthKey
import re.muwmix.yuma.constants.HomeBackgroundStyle
import re.muwmix.yuma.constants.HomeBackgroundStyleKey
import re.muwmix.yuma.constants.MarqueeEnabledKey
import re.muwmix.yuma.constants.PureBlackKey
import re.muwmix.yuma.constants.RandomHomeBackgroundOnStartupKey
import re.muwmix.yuma.constants.ScrollCurveEnabledKey
import re.muwmix.yuma.constants.SettingsLayoutKey
import re.muwmix.yuma.constants.UpdateChannelKey
import re.muwmix.yuma.constants.UseSystemFontKey
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.onboarding.OnboardingViewModel
import re.muwmix.yuma.download.DownloadUtil
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.ui.PlayerViewModel
import re.muwmix.yuma.ui.component.BottomSheetPageState
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.YumaAmbientCanvas
import re.muwmix.yuma.ui.component.YumaCanvasPreset
import re.muwmix.yuma.ui.rememberDynamicThemeColor
import re.muwmix.yuma.ui.scaffold.ScaffoldShell
import re.muwmix.yuma.ui.screens.onboarding.OnboardingRoute
import re.muwmix.yuma.ui.screens.settings.DarkMode
import re.muwmix.yuma.ui.system.SystemBarController
import re.muwmix.yuma.ui.theme.ArchiveTuneTheme
import re.muwmix.yuma.ui.utils.LocalAppContentObscured
import re.muwmix.yuma.utils.SyncUtils
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.isLowRamDevice
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference

@Composable
fun YumaApp(
    activity: ComponentActivity,
    database: MusicDatabase,
    downloadUtil: DownloadUtil,
    syncUtils: SyncUtils,
    playerConnection: PlayerConnection?,
    systemBarController: SystemBarController,
    playerViewModel: PlayerViewModel,
    onboardingViewModel: OnboardingViewModel,
    pendingIntent: Intent?,
    onClearPendingIntent: () -> Unit,
    pendingBackupRestoreUri: Uri?,
    onClearPendingBackupRestoreUri: () -> Unit,
    aodModeLaunchRequestCount: Int,
    onResetAodLaunchRequestCount: () -> Unit,
    onNavControllerCreated: (NavHostController) -> Unit,
    onHandleIntent: (Intent?, NavHostController) -> Unit,
    isOnboardingCompleted: Boolean?,
    isReady: Boolean,
    onReadyChange: (Boolean) -> Unit,
) {
    val navController = rememberNavController()
    DisposableEffect(navController) {
        onNavControllerCreated(navController)
        onDispose {}
    }

    var playerExpansionFractionProvider by remember { mutableStateOf<() -> Float>({ 0f }) }
    val isHomeScreenVisible by remember {
        derivedStateOf { playerExpansionFractionProvider() < 0.99f }
    }

    val updateChannel by rememberEnumPreference(UpdateChannelKey, defaultValue = defaultUpdateChannel)

    val bottomSheetPageState = remember { BottomSheetPageState() }
    val menuState = remember { MenuState() }

    val enableDynamicTheme by rememberPreference(DynamicThemeKey, defaultValue = true)
    val customThemeColorValue by rememberPreference(CustomThemeColorKey, defaultValue = "default")
    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
    val defaultDisableAnimations = remember(activity) { activity.applicationContext.isLowRamDevice() }
    val legacyDisableAnimations by rememberPreference(
        DisableAnimationsKey,
        defaultValue = defaultDisableAnimations,
    )
    val defaultAnimationLevel = if (legacyDisableAnimations) AnimationLevel.OFF else AnimationLevel.FULL
    val animationLevel by rememberEnumPreference(
        AnimationLevelKey,
        defaultValue = defaultAnimationLevel,
    )
    val disableAnimations = animationLevel == AnimationLevel.OFF
    val settingsLayout by rememberEnumPreference(
        SettingsLayoutKey,
        defaultValue = SettingsLayout.BENTO,
    )
    val marqueeEnabled by rememberPreference(
        MarqueeEnabledKey,
        defaultValue = true,
    )
    val scrollCurveEnabled by rememberPreference(
        ScrollCurveEnabledKey,
        defaultValue = true,
    )
    val splashState =
        rememberAppSplashState(
            activity = activity,
            isReady = isReady,
            disableAnimations = disableAnimations,
            onReadyChange = onReadyChange,
        )
    val homeBackgroundStyle by
    rememberEnumPreference(
        HomeBackgroundStyleKey,
        HomeBackgroundStyle.PIXEL_SNOW,
    )

    val randomHomeBackgroundOnStartup by
    rememberPreference(
        RandomHomeBackgroundOnStartupKey,
        defaultValue = false,
    )

    val randomStartupStyle =
        remember(randomHomeBackgroundOnStartup) {
            HomeBackgroundStyle.entries.filterNot { it == HomeBackgroundStyle.OFF }.random()
        }

    val effectiveHomeBackgroundStyle =
        if (randomHomeBackgroundOnStartup) {
            randomStartupStyle
        } else {
            homeBackgroundStyle
        }

    val homeBackgroundParallaxEnabled by
    rememberPreference(
        HomeBackgroundParallaxEnabledKey,
        defaultValue = true,
    )
    val homeBackgroundParallaxStrength by rememberPreference(HomeBackgroundParallaxStrengthKey, defaultValue = 0.6f)
    val homeBackgroundBrightness by rememberPreference(HomeBackgroundBrightnessKey, defaultValue = 0.5f)
    val fontPreference by rememberEnumPreference(FontPreferenceKey, defaultValue = AppFontPreference.DEFAULT)
    val customFontUri by rememberPreference(CustomFontUriKey, defaultValue = "")
    val dotMatrixAccents by rememberPreference(DotMatrixAccentsKey, defaultValue = true)
    val legacyUseSystemFont by rememberPreference(UseSystemFontKey, defaultValue = false)
    val isSystemInDarkTheme = isSystemInDarkTheme()
    val useDarkTheme =
        remember(darkTheme, isSystemInDarkTheme) {
            if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
        }
    val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
    val pureBlack = pureBlackEnabled && useDarkTheme
    val ambientCanvasPresetName by rememberPreference(
        AmbientCanvasPresetKey,
        defaultValue = YumaCanvasPreset.PixelSnow.name,
    )
    val ambientCanvasPreset = remember(ambientCanvasPresetName) {
        YumaCanvasPreset.entries.firstOrNull { it.name == ambientCanvasPresetName } ?: YumaCanvasPreset.None
    }
    val isPlaying = playerConnection?.isPlaying?.collectAsStateWithLifecycle()?.value ?: false

    val dynamicThemeColorState =
        rememberDynamicThemeColor(
            activity = activity,
            playerConnection = playerConnection,
            enableDynamicTheme = enableDynamicTheme,
            customThemeColorValue = customThemeColorValue,
            isSystemInDarkTheme = isSystemInDarkTheme,
        )

    LaunchedEffect(legacyUseSystemFont) {
        if (!legacyUseSystemFont) return@LaunchedEffect
        val preferences = activity.dataStore.data.first()
        if (preferences[FontPreferenceKey] == null) {
            activity.dataStore.edit { it[FontPreferenceKey] = AppFontPreference.SYSTEM.name }
        }
    }

    LaunchedEffect(isReady, darkTheme) {
        if (!isReady) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            activity.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(
                when (darkTheme) {
                    DarkMode.ON -> UiModeManager.MODE_NIGHT_YES
                    DarkMode.OFF -> UiModeManager.MODE_NIGHT_NO
                    DarkMode.AUTO -> UiModeManager.MODE_NIGHT_AUTO
                },
            )
        } else {
            AppCompatDelegate.setDefaultNightMode(
                when (darkTheme) {
                    DarkMode.ON -> AppCompatDelegate.MODE_NIGHT_YES
                    DarkMode.OFF -> AppCompatDelegate.MODE_NIGHT_NO
                    DarkMode.AUTO -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                },
            )
        }
    }

    ArchiveTuneTheme(
        darkTheme = useDarkTheme,
        pureBlack = pureBlack,
        themeColor = dynamicThemeColorState.themeColor,
        seedPalette = if (!enableDynamicTheme) dynamicThemeColorState.seedPalette else null,
        useSystemDynamicColor = dynamicThemeColorState.useSystemDynamicColor,
        disableAnimations = disableAnimations,
        fontPreference = fontPreference,
        customFontUri = customFontUri,
        dotMatrixAccents = dotMatrixAccents,
    ) {
        LaunchedEffect(useDarkTheme) {
            systemBarController.setSystemBarAppearance(useDarkTheme)
        }

        if (isOnboardingCompleted == null || !isReady) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator()
            }
            return@ArchiveTuneTheme
        }

        if (isOnboardingCompleted == false || activity.intent.getBooleanExtra("force_onboarding", false)) {
            OnboardingRoute(viewModel = onboardingViewModel)
            return@ArchiveTuneTheme
        }

        Box(modifier = Modifier.fillMaxSize()) {
            if (ambientCanvasPreset != YumaCanvasPreset.None) {
                val isObscured = LocalAppContentObscured.current.value || playerExpansionFractionProvider() >= 0.99f
                YumaAmbientCanvas(
                    preset = ambientCanvasPreset,
                    isPlaying = isPlaying,
                    pureBlack = pureBlack,
                    isObscured = isObscured,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            ScaffoldShell(
                activity = activity,
                navController = navController,
                database = database,
                downloadUtil = downloadUtil,
                syncUtils = syncUtils,
                playerConnection = playerConnection,
                systemBarController = systemBarController,
                playerViewModel = playerViewModel,
                bottomSheetPageState = bottomSheetPageState,
                menuState = menuState,
                updateChannel = updateChannel,
                isHomeScreenVisible = isHomeScreenVisible,
                playerExpansionFraction = { playerExpansionFractionProvider() },
                onExpansionFraction = { playerExpansionFractionProvider = it },
                disableAnimations = disableAnimations,
                animationLevel = animationLevel,
                settingsLayout = settingsLayout,
                marqueeEnabled = marqueeEnabled,
                scrollCurveEnabled = scrollCurveEnabled,
                splashEnabled = splashState.splashEnabled,
                useDarkTheme = useDarkTheme,
                pureBlack = pureBlack,
                hasAmbientCanvas = ambientCanvasPreset != YumaCanvasPreset.None,
                homeBackgroundStyle = effectiveHomeBackgroundStyle,
                homeBackgroundParallaxEnabled = homeBackgroundParallaxEnabled,
                homeBackgroundParallaxStrength = homeBackgroundParallaxStrength,
                homeBackgroundBrightness = homeBackgroundBrightness,
                contentAlpha = splashState.contentAlpha,
                contentMounted = splashState.contentMounted,
                contentVisible = splashState.contentVisible,
                onPrewarmStart = splashState.onPrewarmStart,
                onBurstStart = splashState.onBurstStart,
                splashDone = splashState.splashDone,
                onSplashDismiss = splashState.onSplashDismiss,
                pendingIntent = pendingIntent,
                onClearPendingIntent = onClearPendingIntent,
                pendingBackupRestoreUri = pendingBackupRestoreUri,
                onClearPendingBackupRestoreUri = onClearPendingBackupRestoreUri,
                aodModeLaunchRequestCount = aodModeLaunchRequestCount,
                onResetAodLaunchRequestCount = onResetAodLaunchRequestCount,
                onHandleIntent = onHandleIntent,
            )
        }
    }
}
