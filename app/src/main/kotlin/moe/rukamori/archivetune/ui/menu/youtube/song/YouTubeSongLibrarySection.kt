/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.menu.youtube.song

import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.models.toMediaMetadata
import moe.rukamori.archivetune.ui.component.BottomSheetPageState
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.component.MenuSurfaceSection
import moe.rukamori.archivetune.ui.component.NewMenuItem
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.main.LocalSnackbarHostState
import moe.rukamori.archivetune.ui.main.LocalSyncUtils
import moe.rukamori.archivetune.ui.utils.ShowMediaInfoContent
import moe.rukamori.archivetune.ui.utils.isArtistInMarkedList
import moe.rukamori.archivetune.ui.utils.showDislikeUndoSnackbar
import java.time.LocalDateTime

@Composable
internal fun YouTubeSongLibraryAndSpeedDialSection(
    song: SongItem,
    librarySong: Song?,
    isInSpeedDial: Boolean,
    database: MusicDatabase,
    coroutineScope: CoroutineScope,
    context: Context,
    onToggleSpeedDial: () -> Unit,
) {
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current
    val syncUtils = LocalSyncUtils.current
    val snackbarHostState = LocalSnackbarHostState.current
    val fallbackScope = rememberCoroutineScope()
    val snackbarScope = playerConnection?.scope ?: fallbackScope
    val dislikedIds by (playerConnection?.dislikedIds ?: remember { MutableStateFlow<Set<String>>(emptySet()) }).collectAsStateWithLifecycle()
    val isDisliked = song.id in dislikedIds
    val dislikedTrackText = stringResource(R.string.disliked_track)
    val undoText = stringResource(R.string.undo)
    val primaryArtist = remember(song.artists) { song.artists.firstOrNull { it.name.isNotBlank() } }
    val markedAiArtists by (playerConnection?.markedAiArtists ?: remember { MutableStateFlow(emptyList()) }).collectAsStateWithLifecycle()
    val hasMarkAiAction = playerConnection != null && primaryArtist != null
    val isMarkedAi = primaryArtist != null && isArtistInMarkedList(markedAiArtists, primaryArtist.id, primaryArtist.name)
    val markedArtistText = primaryArtist?.let { stringResource(R.string.ai_content_filter_artist_marked, it.name) }.orEmpty()

    val sectionCount = 3 + (if (hasMarkAiAction) 1 else 0)
    MenuSurfaceSection {
        NewMenuItem(
            headlineContent = {
                Text(
                    text =
                        if (librarySong?.song?.inLibrary != null) {
                            stringResource(R.string.remove_from_library)
                        } else {
                            stringResource(R.string.add_to_library)
                        },
                )
            },
            leadingContent = {
                Icon(
                    painter =
                        painterResource(
                            if (librarySong?.song?.inLibrary != null) {
                                R.drawable.library_add_check
                            } else {
                                R.drawable.library_add
                            },
                        ),
                    contentDescription = null,
                )
            },
            onClick = {
                coroutineScope.launch(Dispatchers.IO) {
                    val shouldAdd = librarySong?.song?.inLibrary == null
                    val remoteResult = YouTube.likeVideo(song.id, shouldAdd)
                    if (remoteResult.isFailure) {
                        withContext(Dispatchers.Main) {
                            Toast
                                .makeText(context, context.getString(R.string.error_unknown), Toast.LENGTH_SHORT)
                                .show()
                        }
                        return@launch
                    }

                    val now = LocalDateTime.now()
                    database.withTransaction {
                        val base = librarySong?.song ?: song.toMediaMetadata().toSongEntity()
                        if (librarySong == null) {
                            insert(song.toMediaMetadata())
                        }
                        update(
                            base.copy(
                                liked = shouldAdd,
                                likedYtm = shouldAdd,
                                likedDate = if (shouldAdd) now else null,
                                inLibrary = if (shouldAdd) now else null,
                            ),
                        )
                    }
                }
            },
            index = 0,
            count = sectionCount,
        )

        NewMenuItem(
            headlineContent = {
                Text(
                    text =
                        stringResource(
                            if (isInSpeedDial) {
                                R.string.remove_from_speed_dial
                            } else {
                                R.string.pin_to_speed_dial
                            },
                        ),
                )
            },
            leadingContent = {
                Icon(
                    painter = painterResource(if (isInSpeedDial) R.drawable.bookmark_filled else R.drawable.bookmark),
                    contentDescription = null,
                )
            },
            onClick = onToggleSpeedDial,
            index = 1,
            count = sectionCount,
        )

        NewMenuItem(
            headlineContent = {
                Text(
                    text =
                        stringResource(
                            if (isDisliked) R.string.remove_dislike else R.string.dislike,
                        ),
                )
            },
            leadingContent = {
                Icon(
                    imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                    contentDescription = null,
                )
            },
            onClick = {
                val targetDisliked = !isDisliked
                if (playerConnection != null) {
                    playerConnection.setDislike(song.id, targetDisliked)
                } else {
                    syncUtils.dislikeSong(song.id, targetDisliked)
                }
                menuState.dismiss()
                if (targetDisliked) {
                    showDislikeUndoSnackbar(
                        scope = snackbarScope,
                        snackbarHostState = snackbarHostState,
                        message = dislikedTrackText,
                        undoLabel = undoText,
                        onUndo = {
                            if (playerConnection != null) {
                                playerConnection.setDislike(song.id, false)
                            } else {
                                syncUtils.dislikeSong(song.id, false)
                            }
                        },
                    )
                }
            },
            index = 2,
            count = sectionCount,
        )

        if (playerConnection != null && primaryArtist != null) {
            NewMenuItem(
                headlineContent = {
                    Text(
                        text =
                            stringResource(
                                if (isMarkedAi) {
                                    R.string.ai_content_filter_unmark_artist
                                } else {
                                    R.string.ai_content_filter_mark_artist
                                },
                            ),
                    )
                },
                leadingContent = {
                    Icon(
                        painter = painterResource(if (isMarkedAi) R.drawable.block else R.drawable.auto_awesome),
                        contentDescription = null,
                    )
                },
                onClick = {
                    val targetMarked = !isMarkedAi
                    if (targetMarked) {
                        playerConnection.markArtistAsAi(primaryArtist.id, primaryArtist.name)
                    } else {
                        playerConnection.unmarkArtistAsAi(primaryArtist.id, primaryArtist.name)
                    }
                    menuState.dismiss()
                    if (targetMarked) {
                        showDislikeUndoSnackbar(
                            scope = snackbarScope,
                            snackbarHostState = snackbarHostState,
                            message = markedArtistText,
                            undoLabel = undoText,
                            onUndo = {
                                playerConnection.unmarkArtistAsAi(primaryArtist.id, primaryArtist.name)
                            },
                        )
                    }
                },
                index = 3,
                count = sectionCount,
            )
        }
    }
}

@Composable
internal fun YouTubeSongDetailsSection(
    songId: String,
    bottomSheetPageState: BottomSheetPageState,
    onDismiss: () -> Unit,
) {
    val menuState = LocalMenuState.current
    MenuSurfaceSection {
        NewMenuItem(
            headlineContent = { Text(text = stringResource(R.string.details)) },
            leadingContent = {
                Icon(
                    painter = painterResource(R.drawable.ic_about),
                    contentDescription = null,
                )
            },
            onClick = {
                menuState.show {
                    ShowMediaInfoContent(
                        videoId = songId,
                        onDismiss = { menuState.dismiss() },
                    )
                }
            },
            index = 0,
            count = 1,
        )
    }
}
