/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.component

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

internal enum class PlaylistCreateTarget {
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
    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.setDimAmount(0f)
        }

        YumaPopupSheet(
            visible = true,
            onDismiss = onDismiss,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            CreatePlaylistSheetContent(
                initialName = initialTextFieldValue.orEmpty(),
                allowSyncing = allowSyncing,
                onCancel = onDismiss,
                onCreated = { _, _ -> onDismiss() },
            )
        }
    }
}

@Composable
internal fun CreatePlaylistSheetContent(
    initialName: String = "",
    allowSyncing: Boolean = true,
    defaultTarget: PlaylistCreateTarget = PlaylistCreateTarget.LOCAL,
    showHeaderBack: Boolean = false,
    onBack: () -> Unit = {},
    onCancel: () -> Unit,
    onCreated: (target: PlaylistCreateTarget, createdPlaylistId: String?) -> Unit,
) {
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val yumaColors = LocalYumaColors.current

    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")
    val isYouTubeSignedIn = innerTubeCookie.isNotEmpty()
    val isSpotifySignedIn = remember { Spotify.isAuthenticated() }

    var selectedTarget by remember {
        mutableStateOf(
            when (defaultTarget) {
                PlaylistCreateTarget.SPOTIFY -> if (isSpotifySignedIn) PlaylistCreateTarget.SPOTIFY else PlaylistCreateTarget.LOCAL
                PlaylistCreateTarget.YOUTUBE -> if (isYouTubeSignedIn) PlaylistCreateTarget.YOUTUBE else PlaylistCreateTarget.LOCAL
                PlaylistCreateTarget.LOCAL -> PlaylistCreateTarget.LOCAL
            },
        )
    }
    var textFieldValue by remember { mutableStateOf(TextFieldValue(initialName)) }
    var isCreating by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val trimmedName = textFieldValue.text.trim()
    val isValid = trimmedName.isNotEmpty() && !isCreating

    fun submitCreate() {
        val nameToCreate = textFieldValue.text.trim()
        if (nameToCreate.isEmpty() || isCreating) return
        isCreating = true
        coroutineScope.launch(Dispatchers.IO) {
            var createdId: String? = null
            when (selectedTarget) {
                PlaylistCreateTarget.LOCAL -> {
                    val entity =
                        PlaylistEntity(
                            name = nameToCreate,
                            browseId = null,
                            bookmarkedAt = LocalDateTime.now(),
                            isEditable = true,
                        )
                    database.withTransaction {
                        insert(entity)
                    }
                    createdId = entity.id
                }
                PlaylistCreateTarget.SPOTIFY -> {
                    if (!Spotify.isAuthenticated()) {
                        Timber.tag("SpotifySync").w("create_playlist outcome=skipped reason=not_authenticated")
                    } else {
                        val result = Spotify.createPlaylist(nameToCreate)
                        if (result.isSuccess) {
                            createdId = result.getOrNull()?.id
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
                }
                PlaylistCreateTarget.YOUTUBE -> {
                    if (isYouTubeSignedIn) {
                        val browseId = YouTube.createPlaylist(nameToCreate).getOrNull()
                        val entity =
                            PlaylistEntity(
                                name = nameToCreate,
                                browseId = browseId,
                                bookmarkedAt = LocalDateTime.now(),
                                isEditable = true,
                            )
                        database.withTransaction {
                            insert(entity)
                        }
                        createdId = entity.id
                    }
                }
            }
            withContext(Dispatchers.Main) {
                isCreating = false
                onCreated(selectedTarget, createdId)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showHeaderBack) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.graphicsLayer(scaleX = -1f),
                    )
                }
            } else {
                Icon(
                    painter = painterResource(R.drawable.playlist_add),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = stringResource(R.string.create_playlist),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        OutlinedTextField(
            value = textFieldValue,
            onValueChange = { textFieldValue = it },
            placeholder = { Text(text = stringResource(R.string.playlist_name)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submitCreate() }),
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = yumaColors.glassBorder,
                    focusedContainerColor = yumaColors.glassBackground,
                    unfocusedContainerColor = yumaColors.glassBackground,
                ),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
        )

        if (allowSyncing) {
            val notLoggedInMessage = stringResource(R.string.not_logged_in_sign_in_settings)
            val targets =
                listOf(
                    Triple(PlaylistCreateTarget.LOCAL, R.string.playlist_target_local, true),
                    Triple(PlaylistCreateTarget.SPOTIFY, R.string.playlist_target_spotify, isSpotifySignedIn),
                    Triple(PlaylistCreateTarget.YOUTUBE, R.string.playlist_target_youtube, isYouTubeSignedIn),
                )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                targets.forEach { (target, labelRes, enabled) ->
                    val isSelected = selectedTarget == target
                    val shape = RoundedCornerShape(16.dp)
                    val backgroundColor =
                        if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            yumaColors.glassBackground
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

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val cancelShape = CircleShape
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .weight(1f)
                        .height(46.dp)
                        .yumaClickable(enabled = !isCreating, onClick = onCancel)
                        .yumaGlassCard(
                            shape = cancelShape,
                            backgroundColor = yumaColors.glassBackground,
                            borderColor = yumaColors.glassBorder,
                            strokeWidth = SettingsDimensions.GlassBorderThickness,
                        )
                        .clip(cancelShape),
            ) {
                Text(
                    text = stringResource(R.string.cancel),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            val createShape = CircleShape
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .weight(1f)
                        .height(46.dp)
                        .yumaClickable(enabled = isValid, onClick = { submitCreate() })
                        .yumaGlassCard(
                            shape = createShape,
                            backgroundColor =
                                if (isValid) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    yumaColors.glassBackground
                                },
                            borderColor =
                                if (isValid) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    yumaColors.glassBorder
                                },
                            strokeWidth = SettingsDimensions.GlassBorderThickness,
                        )
                        .clip(createShape),
            ) {
                Text(
                    text = stringResource(R.string.create),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color =
                        if (isValid) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                )
            }
        }
    }
}
