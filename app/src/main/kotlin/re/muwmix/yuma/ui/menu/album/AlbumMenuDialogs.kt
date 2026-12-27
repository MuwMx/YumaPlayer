/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.menu.album

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.ListItemHeight
import re.muwmix.yuma.constants.ListThumbnailSize
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.ui.component.ListDialog
import re.muwmix.yuma.ui.component.ListItem
import re.muwmix.yuma.ui.component.YumaTrackRow
import re.muwmix.yuma.ui.menu.AddToPlaylistDialog
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.utils.resize

internal data class SplitArtist(
    val name: String,
    val originalArtist: re.muwmix.yuma.db.entities.ArtistEntity?,
)

@Composable
internal fun rememberSplitArtists(
    artists: List<re.muwmix.yuma.db.entities.ArtistEntity>,
    artistSeparators: String,
): List<SplitArtist> =
    remember(artists, artistSeparators) {
        if (artistSeparators.isEmpty()) {
            artists.map { SplitArtist(it.name, it) }
        } else {
            val separatorRegex = "[${Regex.escape(artistSeparators)}]".toRegex()
            artists.flatMap { artist ->
                val parts =
                    artist.name
                        .split(separatorRegex)
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                if (parts.size > 1) {
                    parts.mapIndexed { index, name ->
                        SplitArtist(name, if (index == 0) artist else null)
                    }
                } else {
                    listOf(SplitArtist(artist.name, artist))
                }
            }
        }
    }

@Composable
internal fun AlbumAddToPlaylistDialog(
    isVisible: Boolean,
    songs: List<Song>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AddToPlaylistDialog(
        isVisible = isVisible,
        onGetSong = { songs.map { it.id } },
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
internal fun AlbumErrorPlaylistAddDialog(
    isVisible: Boolean,
    notAddedList: List<Song>,
    onDismiss: () -> Unit,
) {
    if (!isVisible) return
    ListDialog(
        onDismiss = onDismiss,
    ) {
        item {
            ListItem(
                title = stringResource(R.string.already_in_playlist),
                thumbnailContent = {
                    Image(
                        painter = painterResource(R.drawable.close),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                        modifier = Modifier.size(ListThumbnailSize),
                    )
                },
                modifier =
                    Modifier
                        .clickable { onDismiss() },
            )
        }

        items(notAddedList) { song ->
            YumaTrackRow(song = song)
        }
    }
}

@Composable
internal fun AlbumArtistSelectDialog(
    isVisible: Boolean,
    splitArtists: List<SplitArtist>,
    onDismiss: () -> Unit,
    onSelectArtist: (String) -> Unit,
) {
    if (!isVisible) return
    ListDialog(
        onDismiss = onDismiss,
    ) {
        items(
            items = splitArtists.distinctBy { it.name },
            key = { it.name },
        ) { splitArtist ->
            val tokens = LocalYumaDesignTokens.current
            val artistShape = rememberYumaArtistShape(tokens)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .height(ListItemHeight)
                        .clickable {
                            splitArtist.originalArtist?.let { artist ->
                                onSelectArtist(artist.id)
                            }
                        }.padding(horizontal = 12.dp),
            ) {
                Box(
                    modifier = Modifier.padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = splitArtist.originalArtist?.thumbnailUrl?.resize(200, 200),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .size(ListThumbnailSize)
                                .then(
                                    if (tokens.pixelCornersEnabled) {
                                        Modifier.yumaPixelClippedCover(
                                            cornerRadiusDp = tokens.artistCornerRadiusDp,
                                            tokens = tokens,
                                        )
                                    } else {
                                        Modifier
                                            .clip(artistShape)
                                            .yumaCoverBorder(shape = artistShape, tokens = tokens)
                                    },
                                ),
                    )
                }
                Text(
                    text = splitArtist.name,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                )
            }
        }
    }
}
