/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.state.AppScreen
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.desktop.util.Fmt
import java.io.File
import javax.swing.JFileChooser

private enum class SettingsPage(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
) {
    Account("Account & integrations", "YouTube Music, saved accounts and Spotify", Icons.Rounded.AccountCircle),
    Appearance("Appearance", "Theme, artwork accents, motion and library layout", Icons.Rounded.ColorLens),
    Playback("Playback & library", "Audio quality, lossless sources, filters and storage", Icons.Rounded.Headphones),
    Sync("Sync & backup", "Library sync, Android backups, folder, WebDAV and LAN", Icons.Rounded.CloudSync),
    Network("Network & services", "Proxy and connection settings", Icons.Rounded.Wifi),
    About("About", "Version, project links and license", Icons.Rounded.Info),
}

@Composable
fun SettingsScreen(controller: AppController) {
    var page by remember { mutableStateOf<SettingsPage?>(null) }
    val current = page
    if (current == null) {
        SettingsRoot(controller) { page = it }
    } else {
        SettingsDetail(controller, current) { page = null }
    }
}

@Composable
private fun SettingsRoot(controller: AppController, onOpen: (SettingsPage) -> Unit) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp),
    ) {
        item {
            ScreenHeader(
                title = "Settings",
                subtitle = "Manage your account, playback and desktop preferences",
            )
        }
        item {
            SettingsProfileCard(controller, onManage = { onOpen(SettingsPage.Account) })
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsPage.entries.chunked(2).forEach { rowPages ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        rowPages.forEach { page ->
                            SettingsCategoryCard(
                                page = page,
                                modifier = Modifier.weight(1f),
                                onClick = { onOpen(page) },
                            )
                        }
                        if (rowPages.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Text(
                text = "YumaPlayer Desktop 1.3.0",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textTertiary,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

@Composable
private fun SettingsProfileCard(controller: AppController, onManage: () -> Unit) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val account = state.currentAccount
    SettingsCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (account != null) {
                Avatar(account.thumbnailUrl, account.label, size = 64.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.label,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val sub = listOf(account.email, account.channelHandle).filter { it.isNotBlank() }.joinToString(" • ")
                    Text(
                        text = sub.ifBlank { "Signed in to YouTube Music" },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.success.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(palette.success))
                            Text(
                                text = if (state.librarySyncing) "Syncing library" else "YouTube Music connected",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.success,
                            )
                        }
                        if (state.library.lastSyncedAt > 0) {
                            Text(
                                text = "Synced ${Fmt.relativeTime(state.library.lastSyncedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary,
                            )
                        }
                    }
                }
                GridActionButton(text = "Manage account", icon = Icons.Rounded.AccountCircle, onClick = onManage)
            } else {
                Box(
                    modifier = Modifier.size(64.dp).clip(CircleShape).background(palette.surfaceHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(36.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Guest listener",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Sign in to sync your YouTube Music likes, playlists and history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                PrimaryButton(
                    text = "Sign in",
                    icon = Icons.Rounded.Login,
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
private fun SettingsCategoryCard(
    page: SettingsPage,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = modifier
            .height(136.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(palette.surface)
            .clickable(onClick = onClick)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(page.icon, contentDescription = null, tint = palette.primary, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textTertiary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = page.title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = page.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GridActionButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    SecondaryButton(text = text, icon = icon, onClick = onClick)
}

@Composable
private fun SettingsDetail(controller: AppController, page: SettingsPage, onBack: () -> Unit) {
    var advancedProviders by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp),
    ) {
        item {
            ScreenHeader(
                title = page.title,
                subtitle = page.subtitle,
                onBack = onBack,
            )
        }
        when (page) {
            SettingsPage.Account -> settingsAccount(controller)
            SettingsPage.Appearance -> settingsAppearance(controller)
            SettingsPage.Playback -> settingsPlayback(controller, advancedProviders) { advancedProviders = !advancedProviders }
            SettingsPage.Sync -> settingsSync(controller)
            SettingsPage.Network -> settingsNetwork(controller)
            SettingsPage.About -> settingsAbout(controller)
        }
    }
}

private fun LazyListScope.settingsAccount(controller: AppController) {
    val state = controller.state
    item { SettingsSectionLabel("YouTube Music") }
    item {
        SettingsCard {
            val account = state.currentAccount
            if (account != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Avatar(account.thumbnailUrl, account.label, size = 54.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(account.label, style = MaterialTheme.typography.titleMedium, color = LocalYumaPalette.current.textPrimary, fontWeight = FontWeight.Bold)
                        val sub = listOf(account.email, account.channelHandle).filter { it.isNotBlank() }.joinToString(" • ")
                        Text(
                            sub.ifBlank { "Signed in to YouTube Music" },
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalYumaPalette.current.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    SecondaryButton(
                        text = "Sync",
                        icon = Icons.Rounded.CloudSync,
                        enabled = !state.librarySyncing,
                        onClick = { controller.syncYouTubeLibrary(silent = false) },
                    )
                    GhostButton(
                        text = "Sign out",
                        icon = Icons.Rounded.Logout,
                        tint = LocalYumaPalette.current.error,
                        onClick = {
                            controller.logoutCurrent()
                            state.showLogin = true
                        },
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier.size(54.dp).clip(CircleShape).background(LocalYumaPalette.current.surfaceHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = LocalYumaPalette.current.textSecondary, modifier = Modifier.size(32.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sign in to sync your library", style = MaterialTheme.typography.titleMedium, color = LocalYumaPalette.current.textPrimary, fontWeight = FontWeight.Bold)
                        Text(
                            "Connect YouTube Music to sync liked songs, playlists and listening stats automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalYumaPalette.current.textSecondary,
                        )
                    }
                    PrimaryButton(
                        text = "Sign in",
                        icon = Icons.Rounded.Login,
                        onClick = {
                            state.loginError = null
                            state.showLogin = true
                        },
                    )
                }
            }

            if (state.accounts.accounts.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                DividerLine()
                Spacer(Modifier.height(10.dp))
                Text("Saved accounts", style = MaterialTheme.typography.labelLarge, color = LocalYumaPalette.current.textSecondary)
                state.accounts.accounts.forEach { acc ->
                    val selected = acc.id == state.currentAccount?.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { controller.switchAccount(acc.id) }
                            .padding(vertical = 7.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Avatar(acc.thumbnailUrl, acc.label, size = 34.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(acc.label, style = MaterialTheme.typography.bodyMedium, color = LocalYumaPalette.current.textPrimary)
                            if (acc.email.isNotBlank()) {
                                Text(acc.email, style = MaterialTheme.typography.labelSmall, color = LocalYumaPalette.current.textTertiary)
                            }
                        }
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = LocalYumaPalette.current.primary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { controller.removeAccount(acc.id) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove account", tint = LocalYumaPalette.current.textTertiary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    GhostButton(
                        text = "Add another account",
                        icon = Icons.Rounded.Add,
                        onClick = {
                            state.loginError = null
                            state.showLogin = true
                        },
                    )
                    Text(
                        "Switches to the new account once sign-in completes.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalYumaPalette.current.textTertiary,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }
        }
    }
    item { SettingsSectionLabel("Services") }
    item {
        SettingsCard {
            SettingsRow(
                icon = Icons.Rounded.MusicNote,
                title = "Spotify",
                subtitle = if (state.spotify.connected) {
                    "Connected as ${state.spotify.displayName.ifBlank { state.spotify.username }}"
                } else {
                    "Sign in with email code to import your Spotify playlists"
                },
                onClick = { controller.openSpotifyDialog() },
                trailing = {
                    if (state.spotify.connected) {
                        Text("Manage", style = MaterialTheme.typography.labelLarge, color = LocalYumaPalette.current.primary)
                    } else {
                        SecondaryButton(text = "Connect", onClick = { controller.openSpotifyDialog() })
                    }
                },
            )
            if (state.spotify.connected) {
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    GhostButton(
                        text = "Disconnect Spotify",
                        tint = LocalYumaPalette.current.error,
                        onClick = { controller.logoutSpotify() },
                    )
                }
            }
        }
    }
}

private fun LazyListScope.settingsAppearance(controller: AppController) {
    item { SettingsSectionLabel("Theme") }
    item {
        val settings = controller.state.settings
        val palette = LocalYumaPalette.current
        SettingsCard {
            SettingsSubTitle("Theme mode")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("dark" to "Dark", "light" to "Light", "system" to "System").forEach { (value, label) ->
                    YumaChip(
                        label = label,
                        selected = settings.themeMode == value,
                        onClick = { controller.updateSettings { it.copy(themeMode = value) } },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            ToggleSetting(
                title = "Dynamic color accents",
                subtitle = "Tint buttons and highlights from the current song artwork",
                checked = settings.dynamicColor,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(dynamicColor = checked) } },
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(modifier = Modifier.size(28.dp).clip(CircleShape).background(palette.primary))
                Box(modifier = Modifier.size(28.dp).clip(CircleShape).background(palette.secondary))
                Box(modifier = Modifier.size(28.dp).clip(CircleShape).background(palette.tertiary))
                Text(
                    text = if (settings.dynamicColor) "Accent follows your music" else "Default Yuma accent",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                )
            }
        }
    }
    item { SettingsSectionLabel("Layout & motion") }
    item {
        val settings = controller.state.settings
        SettingsCard {
            ToggleSetting(
                title = "Animations",
                subtitle = "Animated alerts, transitions and pager movement",
                checked = settings.animationsEnabled,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(animationsEnabled = checked) } },
            )
            ToggleSetting(
                title = "Grid library view",
                subtitle = "Show playlists as cover cards in your library",
                checked = settings.gridView,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(gridView = checked) } },
            )
            ToggleSetting(
                title = "Show lyrics",
                subtitle = "Load synced lyrics in the full player",
                checked = settings.showLyrics,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(showLyrics = checked) } },
            )
        }
    }
    item { SettingsSectionLabel("Library") }
    item {
        val palette = LocalYumaPalette.current
        SettingsCard {
            SettingsRow(
                icon = Icons.Rounded.BarChart,
                title = "Listening stats",
                subtitle = "Top artists, songs and listening time",
                onClick = { controller.openScreen(AppScreen.Stats) },
                trailing = {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textTertiary)
                },
            )
        }
    }
}

private fun LazyListScope.settingsPlayback(
    controller: AppController,
    advancedProviders: Boolean,
    onToggleAdvancedProviders: () -> Unit,
) {
    item { SettingsSectionLabel("Playback & audio") }
    item {
        val settings = controller.state.settings
        SettingsCard {
            SettingsSubTitle("Audio quality")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("LOW" to "Low", "HIGH" to "High", "HIGHEST" to "Highest", "AUTO" to "Auto").forEach { (value, label) ->
                    YumaChip(
                        label = label,
                        selected = settings.audioQuality == value,
                        onClick = { controller.updateSettings { it.copy(audioQuality = value) } },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            ToggleSetting(
                title = "Lossless streaming",
                subtitle = "Prefer FLAC streams from Monochrome / Qobuz when available",
                checked = settings.useLossless,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(useLossless = checked) } },
            )
            ToggleSetting(
                title = "Lossless first",
                subtitle = "Try lossless providers before falling back to YouTube Music",
                checked = settings.losslessFirst,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(losslessFirst = checked) } },
            )
            SettingsSubTitle("Lossless quality")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("CD" to "CD", "HI_RES" to "Hi-Res", "MAX" to "Max").forEach { (value, label) ->
                    YumaChip(
                        label = label,
                        selected = settings.flacQuality == value,
                        onClick = { controller.updateSettings { it.copy(flacQuality = value) } },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            SettingsSubTitle("YouTube Music stream client")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("WEB_REMIX" to "Web Remix", "ANDROID_VR" to "Android VR", "IOS" to "iOS", "TVHTML5" to "TV").forEach { (value, label) ->
                    YumaChip(
                        label = label,
                        selected = settings.streamClient == value,
                        onClick = { controller.updateSettings { it.copy(streamClient = value) } },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            ToggleSetting(
                title = "Hide explicit content",
                subtitle = "Filter explicit songs from home, search and sync",
                checked = settings.explicitFilter,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(explicitFilter = checked) } },
            )
            ToggleSetting(
                title = "Hide music videos",
                subtitle = "Prefer audio-only tracks over video uploads",
                checked = settings.videoFilter,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(videoFilter = checked) } },
            )
        }
    }
    item {
        val state = controller.state
        val settings = state.settings
        val palette = LocalYumaPalette.current
        SettingsCard {
            SettingsRow(
                icon = Icons.Rounded.Equalizer,
                title = "Equalizer",
                subtitle = if (settings.equalizer.enabled) {
                    "Enabled • ${settings.equalizer.bands.count { kotlin.math.abs(it) > 0.05f }} bands adjusted • ${settings.equalizer.presetId.replaceFirstChar { it.uppercase() }}"
                } else {
                    "10-band equalizer, bass boost, preamp and limiter"
                },
                onClick = { state.showSettingsEqualizer = true },
                trailing = {
                    if (settings.equalizer.enabled) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.success.copy(alpha = 0.14f))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text("On", style = MaterialTheme.typography.labelSmall, color = palette.success)
                        }
                    } else {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textTertiary)
                    }
                },
            )
        }
    }
    item {
        val settings = controller.state.settings
        val palette = LocalYumaPalette.current
        SettingsCard {
            SettingsRow(
                icon = Icons.Rounded.HighQuality,
                title = "Lossless providers",
                subtitle = "Monochrome, Qobuz, provider order and custom servers",
                onClick = onToggleAdvancedProviders,
                trailing = {
                    Icon(
                        if (advancedProviders) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = palette.textTertiary,
                    )
                },
            )
            if (advancedProviders) {
                Spacer(Modifier.height(10.dp))
                DividerLine()
                Spacer(Modifier.height(12.dp))
                ToggleSetting(
                    title = "Enable Monochrome",
                    subtitle = "Community lossless streaming servers",
                    checked = settings.monochromeEnabled,
                    onCheckedChange = { checked -> controller.updateSettings { it.copy(monochromeEnabled = checked) } },
                )
                SettingsTextField(
                    label = "Monochrome servers (comma separated)",
                    value = settings.monochromeServers,
                    onValueChange = { value -> controller.updateSettings { it.copy(monochromeServers = value) } },
                )
                ToggleSetting(
                    title = "Enable Qobuz",
                    subtitle = "Use your Qobuz account or token pool for FLAC",
                    checked = settings.qobuzEnabled,
                    onCheckedChange = { checked -> controller.updateSettings { it.copy(qobuzEnabled = checked) } },
                )
                SettingsTextField(
                    label = "Qobuz App ID",
                    value = settings.qobuzAppId,
                    onValueChange = { value -> controller.updateSettings { it.copy(qobuzAppId = value) } },
                )
                SettingsTextField(
                    label = "Qobuz App Secret",
                    value = settings.qobuzAppSecret,
                    onValueChange = { value -> controller.updateSettings { it.copy(qobuzAppSecret = value) } },
                    password = true,
                )
                SettingsTextField(
                    label = "Qobuz token pool",
                    value = settings.qobuzTokenPool,
                    onValueChange = { value -> controller.updateSettings { it.copy(qobuzTokenPool = value) } },
                    password = true,
                )
                SettingsTextField(
                    label = "Provider order",
                    value = settings.providerOrder,
                    onValueChange = { value -> controller.updateSettings { it.copy(providerOrder = value) } },
                )
            }
        }
    }
    item { SettingsSectionLabel("Storage & data") }
    item {
        val state = controller.state
        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StorageTile(
                    modifier = Modifier.weight(1f),
                    title = "App data",
                    value = controller.dataSizeLabel(),
                    subtitle = "Library, history, settings and cache metadata",
                )
                StorageTile(
                    modifier = Modifier.weight(1f),
                    title = "Artwork cache",
                    value = controller.cacheSizeLabel(),
                    subtitle = "Cached album and playlist artwork",
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(
                    text = "Clear cache",
                    icon = Icons.Rounded.Delete,
                    onClick = { controller.clearCache() },
                )
                SecondaryButton(
                    text = "Reset all data",
                    icon = Icons.Rounded.DeleteForever,
                    onClick = { state.showResetConfirm = true },
                )
            }
        }
    }
}

