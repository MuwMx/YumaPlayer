/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.menu.youtube.playlist

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.DownloadService
import coil3.compose.AsyncImage
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.ListThumbnailSize
import re.muwmix.yuma.constants.ThumbnailCornerRadius
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.utils.completed
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.ExoDownloadService
import re.muwmix.yuma.ui.component.DefaultDialog
import re.muwmix.yuma.ui.component.ListDialog
import re.muwmix.yuma.ui.menu.AddToPlaylistDialog
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.utils.joinByBullet
import re.muwmix.yuma.utils.makeTimeString

@Composable
internal fun YouTubePlaylistAddToPlaylistDialog(
    isVisible: Boolean,
    playlist: PlaylistItem,
    songs: List<SongItem>,
    database: MusicDatabase,
    context: Context,
    onDismiss: () -> Unit,
) {
    AddToPlaylistDialog(
        isVisible = isVisible,
        onGetSong = {
            val allSongs =
                songs
                    .ifEmpty {
                        YouTube
                            .playlist(playlist.id)
                            .completed()
                            .getOrNull()
                            ?.songs
                            .orEmpty()
                    }.map {
                        it.toMediaMetadata()
                    }
            database.withTransaction {
                allSongs.forEach(::insert)
            }
            allSongs.map { it.id }
        },
        onDismiss = onDismiss,
        onAddComplete = { songCount, playlistNames ->
            val message =
                when {
                    songCount == 1 && playlistNames.size == 1 -> {
                        context.getString(R.string.added_to_playlist, playlistNames.first())
                    }

                    songCount > 1 && playlistNames.size == 1 -> {
                        context.getString(
                            R.string.added_n_songs_to_playlist,
                            songCount,
                            playlistNames.first(),
                        )
                    }

                    songCount == 1 -> {
                        context.getString(R.string.added_to_n_playlists, playlistNames.size)
                    }

                    else -> {
                        context.getString(R.string.added_n_songs_to_n_playlists, songCount, playlistNames.size)
                    }
                }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        },
    )
}

@Composable
internal fun YouTubePlaylistRemoveDownloadDialog(
    isVisible: Boolean,
    playlistTitle: String,
    songs: List<SongItem>,
    context: Context,
    onDismiss: () -> Unit,
) {
    if (!isVisible) return
    DefaultDialog(
        onDismiss = onDismiss,
        content = {
            Text(
                text = stringResource(R.string.remove_download_playlist_confirm, playlistTitle),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
        },
        buttons = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(text = stringResource(android.R.string.cancel))
            }
            TextButton(
                onClick = {
                    onDismiss()
                    songs.forEach { song ->
                        DownloadService.sendRemoveDownload(
                            context,
                            ExoDownloadService::class.java,
                            song.id,
                            false,
                        )
                    }
                },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(text = stringResource(android.R.string.ok))
            }
        },
    )
}

@Composable
internal fun YouTubePlaylistErrorDialog(
    isVisible: Boolean,
    notAddedList: List<MediaMetadata>,
    onDismiss: () -> Unit,
) {
    if (!isVisible) return
    val context = LocalContext.current
    ListDialog(
        onDismiss = onDismiss,
    ) {
        item {
            ListItem(
                headlineContent = { Text(text = stringResource(R.string.already_in_playlist)) },
                leadingContent = {
                    Image(
                        painter = painterResource(R.drawable.close),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                        modifier = Modifier.size(ListThumbnailSize),
                    )
                },
                modifier = Modifier.clickable(onClick = onDismiss),
            )
        }

        items(notAddedList) { song ->
            val tokens = LocalYumaDesignTokens.current
            val coverShape = rememberYumaCardShape(
                tokens = tokens,
                radiusOverrideDp = (tokens.cornerRadiusDp * (ThumbnailCornerRadius.value / 16f)).coerceAtMost(32f),
            )
            ListItem(
                headlineContent = { Text(text = song.title) },
                leadingContent = {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(ListThumbnailSize),
                    ) {
                        AsyncImage(
                            model = song.thumbnailUrl,
                            contentDescription = null,
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .clip(coverShape)
                                    .yumaCoverBorder(shape = coverShape, tokens = tokens),
                        )
                    }
                },
                supportingContent = {
                    Text(
                        text =
                            joinByBullet(
                                song.artists.joinToString { it.name },
                                makeTimeString(song.duration * 1000L, context),
                            ),
                    )
                },
            )
        }
    }
}
