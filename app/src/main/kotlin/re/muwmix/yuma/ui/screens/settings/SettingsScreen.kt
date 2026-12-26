/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class,
)

package re.muwmix.yuma.ui.screens.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.BuildConfig
import re.muwmix.yuma.LocalAnimationLevel
import re.muwmix.yuma.LocalSettingsLayout
import re.muwmix.yuma.R
import re.muwmix.yuma.SettingsLayout
import re.muwmix.yuma.constants.AccountChannelHandleKey
import re.muwmix.yuma.constants.AccountEmailKey
import re.muwmix.yuma.constants.AccountNameKey
import re.muwmix.yuma.constants.InnerTubeCookieKey
import re.muwmix.yuma.constants.SettingsLayoutKey
import re.muwmix.yuma.constants.SpotifyAccountAvatarUrlKey
import re.muwmix.yuma.constants.SpotifyAccountNameKey
import re.muwmix.yuma.constants.SpotifyConnectedKey
import re.muwmix.yuma.constants.UseSpotifyHomeKey
import re.muwmix.yuma.home.HomeViewModel
import re.muwmix.yuma.innertube.utils.hasYouTubeLoginCookie
import re.muwmix.yuma.ui.screens.settings.components.SettingsBentoGrid
import re.muwmix.yuma.ui.screens.settings.components.SettingsLayoutToggle
import re.muwmix.yuma.ui.screens.settings.components.SettingsPermissionBanner
import re.muwmix.yuma.ui.screens.settings.components.SettingsProfileCard
import re.muwmix.yuma.ui.screens.settings.components.SettingsSectionLabel
import re.muwmix.yuma.ui.screens.settings.components.SettingsSegmentedItem
import re.muwmix.yuma.ui.screens.settings.components.SettingsUpdateBanner
import re.muwmix.yuma.ui.screens.settings.components.YumaSettingsScaffold
import re.muwmix.yuma.ui.screens.settings.components.settingsLayoutMorphElement
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.state.UpdateState
import androidx.compose.runtime.CompositionLocalProvider
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaInPixelGroup
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.TestThemeWrapper
import re.muwmix.yuma.ui.theme.ThemePreviews
import re.muwmix.yuma.ui.theme.yumaPixelGroupContainer
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.utils.Updater
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    updateState: UpdateState,
    onClearUpdateBadge: () -> Unit = {},
) {

    val hasUpdate = updateState is UpdateState.SoftUpdate || updateState is UpdateState.CriticalUpdate

    val latestVersionName = when (updateState) {
        is UpdateState.SoftUpdate -> updateState.versionName
        is UpdateState.CriticalUpdate -> updateState.versionName
        else -> BuildConfig.VERSION_NAME
    }


    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val isAndroid12OrLater = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val storagePermission =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    val notificationPermission =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.POST_NOTIFICATIONS
        } else {
            null
        }

    var isStorageGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, storagePermission) == PackageManager.PERMISSION_GRANTED,
        )
    }

    var isNotificationGranted by remember {
        mutableStateOf(
            notificationPermission == null ||
                ContextCompat.checkSelfPermission(context, notificationPermission) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { result ->
            isStorageGranted = result[storagePermission] == true || isStorageGranted
            if (notificationPermission != null) {
                isNotificationGranted = result[notificationPermission] == true || isNotificationGranted
            }
        }

    val shouldShowPermissionHint = !isStorageGranted || !isNotificationGranted
    var isUpdateDismissed by remember { mutableStateOf(false) }
    val animationLevel = LocalAnimationLevel.current
    val (settingsLayout, onSettingsLayoutChange) = rememberEnumPreference(
        SettingsLayoutKey,
        defaultValue = LocalSettingsLayout.current,
    )
    val homeViewModel: HomeViewModel = hiltViewModel()
    val homeAccountName by homeViewModel.accountName.collectAsStateWithLifecycle()
    val accountImageUrl by homeViewModel.accountImageUrl.collectAsStateWithLifecycle()
    val accountBannerUrl by homeViewModel.accountBannerUrl.collectAsStateWithLifecycle()
    val (accountNamePref, _) = rememberPreference(AccountNameKey, "")
    val (accountEmail, _) = rememberPreference(AccountEmailKey, "")
    val (accountChannelHandle, _) = rememberPreference(AccountChannelHandleKey, "")
    val (innerTubeCookie, _) = rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(innerTubeCookie) { hasYouTubeLoginCookie(innerTubeCookie) }
    val (spotifyConnected, _) = rememberPreference(SpotifyConnectedKey, false)
    val (spotifyAccountName, _) = rememberPreference(SpotifyAccountNameKey, "")
    val (spotifyAvatarUrl, _) = rememberPreference(SpotifyAccountAvatarUrlKey, "")
    val (useSpotifyHome, _) = rememberPreference(UseSpotifyHomeKey, false)
    val showSpotifyProfile = spotifyConnected && (useSpotifyHome || !isLoggedIn)
    val resolvedAccountName = homeAccountName.ifBlank { accountNamePref }
    val settingsGroups = buildSettingsGroups(navController, isAndroid12OrLater, hasUpdate, context)

    YumaSettingsScaffold(
        title = {
            Text(
                text = stringResource(R.string.settings),
                fontFamily = LocalAccentFontFamily.current,
            )
        },
        onBackClick = navController::navigateUp,
        onBackLongClick = navController::backToMain,
        actions = {
            SettingsLayoutToggle(
                selectedLayout = settingsLayout,
                animationLevel = animationLevel,
                onLayoutChange = onSettingsLayoutChange,
            )
        },
        scrollable = true,
    ) {
        if (hasUpdate && !isUpdateDismissed) {
            SettingsUpdateBanner(
                latestVersion = latestVersionName,
                onClick = {
                    if (BuildConfig.DISTRIBUTION == "gms") {
                        navController.navigate("settings/update")
                    } else {
                        val releaseUrl = Updater.getLatestDownloadUrl().ifBlank {
                            "https://github.com/MuwMx/YumaPlayer/releases/latest"
                        }
                        try {
                            uriHandler.openUri(releaseUrl)
                        } catch (_: Exception) {
                            navController.navigate("settings/update")
                        }
                    }
                },
                onDismiss = { isUpdateDismissed = true },
                modifier =
                    Modifier
                        .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
                        .padding(bottom = SettingsDimensions.SectionSpacing),
            )
        }

        if (shouldShowPermissionHint) {
            SettingsPermissionBanner(
                onRequestPermission = {
                    val toRequest =
                        buildList {
                            if (!isStorageGranted) add(storagePermission)
                            if (!isNotificationGranted && notificationPermission != null) {
                                add(notificationPermission)
                            }
                        }
                    if (toRequest.isNotEmpty()) {
                        permissionLauncher.launch(toRequest.toTypedArray())
                    }
                },
                modifier =
                    Modifier
                        .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
                        .padding(bottom = SettingsDimensions.SectionSpacing),
            )
        }

        SettingsProfileCard(
            accountName = if (showSpotifyProfile) spotifyAccountName.ifBlank { resolvedAccountName } else resolvedAccountName,
            accountHandle = if (showSpotifyProfile) "Spotify" else accountChannelHandle,
            accountEmail = if (showSpotifyProfile) "" else accountEmail,
            avatarUrl = if (showSpotifyProfile) spotifyAvatarUrl.ifBlank { accountImageUrl } else accountImageUrl,
            bannerUrl = accountBannerUrl,
            isLoggedIn = isLoggedIn || showSpotifyProfile,
            onClick = { navController.navigate("settings/account") },
            modifier =
                Modifier
                    .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
                    .padding(bottom = SettingsDimensions.SectionSpacing),
        )

        SharedTransitionLayout {
            val layoutSharedScope = this
            AnimatedContent(
                targetState = settingsLayout,
                transitionSpec = {
                    when (animationLevel) {
                        AnimationLevel.OFF -> EnterTransition.None togetherWith ExitTransition.None
                        AnimationLevel.REDUCED -> EnterTransition.None togetherWith fadeOut(tween(100))
                        AnimationLevel.FULL -> EnterTransition.None togetherWith fadeOut(tween(120))
                    }
                },
                label = "settingsLayoutMorph",
            ) { targetLayout ->
                val layoutAnimScope = this
                when (targetLayout) {
                    SettingsLayout.LIST -> {
                        val tokens = LocalYumaDesignTokens.current
                        val yumaColors = LocalYumaColors.current
                        val groupCornerDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
                        val groupSurfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
                        val parentSurfaceColor = LocalYumaSurfaceColor.current
                        Column(modifier = Modifier.fillMaxWidth()) {
                            settingsGroups.forEachIndexed { groupIndex, group ->
                                SettingsSectionLabel(
                                    text = group.title,
                                    modifier = Modifier
                                        .padding(
                                            top = if (groupIndex == 0) 0.dp else SettingsDimensions.SectionSpacing,
                                            bottom = SettingsDimensions.SectionHeaderBottomPadding,
                                        )
                                        .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                                )

                                Column(
                                    verticalArrangement = Arrangement.spacedBy(
                                        if (tokens.pixelCornersEnabled) 0.dp else SettingsDimensions.SegmentedItemGap,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = SettingsDimensions.SegmentedGroupHorizontalPadding)
                                        .yumaPixelGroupContainer(
                                            backgroundColor = groupSurfaceColor,
                                            borderColor = yumaColors.glassBorder,
                                            cornerRadiusDp = groupCornerDp,
                                            tokens = tokens,
                                        ),
                                ) {
                                    CompositionLocalProvider(
                                        LocalYumaInPixelGroup provides tokens.pixelCornersEnabled,
                                        LocalYumaSurfaceColor provides if (tokens.pixelCornersEnabled) groupSurfaceColor else parentSurfaceColor,
                                    ) {
                                        group.items.forEachIndexed { index, settingsItem ->
                                            SettingsSegmentedItem(
                                                item = settingsItem,
                                                index = index,
                                                count = group.items.size,
                                                modifier = Modifier
                                                    .settingsLayoutMorphElement(
                                                        itemKey = settingsItem.key,
                                                        sharedTransitionScope = layoutSharedScope,
                                                        animatedVisibilityScope = layoutAnimScope,
                                                        animationLevel = animationLevel,
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsLayout.BENTO -> {
                        SettingsBentoGrid(
                            groups = settingsGroups,
                            sharedTransitionScope = layoutSharedScope,
                            animatedVisibilityScope = layoutAnimScope,
                            animationLevel = animationLevel,
                        )
                    }
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun SettingsScreenPreview() {
    TestThemeWrapper {
        SettingsScreen(
            navController = androidx.navigation.compose.rememberNavController(),
            updateState = UpdateState.NoUpdate,
            onClearUpdateBadge = {}
        )
    }
}