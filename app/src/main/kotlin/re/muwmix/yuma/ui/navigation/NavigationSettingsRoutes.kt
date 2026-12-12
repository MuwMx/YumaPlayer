/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.navigation

import android.net.Uri
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import re.muwmix.yuma.constants.UpdateChannel
import re.muwmix.yuma.defaultUpdateChannel
import re.muwmix.yuma.ui.screens.audiolab.AudioFxScreen
import re.muwmix.yuma.ui.screens.audiolab.AudioLabEqualizerScreen
import re.muwmix.yuma.ui.screens.audiolab.AudioLabScreen
import re.muwmix.yuma.ui.screens.audiolab.AudioPassScreen
import re.muwmix.yuma.ui.screens.audiolab.quality.AudioQualitySourcesScreen
import re.muwmix.yuma.ui.screens.audiolab.stage.StageScreen
import re.muwmix.yuma.ui.screens.audiolab.transitions.TransitionsScreen
import re.muwmix.yuma.ui.screens.login.LOGIN_ROUTE
import re.muwmix.yuma.ui.screens.login.LOGIN_URL_ARGUMENT
import re.muwmix.yuma.ui.screens.login.LoginScreen
import re.muwmix.yuma.ui.screens.settings.AboutScreen
import re.muwmix.yuma.ui.screens.settings.AccountSettings
import re.muwmix.yuma.ui.screens.settings.AiIntegrationSettings
import re.muwmix.yuma.ui.screens.settings.AppearanceContract
import re.muwmix.yuma.ui.screens.settings.AppearanceSettings
import re.muwmix.yuma.ui.screens.settings.BackupAndRestore
import re.muwmix.yuma.ui.screens.settings.ChangelogScreen
import re.muwmix.yuma.ui.screens.settings.ContentSettings
import re.muwmix.yuma.ui.screens.settings.DebugSettings
import re.muwmix.yuma.ui.screens.settings.DiscordSettings
import re.muwmix.yuma.ui.screens.settings.graphics.GraphicsContract
import re.muwmix.yuma.ui.screens.settings.graphics.GraphicsSettings
import re.muwmix.yuma.ui.screens.settings.HiddenPlaylistsScreen
import re.muwmix.yuma.ui.screens.settings.IconScreen
import re.muwmix.yuma.ui.screens.settings.IntegrationScreen
import re.muwmix.yuma.ui.screens.settings.InternetSettings
import re.muwmix.yuma.ui.screens.settings.LastFMSettings
import re.muwmix.yuma.ui.screens.settings.LyricsSettings
import re.muwmix.yuma.ui.screens.settings.MusicTogetherScreen
import re.muwmix.yuma.ui.screens.settings.PalettePickerScreen
import re.muwmix.yuma.ui.screens.settings.player.PlayerSettings
import re.muwmix.yuma.ui.screens.settings.PoTokenScreen
import re.muwmix.yuma.ui.screens.settings.PrivacySettings
import re.muwmix.yuma.ui.screens.settings.StorageSettings
import re.muwmix.yuma.ui.screens.settings.ThemeCreatorScreen
import re.muwmix.yuma.ui.screens.settings.spotify.transfer.SpotifyTransferScreen
import re.muwmix.yuma.ui.state.UpdateState

internal fun NavGraphBuilder.settingsNavigationRoutes(
    navController: NavHostController,
    updateState: UpdateState,
) {
    composable("settings/account") {
        AccountSettings(navController, updateState)
    }
    composable("settings/hidden_playlists") {
        HiddenPlaylistsScreen(navController)
    }
    composable("settings/appearance") {
        AppearanceSettings(navController)
    }
    composable(GraphicsContract.GRAPHICS_SETTINGS_ROUTE) {
        GraphicsSettings(navController)
    }
    composable(AppearanceContract.CANVAS_ROUTE) {
        re.muwmix.yuma.ui.screens.settings.canvas.CanvasSettings(navController)
    }
    composable("settings/appearance/icon") {
        IconScreen(navController)
    }
    composable("settings/appearance/palette_picker") {
        PalettePickerScreen(navController)
    }
    composable("settings/appearance/theme_creator") {
        ThemeCreatorScreen(navController)
    }
    composable("settings/content") {
        ContentSettings(navController)
    }
    composable("settings/player") {
        PlayerSettings(navController)
    }
    composable("settings/audio_lab") {
        AudioLabScreen(navController = navController)
    }
    composable("settings/audio_lab/equalizer") {
        AudioLabEqualizerScreen(navController = navController)
    }
    composable("settings/audio_lab/fx") {
        AudioFxScreen(navController = navController)
    }
    composable("settings/audio_lab/stage") {
        StageScreen(navController = navController)
    }
    composable("settings/audio_lab/quality") {
        AudioQualitySourcesScreen(navController = navController)
    }
    composable("settings/audio_lab/pass") {
        AudioPassScreen(navController = navController)
    }
    composable("settings/audio_lab/transitions") {
        TransitionsScreen(navController = navController)
    }
    composable("settings/lyrics") {
        LyricsSettings(navController)
    }
    composable("settings/internet") {
        InternetSettings(navController)
    }
    composable("settings/storage") {
        StorageSettings(navController)
    }
    composable("settings/privacy") {
        PrivacySettings(navController)
    }
    composable("settings/backup_restore") {
        BackupAndRestore(navController)
    }
    composable("settings/discord") {
        DiscordSettings(navController)
    }
    composable("settings/integration") {
        IntegrationScreen(navController)
    }
    composable("settings/spotify/transfer") {
        SpotifyTransferScreen(navController)
    }
    composable("settings/ai_integration") {
        AiIntegrationSettings(navController)
    }
    composable("settings/music_together") {
        MusicTogetherScreen(navController)
    }
    composable("settings/lastfm") {
        LastFMSettings(navController)
    }
    composable("settings/discord/experimental") {
        re.muwmix.yuma.ui.screens.settings
            .DiscordExperimental(navController)
    }
    composable("settings/misc") {
        DebugSettings(navController)
    }
    composable(
        route = "settings/changelog?channel={channel}",
        arguments =
            listOf(
                navArgument("channel") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { backStackEntry ->
        val channelName = backStackEntry.arguments?.getString("channel")
        val channel =
            channelName?.let {
                runCatching { UpdateChannel.valueOf(it) }.getOrNull()
            } ?: defaultUpdateChannel
        ChangelogScreen(navController, channel = channel)
    }
    composable("settings/about") {
        AboutScreen(navController)
    }
    composable("settings/po_token") {
        PoTokenScreen(navController)
    }
    composable(
        route = "$LOGIN_ROUTE?$LOGIN_URL_ARGUMENT={$LOGIN_URL_ARGUMENT}",
        arguments =
            listOf(
                navArgument(LOGIN_URL_ARGUMENT) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { backStackEntry ->
        LoginScreen(
            navController,
            startUrl = backStackEntry.arguments?.getString(LOGIN_URL_ARGUMENT)?.let(Uri::decode),
        )
    }
}
