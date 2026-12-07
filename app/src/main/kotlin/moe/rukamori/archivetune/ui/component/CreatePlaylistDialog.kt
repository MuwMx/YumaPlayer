/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.component

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.InnerTubeCookieKey
import moe.rukamori.archivetune.db.entities.PlaylistEntity
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyLibraryRepository
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.utils.rememberPreference
import timber.log.Timber
import java.time.LocalDateTime

private enum class PlaylistCreateTarget {
    LOCAL,
    SPOTIFY,
    YOUTUBE,
}

@EntryPoint
@InstallIn(SingletonComponent::class)
private interface CreatePlaylistSpotifyEntryPoint {
    fun spotifyLibraryRepository(): SpotifyLibraryRepository
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    initialTextFieldValue: String? = null,
    allowSyncing: Boolean = true,
) {
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    var selectedTarget by remember { mutableStateOf(PlaylistCreateTarget.LOCAL) }
    val context = LocalContext.current

    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")
    val isYouTubeSignedIn = innerTubeCookie.isNotEmpty()
    val isSpotifySignedIn = remember { Spotify.isAuthenticated() }

    TextFieldDialog(
        icon = { Icon(painter = painterResource(R.drawable.playlist_add), contentDescription = null) },
        title = { Text(text = stringResource(R.string.create_playlist)) },
        placeholder = { Text(text = stringResource(R.string.playlist_name)) },
        isInputValid = { it.trim().isNotEmpty() },
        initialTextFieldValue = TextFieldValue(initialTextFieldValue ?: ""),
        onDismiss = onDismiss,
        onDone = { playlistName ->
            coroutineScope.launch(Dispatchers.IO) {
                when (selectedTarget) {
                    PlaylistCreateTarget.LOCAL -> {
                        database.withTransaction {
                            insert(
                                PlaylistEntity(
                                    name = playlistName,
                                    browseId = null,
                                    bookmarkedAt = LocalDateTime.now(),
                                    isEditable = true,
                                ),
                            )
                        }
                    }
                    PlaylistCreateTarget.SPOTIFY -> {
                        if (!Spotify.isAuthenticated()) {
                            Timber.tag("SpotifySync").w("create_playlist outcome=skipped reason=not_authenticated")
                            return@launch
                        }
                        val result = Spotify.createPlaylist(playlistName)
                        if (result.isSuccess) {
                            Timber.tag("SpotifySync").i("create_playlist outcome=success")
                            runCatching {
                                EntryPointAccessors
                                    .fromApplication(
                                        context.applicationContext,
                                        CreatePlaylistSpotifyEntryPoint::class.java,
                                    ).spotifyLibraryRepository()
                                    .refreshPlaylists()
                            }
                        } else {
                            val err = result.exceptionOrNull()
                            Timber.tag("SpotifySync").w(
                                err,
                                "create_playlist outcome=failed error=%s",
                                err?.let { it::class.simpleName },
                            )
                        }
                    }
                    PlaylistCreateTarget.YOUTUBE -> {
                        if (!isYouTubeSignedIn) return@launch
                        val browseId = YouTube.createPlaylist(playlistName).getOrNull()
                        database.withTransaction {
                            insert(
                                PlaylistEntity(
                                    name = playlistName,
                                    browseId = browseId,
                                    bookmarkedAt = LocalDateTime.now(),
                                    isEditable = true,
                                ),
                            )
                        }
                    }
                }
            }
        },
        extraContent = {
            if (allowSyncing) {
                val yumaColors = LocalYumaColors.current
                val notLoggedInMessage = stringResource(R.string.not_logged_in_sign_in_settings)
                val targets =
                    listOf(
                        Triple(PlaylistCreateTarget.LOCAL, R.string.playlist_target_local, true),
                        Triple(PlaylistCreateTarget.SPOTIFY, R.string.playlist_target_spotify, isSpotifySignedIn),
                        Triple(PlaylistCreateTarget.YOUTUBE, R.string.playlist_target_youtube, isYouTubeSignedIn),
                    )
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    targets.forEach { (target, labelRes, enabled) ->
                        val isSelected = selectedTarget == target
                        val shape = RoundedCornerShape(16.dp)
                        val backgroundColor =
                            if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            }
                        val borderColor =
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                yumaColors.glassBorder
                            }
                        val contentColor =
                            if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .yumaClickable {
                                        if (enabled) {
                                            selectedTarget = target
                                        } else {
                                            Toast.makeText(context, notLoggedInMessage, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .yumaGlassCard(
                                        shape = shape,
                                        backgroundColor = backgroundColor,
                                        borderColor = borderColor,
                                        strokeWidth = SettingsDimensions.GlassBorderThickness,
                                    )
                                    .clip(shape)
                                    .alpha(if (enabled) 1f else 0.45f)
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (!enabled) {
                                    Icon(
                                        painter = painterResource(R.drawable.lock),
                                        contentDescription = null,
                                        tint = contentColor,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(labelRes),
                                    style =
                                        MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
    )
}
