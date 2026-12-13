/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.menu.youtube.playlist

import android.content.Context
import android.widget.Toast
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.Playlist
import re.muwmix.yuma.db.entities.PlaylistEntity
import re.muwmix.yuma.db.entities.PlaylistSongMap
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.utils.completed
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.utils.SyncUtils
import re.muwmix.yuma.ui.component.NewMenuItem
import re.muwmix.yuma.ui.component.YumaGooSwitch

@Composable
internal fun YouTubePlaylistSyncItem(
    playlist: PlaylistItem,
    dbPlaylist: Playlist?,
    database: MusicDatabase,
    syncUtils: SyncUtils,
    coroutineScope: CoroutineScope,
    context: Context,
    snackbarHostState: SnackbarHostState?,
    index: Int,
    count: Int,
) {
    NewMenuItem(
        headlineContent = { Text(text = stringResource(R.string.yt_sync)) },
        leadingContent = {
            Icon(
                painter = painterResource(R.drawable.sync),
                contentDescription = null,
            )
        },
        trailingContent = {
            val checked = dbPlaylist?.playlist?.isAutoSync ?: false
            YumaGooSwitch(
                checked = checked,
                onCheckedChange = { newValue ->
                    coroutineScope.launch(Dispatchers.IO) {
                        try {
                            val currentDbPlaylist = dbPlaylist
                            if (currentDbPlaylist?.playlist == null) {
                                val playlistPage = YouTube.playlist(playlist.id).completed().getOrNull()
                                val fetchedSongs = playlistPage?.songs.orEmpty()

                                if (fetchedSongs.isEmpty() && newValue) {
                                    withContext(Dispatchers.Main) {
                                        if (snackbarHostState != null) {
                                            snackbarHostState.showSnackbar(context.getString(R.string.import_failed))
                                        } else {
                                            Toast
                                                .makeText(
                                                    context,
                                                    context.getString(R.string.import_failed),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                        }
                                    }
                                    return@launch
                                }

                                database.transaction {
                                    val playlistEntity =
                                        PlaylistEntity(
                                            name = playlist.title,
                                            browseId = playlist.id,
                                            thumbnailUrl = playlist.thumbnail,
                                            isEditable = false,
                                            isAutoSync = newValue,
                                            remoteSongCount =
                                                playlist.songCountText?.let {
                                                    Regex("""\d+""").find(it)?.value?.toIntOrNull()
                                                },
                                            playEndpointParams = playlist.playEndpoint?.params,
                                            shuffleEndpointParams = playlist.shuffleEndpoint?.params,
                                            radioEndpointParams = playlist.radioEndpoint?.params,
                                        )
                                    insert(playlistEntity)
                                    fetchedSongs.forEach { song -> insert(song.toMediaMetadata()) }
                                    fetchedSongs
                                        .mapIndexed { i, song ->
                                            PlaylistSongMap(
                                                songId = song.id,
                                                playlistId = playlistEntity.id,
                                                position = i,
                                                setVideoId = song.setVideoId,
                                            )
                                        }.forEach(::insert)
                                }

                                if (newValue) {
                                    withContext(Dispatchers.Main) {
                                        if (snackbarHostState != null) {
                                            snackbarHostState.showSnackbar(context.getString(R.string.playlist_synced))
                                        } else {
                                            Toast
                                                .makeText(
                                                    context,
                                                    context.getString(R.string.playlist_synced),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                        }
                                    }
                                }
                            } else {
                                val existing = currentDbPlaylist.playlist
                                database.query {
                                    update(existing.copy(isAutoSync = newValue))
                                }

                                if (newValue) {
                                    syncUtils.syncAutoSyncPlaylists()
                                    withContext(Dispatchers.Main) {
                                        if (snackbarHostState != null) {
                                            snackbarHostState.showSnackbar(context.getString(R.string.playlist_synced))
                                        } else {
                                            Toast
                                                .makeText(
                                                    context,
                                                    context.getString(R.string.playlist_synced),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                        }
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                            withContext(Dispatchers.Main) {
                                val errorMsg =
                                    context.getString(R.string.import_failed) + ": ${e.message ?: context.getString(R.string.error_unknown)}"
                                if (snackbarHostState != null) {
                                    snackbarHostState.showSnackbar(errorMsg)
                                } else {
                                    Toast
                                        .makeText(
                                            context,
                                            errorMsg,
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                }
                            }
                        }
                    }
                },
            )
        },
        index = index,
        count = count,
    )
}
