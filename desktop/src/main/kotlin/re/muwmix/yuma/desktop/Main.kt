/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.state.AppScreen
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.desktop.theme.PoppinsFamily
import re.muwmix.yuma.desktop.theme.YumaDesktopTheme
import re.muwmix.yuma.desktop.ui.Avatar
import re.muwmix.yuma.desktop.ui.BottomPlayerBar
import re.muwmix.yuma.desktop.ui.DetailScreen
import re.muwmix.yuma.desktop.ui.FullPlayerScreen
import re.muwmix.yuma.desktop.ui.HomeScreen
import re.muwmix.yuma.desktop.ui.LibraryScreen
import re.muwmix.yuma.desktop.ui.LoginScreen
import re.muwmix.yuma.desktop.ui.OnboardingScreen
import re.muwmix.yuma.desktop.ui.PrimaryButton
import re.muwmix.yuma.desktop.ui.SearchScreen
import re.muwmix.yuma.desktop.ui.SettingsScreen
import re.muwmix.yuma.desktop.ui.StatsScreen
import re.muwmix.yuma.desktop.ui.YumaDialogs
import re.muwmix.yuma.desktop.ui.YumaSnackbarHost
import re.muwmix.yuma.desktop.util.ArtworkColor
import java.awt.Dimension
import androidx.compose.ui.graphics.vector.ImageVector

fun main() = application {
    val controller = remember { AppController() }
    val state = controller.state
    val windowState = rememberWindowState(width = 1420.dp, height = 900.dp)

    val darkTheme = when (state.settings.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }

    val windowTitle = state.currentSong?.let { song ->
        if (song.title.isNotBlank()) "${song.title} • YumaPlayer" else "YumaPlayer"
    } ?: "YumaPlayer"

    val accentSeed by produceState<Color?>(
        initialValue = null,
        state.settings.dynamicColor,
        state.currentSong?.thumbnail,
    ) {
        value = if (state.settings.dynamicColor) {
            ArtworkColor.accent(state.currentSong?.thumbnail)
        } else {
            null
        }
    }

    Window(
        onCloseRequest = {
            runCatching { controller.shutdown() }
            exitApplication()
        },
        state = windowState,
        title = windowTitle,
        icon = painterResource("icons/yuma.png"),
        onKeyEvent = { event -> handleShortcut(controller, event) },
    ) {
        SideEffect {
            if (window.minimumSize.width < 1100) {
                window.minimumSize = Dimension(1100, 720)
            }
        }

        YumaDesktopTheme(
            darkTheme = darkTheme,
            accentSeed = accentSeed,
            animationsEnabled = state.settings.animationsEnabled,
        ) {
            val palette = LocalYumaPalette.current
            Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
                when {
                    !state.settings.onboardingCompleted -> OnboardingScreen(controller)
                    state.showLogin -> LoginScreen(controller)
                    else -> AppShell(controller)
                }

                if (state.showFullPlayer && state.settings.onboardingCompleted && !state.showLogin) {
                    FullPlayerScreen(controller)
                }

                YumaDialogs(controller)
                YumaSnackbarHost(controller)
            }
        }
    }
}

@Composable
private fun AppShell(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    Row(modifier = Modifier.fillMaxSize().background(palette.background)) {
        Sidebar(controller)
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.divider))
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val detail = state.detail
                if (detail != null) {
                    DetailScreen(controller, detail)
                } else {
                    when (state.screen) {
                        AppScreen.Home -> HomeScreen(controller)
                        AppScreen.Search -> SearchScreen(controller)
                        AppScreen.Library -> LibraryScreen(controller)
                        AppScreen.Stats -> StatsScreen(controller)
                        AppScreen.Settings -> SettingsScreen(controller)
                    }
                }
            }
            BottomPlayerBar(controller)
        }
    }
}

