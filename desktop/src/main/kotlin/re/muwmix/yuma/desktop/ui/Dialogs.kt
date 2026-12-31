/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.desktop.util.Fmt

@Composable
fun YumaDialogs(controller: AppController) {
    val state = controller.state

    if (state.showPasteCookie) {
        PasteCookieDialog(controller)
    }
    state.showAddToPlaylist?.let { song ->
        AddToPlaylistDialog(controller, song)
    }
    if (state.showCreatePlaylist) {
        CreatePlaylistDialog(controller)
    }
    state.renamePlaylist?.let { playlist ->
        RenamePlaylistDialog(controller, playlist)
    }
    if (state.showSpotifyImport) {
        SpotifyDialog(controller)
    }
    if (state.showResetConfirm) {
        ResetConfirmDialog(controller)
    }
    if (state.showSettingsEqualizer) {
        YumaDialog(
            onDismiss = { state.showSettingsEqualizer = false },
            title = "Equalizer",
            maxWidth = 820.dp,
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(520.dp)) {
                EqualizerPanel(controller, modifier = Modifier.fillMaxSize())
            }
        }
    }
    if (state.showSleepTimer) {
        SleepTimerDialog(controller)
    }
}

@Composable
private fun DialogTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
) {
    val palette = LocalYumaPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = palette.textTertiary) },
        singleLine = singleLine,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            focusedBorderColor = palette.primary,
            unfocusedBorderColor = palette.divider,
            cursorColor = palette.primary,
            focusedContainerColor = palette.surfaceHigh,
            unfocusedContainerColor = palette.surfaceHigh,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun DialogError(message: String?) {
    if (message.isNullOrBlank()) return
    val palette = LocalYumaPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.error.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Warning, contentDescription = null, tint = palette.error, modifier = Modifier.size(17.dp))
        Text(message, style = MaterialTheme.typography.bodySmall, color = palette.error)
    }
}

// ── YouTube cookie paste ────────────────────────────────────────────────

@Composable
private fun PasteCookieDialog(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    var cookie by remember { mutableStateOf("") }
    var visitorData by remember { mutableStateOf("") }
    var dataSyncId by remember { mutableStateOf("") }

    YumaDialog(
        onDismiss = {
            if (!state.loginBusy) {
                state.showPasteCookie = false
                state.loginError = null
            }
        },
        title = "Paste cookies",
        maxWidth = 560.dp,
        buttons = {
            GhostButton(
                text = "Cancel",
                enabled = !state.loginBusy,
                onClick = {
                    state.showPasteCookie = false
                    state.loginError = null
                },
            )
            Spacer(Modifier.width(8.dp))
            PrimaryButton(
                text = if (state.loginBusy) "Signing in…" else "Sign in",
                icon = Icons.Rounded.ContentPaste,
                loading = state.loginBusy,
                enabled = !state.loginBusy && cookie.isNotBlank(),
                onClick = {
                    controller.loginWithCookies(
                        cookie = cookie,
                        visitorData = visitorData.trim().ifBlank { null },
                        dataSyncId = dataSyncId.trim().ifBlank { null },
                    )
                },
            )
        },
    ) {
        Text(
            "Sign in at music.youtube.com in any browser, then copy a request's Cookie header (or use a cookie exporter extension) and paste it below. Yuma only stores the cookies locally on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
        )
        DialogTextField(
            value = cookie,
            onValueChange = { cookie = it },
            placeholder = "SAPISID=...; __Secure-3PAPISID=...; SID=...",
            modifier = Modifier.heightIn(min = 96.dp),
            singleLine = false,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DialogTextField(
                value = visitorData,
                onValueChange = { visitorData = it },
                placeholder = "VISITOR_DATA (optional)",
                modifier = Modifier.weight(1f),
            )
            DialogTextField(
                value = dataSyncId,
                onValueChange = { dataSyncId = it },
                placeholder = "DATASYNC_ID (optional)",
                modifier = Modifier.weight(1f),
            )
        }
        DialogError(state.loginError)
    }
}

// ── Playlists ───────────────────────────────────────────────────────────

