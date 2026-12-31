/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.theme.LocalAnimationsEnabled
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.desktop.theme.PoppinsFamily

@Composable
fun LoginScreen(controller: AppController) {
    val palette = LocalYumaPalette.current
    val animations = LocalAnimationsEnabled.current
    val state = controller.state

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        // Backdrop glow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        listOf(palette.tertiary.copy(alpha = 0.16f), Color.Transparent),
                        radius = 1100f,
                    ),
                ),
        )
        Row(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Branding panel
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(32.dp))
                    .background(palette.gradientHero)
                    .border(1.dp, palette.glassBorder, RoundedCornerShape(32.dp))
                    .padding(40.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(palette.gradientPrimary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Column {
                        Text(
                            text = "YumaPlayer",
                            style = MaterialTheme.typography.headlineSmall,
                            fontFamily = PoppinsFamily,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                        Text("Your music, everywhere", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
                Spacer(Modifier.height(44.dp))
                Text(
                    text = "Sign in once.\nTake your library anywhere.",
                    style = MaterialTheme.typography.displaySmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Connect your YouTube Music account to sync your liked songs, playlists and listening stats automatically between Yuma on your phone and desktop.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.textSecondary,
                    modifier = Modifier.widthIn(max = 480.dp),
                )
                Spacer(Modifier.height(32.dp))
                LoginFeature(Icons.Rounded.Sync, "Automatic library sync", "Liked songs and playlists update the moment you sign in.")
                LoginFeature(Icons.Rounded.QueueMusic, "Playlists that follow you", "Local and YouTube Music playlists stay merged and in step.")
                LoginFeature(Icons.Rounded.Favorite, "Stats and equalizer", "Backups, folder, WebDAV and LAN sync keep your listening history and EQ in sync.")
                Spacer(Modifier.height(36.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface.copy(alpha = 0.55f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.success, modifier = Modifier.size(17.dp))
                    Text(
                        "Your password never touches Yuma. Sign-in happens in a secure browser window and only the session cookies reach the app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }

            // Login card
            Column(
                modifier = Modifier
                    .width(440.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.glassBorder, RoundedCornerShape(32.dp))
                    .padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(palette.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Login, contentDescription = null, tint = palette.primary, modifier = Modifier.size(30.dp))
                }
                Text("Login", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                Text(
                    "Sign in with your Google account to unlock YouTube Music sync in YumaPlayer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )

                Spacer(Modifier.height(2.dp))

                PrimaryButton(
                    text = if (state.loginBusy) "Signing in…" else "Continue with YouTube Music",
                    icon = Icons.Rounded.Login,
                    loading = state.loginBusy,
                    enabled = !state.loginBusy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { controller.startYouTubeWebLogin() },
                )
                SecondaryButton(
                    text = "Paste cookies manually",
                    icon = Icons.Rounded.ContentPaste,
                    enabled = !state.loginBusy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { state.showPasteCookie = true },
                )

                AnimatedVisibility(
                    visible = !state.loginError.isNullOrBlank(),
                    enter = if (animations) fadeIn() else EnterTransition.None,
                    exit = if (animations) fadeOut() else ExitTransition.None,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.error.copy(alpha = 0.12f))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.error, modifier = Modifier.size(18.dp))
                        Text(
                            text = state.loginError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.error,
                        )
                    }
                }

                if (state.loginBusy) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Finishing sign-in and fetching your library…", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.surfaceHigh).padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Automatic account sync", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                        Text(
                            "After sign-in, Yuma syncs your liked songs and playlists from YouTube Music right away and keeps them up to date.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))
                GhostButton(
                    text = "Continue without an account",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { controller.dismissLogin() },
                )
                Text(
                    text = "Guest mode still lets you search, import Spotify playlists and use local sync. You can sign in later from Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun LoginFeature(icon: ImageVector, title: String, subtitle: String) {
    val palette = LocalYumaPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surface.copy(alpha = 0.75f))
                .border(1.dp, palette.divider, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = palette.primary, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
    }
}