private fun LazyListScope.settingsSync(controller: AppController) {
    item { SettingsSectionLabel("Sync & backup") }
    item {
        val state = controller.state
        val settings = state.settings
        val palette = LocalYumaPalette.current
        SettingsCard {
            val statusColor = if (state.syncBusy) palette.tertiary else palette.textTertiary
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Sync, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.syncStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = if (settings.lastSyncAt > 0) {
                            "Last synced ${Fmt.relativeTime(settings.lastSyncAt)}"
                        } else {
                            "No sync yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                SecondaryButton(
                    text = if (state.syncBusy) "Syncing…" else "Sync now",
                    icon = Icons.Rounded.CloudSync,
                    enabled = !state.syncBusy,
                    onClick = { controller.syncNow() },
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "YouTube Music liked songs and playlists sync automatically with your account. Listening stats and equalizer settings sync through a shared folder, WebDAV, LAN, or your Android backup.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
            Spacer(Modifier.height(10.dp))
            ToggleSetting(
                title = "Automatic sync",
                subtitle = "Sync periodically while Yuma is running",
                checked = settings.syncEnabled,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(syncEnabled = checked) } },
            )
            ToggleSetting(
                title = "Auto-import Android backup",
                subtitle = "Watch your backup folder for Android backups and merge them automatically",
                checked = settings.autoImportAndroidBackup,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(autoImportAndroidBackup = checked) } },
            )
            SettingsPathField(
                label = "Android backup folder",
                value = settings.androidBackupFolder,
                onValueChange = { value -> controller.updateSettings { it.copy(androidBackupFolder = value) } },
            )
            Spacer(Modifier.height(6.dp))
            DividerLine()
            Spacer(Modifier.height(10.dp))
            SettingsSubTitle("Folder sync")
            SettingsPathField(
                label = "Sync folder",
                value = settings.syncFolder,
                onValueChange = { value -> controller.updateSettings { it.copy(syncFolder = value) } },
            )
            SettingsSubTitle("WebDAV")
            SettingsTextField(
                label = "WebDAV URL (https://host/path/)",
                value = settings.webDavUrl,
                onValueChange = { value -> controller.updateSettings { it.copy(webDavUrl = value) } },
            )
            SettingsTextField(
                label = "WebDAV username",
                value = settings.webDavUser,
                onValueChange = { value -> controller.updateSettings { it.copy(webDavUser = value) } },
            )
            SettingsTextField(
                label = "WebDAV password",
                value = settings.webDavPassword,
                onValueChange = { value -> controller.updateSettings { it.copy(webDavPassword = value) } },
                password = true,
            )
            SettingsSubTitle("LAN sync")
            ToggleSetting(
                title = "Enable LAN sync server",
                subtitle = "Share your library, stats and EQ with Yuma on the same network",
                checked = settings.lanSyncEnabled,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(lanSyncEnabled = checked) } },
            )
            SettingsTextField(
                label = "LAN peer URL (http://phone:47832)",
                value = settings.lanPeerUrl,
                onValueChange = { value -> controller.updateSettings { it.copy(lanPeerUrl = value) } },
            )
            SettingsNumberField(
                label = "LAN sync port",
                value = settings.lanSyncPort,
                onValueChange = { port ->
                    if (port in 1024..65535) controller.updateSettings { it.copy(lanSyncPort = port) }
                },
            )
            SettingsNumberField(
                label = "Sync interval (minutes)",
                value = settings.syncIntervalMinutes,
                onValueChange = { minutes ->
                    if (minutes in 1..1440) controller.updateSettings { it.copy(syncIntervalMinutes = minutes) }
                },
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(
                    text = "Import Android backup",
                    icon = Icons.Rounded.Restore,
                    onClick = { controller.pickAndImportBackup() },
                )
                if (state.syncStatus.isNotBlank() && state.syncStatus != "Idle") {
                    Text(
                        state.syncStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }
        }
    }
}

