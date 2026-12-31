/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.theme.LocalAnimationsEnabled
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.desktop.theme.PoppinsFamily
import re.muwmix.yuma.desktop.theme.YumaPalette
import java.awt.Desktop
import java.net.URI

private data class OnboardingPage(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
)

private val pages = listOf(
    OnboardingPage(
        title = "Welcome to Yuma",
        subtitle = "Set up playback, appearance and sync before you start listening.",
        icon = Icons.Rounded.Headphones,
    ),
    OnboardingPage(
        title = "Review permissions",
        subtitle = "Yuma runs with your normal desktop account. No extra prompts are needed.",
        icon = Icons.Rounded.Shield,
    ),
    OnboardingPage(
        title = "Make it yours",
        subtitle = "Choose your theme, artwork accents and playback quality.",
        icon = Icons.Rounded.ColorLens,
    ),
    OnboardingPage(
        title = "Stay connected",
        subtitle = "Follow development, report issues, or support Yuma.",
        icon = Icons.Rounded.Star,
    ),
)

@Composable
fun OnboardingScreen(controller: AppController) {
    val palette = LocalYumaPalette.current
    val animations = LocalAnimationsEnabled.current
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val page = pages[pagerState.currentPage]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        // Ambient backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                        radius = 900f,
                    ),
                ),
        )
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top brand strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.gradientPrimary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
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
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Version 1.3.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                pageSpacing = 24.dp,
            ) { index ->
                val current = pages[index]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 32.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Spacer(Modifier.height(6.dp))
                    // Expressive hero icon stack
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(150.dp)
                                .clip(CircleShape)
                                .background(palette.primary.copy(alpha = 0.10f)),
                        )
                        Box(
                            modifier = Modifier
                                .size(108.dp)
                                .clip(RoundedCornerShape(34.dp))
                                .background(palette.gradientPrimary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = current.icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(48.dp),
                            )
                        }
                    }
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = current.subtitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 520.dp),
                    )
                    when (index) {
                        0 -> WelcomeContent(controller)
                        1 -> PermissionsContent(palette)
                        2 -> CustomizationContent(controller, palette)
                        3 -> CommunityContent(palette)
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            // Glass bottom navigation
            Row(
                modifier = Modifier
                    .padding(horizontal = 28.dp, vertical = 20.dp)
                    .widthIn(max = 860.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(palette.surface.copy(alpha = 0.86f))
                    .border(1.dp, palette.glassBorder, RoundedCornerShape(28.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (pagerState.currentPage > 0) {
                    GhostButton(
                        text = "Back",
                        onClick = {
                            scope.launch {
                                val target = pagerState.currentPage - 1
                                if (animations) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target)
                            }
                        },
                    )
                } else {
                    GhostButton(
                        text = "Restore from backup",
                        icon = Icons.Rounded.Restore,
                        onClick = { controller.pickAndImportBackup() },
                    )
                }
                Spacer(Modifier.weight(1f))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    pages.indices.forEach { i ->
                        val selected = i == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .size(width = if (selected) 22.dp else 8.dp, height = 8.dp)
                                .clip(CircleShape)
                                .background(if (selected) palette.primary else palette.surfaceHigher)
                                .clickable {
                                    scope.launch {
                                        if (animations) pagerState.animateScrollToPage(i) else pagerState.scrollToPage(i)
                                    }
                                },
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                PrimaryButton(
                    text = when (pagerState.currentPage) {
                        0 -> "Let's go!"
                        3 -> "Start listening"
                        else -> "Next"
                    },
                    icon = if (pagerState.currentPage == 3) Icons.Rounded.Check else null,
                    onClick = {
                        if (pagerState.currentPage < pages.lastIndex) {
                            scope.launch {
                                val target = pagerState.currentPage + 1
                                if (animations) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target)
                            }
                        } else {
                            controller.completeOnboarding()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun WelcomeContent(controller: AppController) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.HighQuality,
                title = "Lossless-first playback",
                text = "YouTube Music, FLAC and Hi-Res sources with automatic fallback.",
            )
            FeatureCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.CloudDownload,
                title = "Sync everywhere",
                text = "Playlists, listening stats and equalizer follow your account.",
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surface.copy(alpha = 0.75f))
                .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                .clickable { controller.pickAndImportBackup() }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.Restore, contentDescription = null, tint = palette.tertiary)
            Column(modifier = Modifier.weight(1f)) {
                Text("Already using Yuma on Android?", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                Text(
                    "Restore your settings, likes, playlists and history from a backup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textTertiary)
        }
    }
}

@Composable
private fun FeatureCard(modifier: Modifier, icon: ImageVector, title: String, text: String) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface.copy(alpha = 0.8f))
            .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = palette.primary, modifier = Modifier.size(20.dp))
        }
        Text(title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, fontWeight = FontWeight.Bold)
        Text(text, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    }
}

