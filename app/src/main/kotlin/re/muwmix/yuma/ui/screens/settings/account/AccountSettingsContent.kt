/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.screens.settings.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.component.glass.rememberGlassState
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.constants.SpotifyAccountAvatarUrlKey
import re.muwmix.yuma.constants.SpotifyAccountNameKey
import re.muwmix.yuma.constants.SpotifyConnectedKey
import re.muwmix.yuma.constants.UseSpotifyHomeKey
import re.muwmix.yuma.ui.component.YumaBackButton
import re.muwmix.yuma.ui.scaffold.HeaderGlassBackdrop
import re.muwmix.yuma.ui.scaffold.rememberHeaderScrollProgress
import re.muwmix.yuma.ui.screens.settings.AccountSettingsUiActions
import re.muwmix.yuma.ui.screens.settings.AccountSettingsUiState
import re.muwmix.yuma.ui.screens.settings.components.SettingsScreenBackground
import re.muwmix.yuma.ui.screens.settings.account.header.ProfileHeroHeader
import re.muwmix.yuma.ui.screens.settings.account.sections.AccountGeneralSection
import re.muwmix.yuma.ui.screens.settings.account.sections.AccountIntegrationSection
import re.muwmix.yuma.ui.screens.settings.account.sections.AccountMiscSection
import re.muwmix.yuma.ui.screens.settings.account.sections.VersionStamp
import re.muwmix.yuma.ui.screens.settings.components.playerAwareBottomInset
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.utils.rememberPreference

@Composable
internal fun AccountSettingsContent(
    state: AccountSettingsUiState,
    actions: AccountSettingsUiActions,
    modifier: Modifier = Modifier,
) {
    SettingsScreenBackground(modifier = modifier) {
        Box(modifier = Modifier.fillMaxSize()) {
            val glassState = rememberGlassState()
            val lazyListState = rememberLazyListState()
            val headerProgress = rememberHeaderScrollProgress(
                lazyListState = lazyListState,
                hasCollapsibleHeader = true,
            )
            val isHeaderInViewport by remember {
                derivedStateOf {
                    val visible = lazyListState.layoutInfo.visibleItemsInfo
                    visible.isEmpty() || visible.any { it.index == 0 }
                }
            }

            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .glassRoot(glassState)
                    .windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)
                    ),
                contentPadding = PaddingValues(
                    top = 0.dp,
                    bottom = SettingsDimensions.ScreenBottomPadding + playerAwareBottomInset(),
                ),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SectionSpacing),
            ) {
                item {
                    val extractedColor = remember(state.extractedColorHex) {
                        state.extractedColorHex?.let {
                            try {
                                Color(it.toColorInt())
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }

                    val spotifyConnected by rememberPreference(SpotifyConnectedKey, false)
                    val spotifyAccountName by rememberPreference(SpotifyAccountNameKey, "")
                    val spotifyAvatarUrl by rememberPreference(SpotifyAccountAvatarUrlKey, "")
                    val useSpotifyHome by rememberPreference(UseSpotifyHomeKey, false)
                    val showSpotifyProfile = spotifyConnected && (useSpotifyHome || !state.isLoggedIn)

                    ProfileHeroHeader(
                        avatarUrl = if (showSpotifyProfile) spotifyAvatarUrl.ifBlank { state.accountImageUrl } else state.accountImageUrl,
                        displayName = if (showSpotifyProfile) spotifyAccountName.ifBlank { state.displayName } else state.displayName,
                        handle = if (showSpotifyProfile) "Spotify" else state.accountHandle.ifBlank { state.accountEmail },
                        accentColor = extractedColor ?: MaterialTheme.colorScheme.primary,
                        isLoggedIn = state.isLoggedIn || showSpotifyProfile,
                        isViewportVisible = isHeaderInViewport,
                        onAccountActionClick = actions.onOpenAccountMenu,
                    )
                }

                item {
                    AccountGeneralSection(
                        isLoggedIn = state.isLoggedIn,
                        useLoginForBrowse = state.useLoginForBrowse,
                        onUseLoginForBrowseChange = actions.onUseLoginForBrowseChange,
                        ytmSync = state.ytmSync,
                        onYtmSyncChange = actions.onYtmSyncChange,
                        serverQueueSync = state.serverQueueSync,
                        onServerQueueSyncChange = actions.onServerQueueSyncChange,
                        forceSyncOnAccountSwitch = state.forceSyncOnAccountSwitch,
                        onForceSyncOnAccountSwitchChange = actions.onForceSyncOnAccountSwitchChange,
                    )
                }

                item {
                    AccountIntegrationSection(
                        spotifyState = state.spotifyState,
                        useSpotifyHome = state.useSpotifyHome,
                        spotifySyncLikes = state.spotifySyncLikes,
                        hideYtmLikedSongs = state.hideYtmLikedSongs,
                        onSpotifyEntryClick = actions.onSpotifyClick,
                        onUseSpotifyHomeChange = actions.onUseSpotifyHomeChange,
                        onSpotifySyncLikesChange = actions.onSpotifySyncLikesChange,
                        onHideYtmLikedSongsChange = actions.onHideYtmLikedSongsChange,
                        onNavigateSpotifyTransfer = actions.onNavigateSpotifyTransfer,
                        onNavigateIntegration = actions.onNavigateIntegration,
                        onNavigateMusicTogether = actions.onNavigateMusicTogether,
                    )
                }

                item {
                    AccountMiscSection(
                        tokenActionTitle = state.tokenActionTitle,
                        tokenDescription = state.tokenDescription,
                        tokenPreview = state.tokenPreview,
                        showToken = state.showToken,
                        onNavigateHiddenPlaylists = actions.onNavigateHiddenPlaylists,
                        onTokenEntryClick = actions.onTokenRowClick,
                        onRevealToken = actions.onRevealToken,
                    )
                }

                item {
                    VersionStamp(modifier = Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding))
                }
            }

            Box(modifier = Modifier.align(Alignment.TopCenter)) {
                HeaderGlassBackdrop(
                    progress = headerProgress,
                    hasCollapsibleHeader = true,
                    glassState = glassState,
                    alwaysShowFallback = true,
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                TopAppBar(
                    title = {},
                    navigationIcon = {
                        YumaBackButton(
                            onClick = actions.onNavigateUp,
                            onLongClick = actions.onNavigateHome,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    },
                    windowInsets = TopAppBarDefaults.windowInsets,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                )
            }
        }
    }
}