private fun LazyListScope.settingsNetwork(controller: AppController) {
    item { SettingsSectionLabel("Connection") }
    item {
        val settings = controller.state.settings
        SettingsCard {
            ToggleSetting(
                title = "Use proxy",
                subtitle = "Route requests through an HTTP or SOCKS proxy",
                checked = settings.useProxy,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(useProxy = checked) } },
            )
            SettingsTextField(
                label = "Proxy URL (http://host:port or socks5://host:port)",
                value = settings.customProxy,
                onValueChange = { value -> controller.updateSettings { it.copy(customProxy = value) } },
            )
        }
    }
    item {
        SettingsCard {
            SettingsRow(
                icon = Icons.Rounded.Language,
                title = "Streaming",
                subtitle = "YouTube Music, lossless providers and Spotify import use your network connection. LAN and WebDAV sync settings live under Sync & backup.",
            )
        }
    }
}

private fun LazyListScope.settingsAbout(controller: AppController) {
    item { SettingsSectionLabel("About YumaPlayer") }
    item {
        val palette = LocalYumaPalette.current
        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(palette.gradientPrimary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("YumaPlayer Desktop", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                    Text(
                        "Version 1.3.0 • Linux and Windows • GPL-3.0",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Text(
                        "Based on YumaPlayer by MuwMix. Modified work by proudcat8.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    text = "GitHub",
                    icon = Icons.Rounded.Public,
                    onClick = { openExternalUrl("https://github.com/proudcat8/YumaPlayerDesktop") },
                )
                SecondaryButton(
                    text = "Upstream",
                    icon = Icons.Rounded.Language,
                    onClick = { openExternalUrl("https://github.com/MuwMx/YumaPlayer") },
                )
                SecondaryButton(
                    text = "Telegram",
                    icon = Icons.Rounded.Public,
                    onClick = { openExternalUrl("https://t.me/yumaplayer") },
                )
                SecondaryButton(
                    text = "Donate",
                    icon = Icons.Rounded.VolunteerActivism,
                    onClick = { openExternalUrl("https://ko-fi.com/muwmix") },
                )
            }
        }
    }
    item {
        SettingsCard {
            SettingsRow(
                icon = Icons.Rounded.MusicNote,
                title = "Built with open source software",
                subtitle = "Compose Multiplatform, mpv, yt-dlp, Ktor/OkHttp, librespot and the shared YumaPlayer JVM modules.",
            )
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = LocalYumaPalette.current.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(palette.surface)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        content()
    }
}

@Composable
private fun SettingsSubTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = LocalYumaPalette.current.textSecondary,
        modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val palette = LocalYumaPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(palette.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = palette.primary, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
private fun ToggleSetting(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalYumaPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onPrimary,
                checkedTrackColor = palette.primary,
                uncheckedThumbColor = palette.textTertiary,
                uncheckedTrackColor = palette.surfaceHigher,
            ),
        )
    }
}