@Composable
private fun PermissionsContent(palette: YumaPalette) {
    data class AccessItem(val icon: ImageVector, val title: String, val desc: String, val status: String)

    val items = listOf(
        AccessItem(
            Icons.Rounded.Wifi,
            "Network access",
            "Stream music, load artwork, lyrics and check online app content.",
            "Allowed",
        ),
        AccessItem(
            Icons.Rounded.Notifications,
            "Desktop notifications",
            "Show what's playing and playback controls from the desktop.",
            "Ready",
        ),
        AccessItem(
            Icons.Rounded.Headphones,
            "Audio playback",
            "Use system audio with mpv, including equalizer and lossless decoding.",
            "Ready",
        ),
        AccessItem(
            Icons.Rounded.Lock,
            "Local storage",
            "Keep your library, history, cache and backups in your user folder.",
            "Allowed",
        ),
    )
    Column(
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface.copy(alpha = 0.82f))
                    .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(palette.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(item.icon, contentDescription = null, tint = palette.primary, modifier = Modifier.size(21.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                    Text(item.desc, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.success.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.success, modifier = Modifier.size(14.dp))
                    Text(item.status, style = MaterialTheme.typography.labelSmall, color = palette.success)
                }
            }
        }
        Text(
            text = "Desktop editions handle permissions through your operating system — no extra prompts are needed.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun CustomizationContent(controller: AppController, palette: YumaPalette) {
    val settings = controller.state.settings
    Column(
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OnboardingCard(title = "Appearance") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("dark" to "Dark", "light" to "Light", "system" to "System").forEach { (value, label) ->
                    YumaChip(
                        label = label,
                        selected = settings.themeMode == value,
                        onClick = {
                            controller.updateSettings { it.copy(themeMode = value) }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            ToggleRow(
                title = "Dynamic color accents",
                subtitle = "Match buttons and highlights to the current song artwork",
                checked = settings.dynamicColor,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(dynamicColor = checked) } },
            )
        }
        OnboardingCard(title = "Playback") {
            ToggleRow(
                title = "Lossless streaming",
                subtitle = "Prefer FLAC / Hi-Res sources when available",
                checked = settings.useLossless,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(useLossless = checked) } },
            )
            ToggleRow(
                title = "Lossless first",
                subtitle = "Try lossless providers before YouTube Music",
                checked = settings.losslessFirst,
                onCheckedChange = { checked -> controller.updateSettings { it.copy(losslessFirst = checked) } },
            )
            Text(
                text = "Audio quality",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("LOW" to "Low", "HIGH" to "High", "HIGHEST" to "Highest").forEach { (value, label) ->
                    YumaChip(
                        label = label,
                        selected = settings.audioQuality == value,
                        onClick = { controller.updateSettings { it.copy(audioQuality = value) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Text(
            text = "You can change all of this later in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary,
        )
    }
}

@Composable
private fun OnboardingCard(title: String, content: @Composable () -> Unit) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.surface.copy(alpha = 0.84f))
            .border(1.dp, palette.divider, RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        content()
    }
}

@Composable
fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalYumaPalette.current
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 7.dp),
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
private fun CommunityContent(palette: YumaPalette) {
    data class LinkItem(val icon: ImageVector, val title: String, val desc: String, val url: String, val accent: Color)

    val links = listOf(
        LinkItem(
            Icons.Rounded.Star,
            "Star on GitHub",
            "Star the repository and follow releases.",
            "https://github.com/proudcat8/YumaPlayerDesktop",
            palette.tertiary,
        ),
        LinkItem(
            Icons.Rounded.Public,
            "Join Telegram",
            "Chat with the community and get updates.",
            "https://t.me/yumaplayer",
            palette.accent,
        ),
        LinkItem(
            Icons.Rounded.VolunteerActivism,
            "Donate",
            "Support ongoing development.",
            "https://ko-fi.com/muwmix",
            palette.primary,
        ),
    )
    Column(
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        links.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface.copy(alpha = 0.84f))
                    .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                    .clickable { openExternalUrl(item.url) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(item.accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(item.icon, contentDescription = null, tint = item.accent, modifier = Modifier.size(22.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                    Text(item.desc, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textTertiary)
            }
        }
    }
}

fun openExternalUrl(url: String) {
    runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI(url))
        }
    }
}