@Composable
private fun Sidebar(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current

    Column(
        modifier = Modifier
            .width(224.dp)
            .fillMaxHeight()
            .background(palette.backgroundElevated)
            .padding(horizontal = 14.dp, vertical = 18.dp),
    ) {
        // Brand
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(palette.gradientPrimary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Column {
                Text(
                    text = "YumaPlayer",
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = PoppinsFamily,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Desktop edition",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                )
            }
        }

        Spacer(Modifier.height(26.dp))

        // Navigation
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SidebarNavItem(
                icon = Icons.Rounded.Home,
                label = "Home",
                selected = state.screen == AppScreen.Home && state.detail == null,
                onClick = { controller.openScreen(AppScreen.Home) },
            )
            SidebarNavItem(
                icon = Icons.Rounded.Search,
                label = "Search",
                selected = state.screen == AppScreen.Search && state.detail == null,
                onClick = { controller.openScreen(AppScreen.Search) },
            )
            SidebarNavItem(
                icon = Icons.Rounded.LibraryMusic,
                label = "Library",
                selected = state.screen == AppScreen.Library && state.detail == null,
                onClick = { controller.openScreen(AppScreen.Library) },
            )
            SidebarNavItem(
                icon = Icons.Rounded.BarChart,
                label = "Stats",
                selected = state.screen == AppScreen.Stats && state.detail == null,
                onClick = { controller.openScreen(AppScreen.Stats) },
            )
            SidebarNavItem(
                icon = Icons.Rounded.Settings,
                label = "Settings",
                selected = state.screen == AppScreen.Settings && state.detail == null,
                onClick = { controller.openScreen(AppScreen.Settings) },
            )
        }

        Spacer(Modifier.weight(1f))

        // Account card
        val account = state.currentAccount
        if (account != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                    .clickable { controller.openScreen(AppScreen.Settings) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Avatar(account.thumbnailUrl, account.label, size = 38.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(palette.success))
                        Text(
                            text = if (state.librarySyncing) "Syncing…" else "YouTube Music",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(palette.surfaceHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Guest listener",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Sync is paused",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                        )
                    }
                }
                PrimaryButton(
                    text = "Sign in",
                    icon = Icons.Rounded.Login,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        state.loginError = null
                        state.showLogin = true
                    },
                )
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalYumaPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(if (selected) palette.primary.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) palette.primary else palette.textSecondary,
            modifier = Modifier.size(21.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) palette.textPrimary else palette.textSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
        if (selected) {
            Spacer(Modifier.weight(1f))
            Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(palette.primary))
        }
    }
}

private fun handleShortcut(controller: AppController, event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val state = controller.state

    if (event.key == Key.Escape) {
        return when {
            state.showFullPlayer -> { state.showFullPlayer = false; true }
            state.showPasteCookie -> {
                if (!state.loginBusy) { state.showPasteCookie = false; state.loginError = null }
                true
            }
            state.showSleepTimer -> { state.showSleepTimer = false; true }
            state.showSettingsEqualizer -> { state.showSettingsEqualizer = false; true }
            state.showAddToPlaylist != null -> { state.showAddToPlaylist = null; true }
            state.showCreatePlaylist -> { state.showCreatePlaylist = false; state.createPlaylistSong = null; true }
            state.renamePlaylist != null -> { state.renamePlaylist = null; true }
            state.showResetConfirm -> { state.showResetConfirm = false; true }
            state.showSpotifyImport -> { controller.closeSpotifyDialog(); true }
            state.detail != null -> { controller.backFromDetail(); true }
            else -> false
        }
    }

    if (event.isCtrlPressed && event.key == Key.F) {
        state.showFullPlayer = false
        controller.openScreen(AppScreen.Search)
        return true
    }

    if (event.isCtrlPressed && event.key == Key.Spacebar) {
        if (state.settings.onboardingCompleted && !state.showLogin) controller.togglePlayPause()
        return true
    }

    if (event.isCtrlPressed && event.key == Key.DirectionRight) {
        if (state.settings.onboardingCompleted && !state.showLogin) controller.next()
        return true
    }
    if (event.isCtrlPressed && event.key == Key.DirectionLeft) {
        if (state.settings.onboardingCompleted && !state.showLogin) controller.previous()
        return true
    }

    if (event.key == Key.Spacebar) {
        val overlayOpen = state.showLogin || !state.settings.onboardingCompleted || state.showFullPlayer ||
            state.showPasteCookie || state.showAddToPlaylist != null || state.showCreatePlaylist ||
            state.renamePlaylist != null || state.showSpotifyImport || state.showResetConfirm ||
            state.showSettingsEqualizer || state.showSleepTimer
        if (!overlayOpen && state.currentSong != null) {
            controller.togglePlayPause()
            return true
        }
    }
    return false
}