@Composable
private fun AddToPlaylistDialog(controller: AppController, song: re.muwmix.yuma.innertube.models.SongItem) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val playlists = remember(state.library.playlists) {
        state.library.playlists.sortedWith(compareByDescending<re.muwmix.yuma.desktop.data.LocalPlaylist> { !it.remote }.thenByDescending { it.updatedAt })
    }

    YumaDialog(
        onDismiss = { state.showAddToPlaylist = null },
        title = "Add to playlist",
        maxWidth = 540.dp,
        buttons = {
            GhostButton(text = "Cancel", onClick = { state.showAddToPlaylist = null })
            Spacer(Modifier.width(8.dp))
            SecondaryButton(
                text = "New playlist",
                icon = Icons.Rounded.Add,
                onClick = {
                    state.createPlaylistSong = song
                    state.showAddToPlaylist = null
                    state.showCreatePlaylist = true
                },
            )
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surfaceHigh)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Artwork(url = song.thumbnail, size = 44.dp, shape = RoundedCornerShape(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song.artists.joinToString(", ") { it.name }.ifBlank { "Unknown artist" },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (playlists.isEmpty()) {
            Text(
                "You don't have any playlists yet. Create one to start collecting songs.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    val alreadyAdded = playlist.songs.any { it.id == song.id }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                controller.addToPlaylist(playlist.id, song)
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        Artwork(url = playlist.thumbnail, size = 44.dp, shape = RoundedCornerShape(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                playlist.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                buildString {
                                    append("${playlist.songs.size} songs")
                                    if (playlist.remote) append(" • YouTube Music")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                        if (alreadyAdded) {
                            Text(
                                "Added",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.success,
                            )
                        } else {
                            Icon(Icons.Rounded.Add, contentDescription = "Add", tint = palette.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatePlaylistDialog(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val seedSong = state.createPlaylistSong
    var title by remember { mutableStateOf("") }

    YumaDialog(
        onDismiss = {
            state.showCreatePlaylist = false
            state.createPlaylistSong = null
        },
        title = "New playlist",
        maxWidth = 460.dp,
        buttons = {
            GhostButton(
                text = "Cancel",
                onClick = {
                    state.showCreatePlaylist = false
                    state.createPlaylistSong = null
                },
            )
            Spacer(Modifier.width(8.dp))
            PrimaryButton(
                text = "Create",
                icon = Icons.Rounded.Add,
                enabled = title.isNotBlank(),
                onClick = {
                    val clean = title.trim()
                    val song = seedSong
                    state.createPlaylistSong = null
                    if (song != null) {
                        controller.createPlaylist(clean, listOf(song)) {
                            state.showAddToPlaylist = null
                        }
                    } else {
                        controller.createPlaylist(clean)
                    }
                },
            )
        },
    ) {
        DialogTextField(
            value = title,
            onValueChange = { title = it.take(120) },
            placeholder = "Playlist name",
        )
        if (seedSong != null) {
            Text(
                "Adds \"${seedSong.title}\" to the new playlist.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
        Text(
            if (state.isLoggedIn) "The playlist will also be created in your YouTube Music account."
            else "The playlist will be saved locally on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
        )
    }
}

@Composable
private fun RenamePlaylistDialog(controller: AppController, playlist: re.muwmix.yuma.desktop.data.LocalPlaylist) {
    val state = controller.state
    var title by remember(playlist.id) { mutableStateOf(playlist.title) }

    YumaDialog(
        onDismiss = { state.renamePlaylist = null },
        title = "Rename playlist",
        maxWidth = 460.dp,
        buttons = {
            GhostButton(text = "Cancel", onClick = { state.renamePlaylist = null })
            Spacer(Modifier.width(8.dp))
            PrimaryButton(
                text = "Save",
                enabled = title.isNotBlank() && title.trim() != playlist.title,
                onClick = { controller.renamePlaylist(playlist.id, title) },
            )
        },
    ) {
        DialogTextField(
            value = title,
            onValueChange = { title = it.take(120) },
            placeholder = "Playlist name",
        )
        if (playlist.youtubeId != null && state.isLoggedIn) {
            Text(
                "This also renames the playlist on YouTube Music.",
                style = MaterialTheme.typography.bodySmall,
                color = paletteTextSecondary(),
            )
        }
    }
}

@Composable
private fun paletteTextSecondary() = LocalYumaPalette.current.textSecondary

// ── Spotify ─────────────────────────────────────────────────────────────

@Composable
private fun SpotifyDialog(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val connected = state.spotify.connected

    if (connected) {
        SpotifyImportDialog(controller)
        return
    }

    val codeLength = state.spotifyCodePrompt
    var email by remember(state.spotifyLoginEmail) { mutableStateOf(state.spotifyLoginEmail) }
    var code by remember(codeLength) { mutableStateOf("") }

    if (codeLength != null) {
        YumaDialog(
            onDismiss = { controller.cancelSpotifyCodePrompt() },
            title = "Spotify verification code",
            maxWidth = 440.dp,
            buttons = {
                GhostButton(text = "Cancel", onClick = { controller.cancelSpotifyCodePrompt() })
                Spacer(Modifier.width(8.dp))
                PrimaryButton(
                    text = "Verify",
                    enabled = code.length == codeLength,
                    onClick = { controller.submitSpotifyCode(code) },
                )
            },
        ) {
            Text(
                "Spotify sent a $codeLength-digit code to ${state.spotifyLoginEmail}. Enter it below to finish connecting.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
            DialogTextField(
                value = code,
                onValueChange = { raw -> code = raw.filter { it.isDigit() }.take(codeLength) },
                placeholder = "•".repeat(codeLength),
            )
            DialogError(state.spotifyLoginError)
        }
        return
    }

    YumaDialog(
        onDismiss = { if (!state.spotifyLoginBusy) controller.closeSpotifyDialog() },
        title = if (state.spotifyLoginBusy) "Connecting to Spotify…" else "Connect Spotify",
        maxWidth = 480.dp,
        buttons = {
            GhostButton(
                text = "Cancel",
                onClick = { controller.closeSpotifyDialog() },
            )
            Spacer(Modifier.width(8.dp))
            PrimaryButton(
                text = if (state.spotifyLoginBusy) "Sending code…" else "Send code",
                loading = state.spotifyLoginBusy,
                enabled = !state.spotifyLoginBusy && email.contains("@"),
                onClick = { controller.startSpotifyLogin(email) },
            )
        },
    ) {
        Text(
            "Enter the email address linked to your Spotify account. Spotify will email a one-time code — no password is ever shared with Yuma.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        DialogTextField(
            value = email,
            onValueChange = { email = it },
            placeholder = "you@example.com",
        )
        if (state.spotifyLoginBusy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.primary)
                Text(
                    "Requesting a login code from Spotify…",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }
        DialogError(state.spotifyLoginError)
        Text(
            "Playlists imported from Spotify are matched to YouTube Music so you can stream them with full playback features.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
    }
}

@Composable
private fun SpotifyImportDialog(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val playlists = state.spotifyPlaylists

    YumaDialog(
        onDismiss = { controller.closeSpotifyDialog() },
        title = "Import from Spotify",
        maxWidth = 720.dp,
        buttons = {
            GhostButton(
                text = "Disconnect Spotify",
                icon = Icons.Rounded.Delete,
                tint = palette.error,
                onClick = { controller.logoutSpotify() },
            )
            Spacer(Modifier.width(12.dp))
            GhostButton(
                text = "Refresh",
                icon = Icons.Rounded.Refresh,
                enabled = !state.spotifyPlaylistsLoading && !state.spotifyImportBusy,
                onClick = { controller.loadSpotifyPlaylists() },
            )
            Spacer(Modifier.width(6.dp))
            SecondaryButton(text = "Done", onClick = { controller.closeSpotifyDialog() })
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(state.spotify.avatarUrl, state.spotify.displayName.ifBlank { state.spotify.username }, size = 42.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    state.spotify.displayName.ifBlank { state.spotify.username.ifBlank { "Spotify account" } },
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    listOfNotNull(
                        "@${state.spotify.username}".takeIf { state.spotify.username.isNotBlank() },
                        "Connected",
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.success,
                )
            }
        }

        if (state.spotifyImportProgress != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.primary.copy(alpha = 0.10f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.primary)
                Text(
                    state.spotifyImportProgress.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        DialogError(state.spotifyLoginError)

        when {
            state.spotifyPlaylistsLoading && playlists.isEmpty() -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Loading your Spotify playlists…", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                }
            }
            playlists.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = palette.textTertiary, modifier = Modifier.size(34.dp))
                    Text("No Spotify playlists found", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Create a playlist in Spotify or refresh to try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        val songCount = playlist.tracks?.total ?: 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.surfaceHigh.copy(alpha = 0.6f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Artwork(url = playlist.images.firstOrNull()?.url, size = 50.dp, shape = RoundedCornerShape(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    playlist.name.ifBlank { "Untitled playlist" },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    buildString {
                                        append("${playlist.owner?.displayName ?: "Spotify"}")
                                        if (songCount > 0) append(" • $songCount songs")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            PrimaryButton(
                                text = "Import",
                                enabled = !state.spotifyImportBusy,
                                loading = state.spotifyImportBusy && state.spotifyImportProgress?.contains(playlist.name, ignoreCase = true) == true,
                                onClick = { controller.importSpotifyPlaylist(playlist) },
                            )
                        }
                    }
                }
            }
        }
        Text(
            "Matched songs are saved as a local Yuma playlist and synced to your other devices.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
    }
}

// ── Reset confirm ───────────────────────────────────────────────────────

@Composable
private fun ResetConfirmDialog(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    YumaDialog(
        onDismiss = { state.showResetConfirm = false },
        title = "Reset all data?",
        maxWidth = 480.dp,
        buttons = {
            GhostButton(text = "Cancel", onClick = { state.showResetConfirm = false })
            Spacer(Modifier.width(8.dp))
            PrimaryButton(
                text = "Reset everything",
                icon = Icons.Rounded.Delete,
                onClick = { controller.resetAllData() },
            )
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.error.copy(alpha = 0.12f))
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = palette.error, modifier = Modifier.size(19.dp))
            Text(
                "This deletes your Yuma accounts, settings, equalizer, library, playlists, listening history, Spotify session and cached artwork on this device. It cannot be undone.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.error,
            )
        }
        Text(
            "Playlists already saved on YouTube Music remain in your YouTube account.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
        )
    }
}

// ── Sleep timer ─────────────────────────────────────────────────────────

@Composable
private fun SleepTimerDialog(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val presets = listOf(5, 10, 15, 30, 45, 60)

    YumaDialog(
        onDismiss = { state.showSleepTimer = false },
        title = "Sleep timer",
        maxWidth = 480.dp,
        buttons = {
            if (state.sleepRemainingSec > 0) {
                GhostButton(
                    text = "Cancel timer",
                    tint = palette.error,
                    onClick = {
                        controller.cancelSleepTimer()
                        state.showSleepTimer = false
                    },
                )
                Spacer(Modifier.width(8.dp))
            }
            SecondaryButton(text = "Close", onClick = { state.showSleepTimer = false })
        },
    ) {
        if (state.sleepRemainingSec > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = palette.primary, modifier = Modifier.size(20.dp))
                Column {
                    Text(
                        "Pausing in ${Fmt.duration(state.sleepRemainingSec)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Playback pauses automatically when the timer ends.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
        }
        Text(
            "Stop playback after",
            style = MaterialTheme.typography.labelLarge,
            color = palette.textSecondary,
        )
        presets.chunked(3).forEach { rowPresets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowPresets.forEach { minutes ->
                    YumaChip(
                        label = "$minutes min",
                        selected = state.sleepRemainingSec in 1..(minutes * 60) && state.sleepRemainingSec > (minutes - 1) * 60,
                        onClick = {
                            controller.startSleepTimer(minutes)
                            state.showSleepTimer = false
                            controller.snackbar("Sleep timer set for $minutes minutes")
                        },
                    )
                }
            }
        }
        Text(
            "Perfect for drifting off — the timer keeps running if you close the full player.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
    }
}

// ── Snackbar ────────────────────────────────────────────────────────────

@Composable
fun YumaSnackbarHost(controller: AppController) {
    val state = controller.state
    val palette = LocalYumaPalette.current
    val animations = re.muwmix.yuma.desktop.theme.LocalAnimationsEnabled.current
    val message = state.snackbar

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = message != null,
            enter = if (animations) fadeIn() + slideInVertically { it / 2 } else EnterTransition.None,
            exit = if (animations) fadeOut() + slideOutVertically { it / 2 } else ExitTransition.None,
        ) {
            val text = message.orEmpty()
            Surface(
                modifier = Modifier.padding(bottom = if (state.showFullPlayer) 112.dp else 108.dp),
                shape = RoundedCornerShape(16.dp),
                color = palette.surfaceHigher,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.glassBorder),
            ) {
                Row(
                    modifier = Modifier.padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier.size(8.dp).clip(CircleShape).background(palette.primary),
                    )
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    IconButton(onClick = { controller.dismissSnackbar() }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