@Composable
private fun SettingsTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    password: Boolean = false,
) {
    val palette = LocalYumaPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            focusedContainerColor = palette.backgroundElevated,
            unfocusedContainerColor = palette.backgroundElevated,
            focusedBorderColor = palette.primary,
            unfocusedBorderColor = palette.divider,
            focusedLabelColor = palette.primary,
            unfocusedLabelColor = palette.textSecondary,
            cursorColor = palette.primary,
        ),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

@Composable
private fun SettingsNumberField(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    val palette = LocalYumaPalette.current
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val filtered = raw.filter { it.isDigit() }.take(6)
            text = filtered
            filtered.toIntOrNull()?.let(onValueChange)
        },
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            focusedContainerColor = palette.backgroundElevated,
            unfocusedContainerColor = palette.backgroundElevated,
            focusedBorderColor = palette.primary,
            unfocusedBorderColor = palette.divider,
            focusedLabelColor = palette.primary,
            unfocusedLabelColor = palette.textSecondary,
            cursorColor = palette.primary,
        ),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

@Composable
private fun SettingsPathField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    val palette = LocalYumaPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                SettingsTextField(label = label, value = value, onValueChange = onValueChange)
            }
            SecondaryButton(
                text = "Browse",
                icon = Icons.Rounded.Folder,
                onClick = {
                    val chooser = JFileChooser()
                    chooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                    chooser.dialogTitle = label
                    if (value.isNotBlank()) runCatching { chooser.currentDirectory = File(value) }
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                        val dir = chooser.selectedFile?.absolutePath
                        if (dir != null) onValueChange(dir)
                    }
                },
            )
        }
        if (value.isBlank()) {
            Text(
                "e.g. ~/Sync/Yuma or /mnt/shared/Yuma (folder must be accessible to both devices)",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textTertiary,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

@Composable
private fun StorageTile(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surfaceHigh)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Storage, contentDescription = null, tint = palette.tertiary, modifier = Modifier.size(17.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        }
        Text(value, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
    }
}
