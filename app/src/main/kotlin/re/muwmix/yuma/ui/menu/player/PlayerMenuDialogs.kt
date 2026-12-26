/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.menu.player

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import re.muwmix.yuma.R
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.spotify.SpotifyPageTargets
import re.muwmix.yuma.ui.component.BottomSheetState
import re.muwmix.yuma.ui.component.ListDialog
import re.muwmix.yuma.ui.menu.AddToPlaylistDialog
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover

internal data class PlayerMenuSplitArtist(
    val name: String,
    val originalArtist: MediaMetadata.Artist?,
)

@Composable
internal fun rememberPlayerMenuSplitArtists(
    artists: List<MediaMetadata.Artist>,
    artistSeparators: String,
): List<PlayerMenuSplitArtist> =
    remember(artists, artistSeparators) {
        if (artistSeparators.isEmpty()) {
            artists.map { PlayerMenuSplitArtist(it.name, it) }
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
                        PlayerMenuSplitArtist(name, if (index == 0) artist else null)
                    }
                } else {
                    listOf(PlayerMenuSplitArtist(artist.name, artist))
                }
            }
        }
    }

@Composable
internal fun PlayerMenuAddToPlaylistDialog(
    isVisible: Boolean,
    mediaMetadata: MediaMetadata,
    database: MusicDatabase,
    context: Context,
    onDismiss: () -> Unit,
) {
    AddToPlaylistDialog(
        isVisible = isVisible,
        onGetSong = {
            database.withTransaction {
                insert(mediaMetadata)
            }
            listOf(mediaMetadata.id)
        },
        onDismiss = onDismiss,
        onAddComplete = { _, playlistNames ->
            val message =
                when {
                    playlistNames.size == 1 -> context.getString(R.string.added_to_playlist, playlistNames.first())
                    else -> context.getString(R.string.added_to_n_playlists, playlistNames.size)
                }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        },
    )
}

@Composable
internal fun PlayerMenuSelectArtistDialog(
    isVisible: Boolean,
    splitArtists: List<PlayerMenuSplitArtist>,
    songId: String,
    database: MusicDatabase,
    navController: NavController,
    playerBottomSheetState: BottomSheetState,
    onDismiss: () -> Unit,
    onDismissMenu: () -> Unit,
) {
    if (!isVisible) return
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val artistChoices = remember(splitArtists) { splitArtists.distinctBy { it.name } }
    ListDialog(
        onDismiss = onDismiss,
    ) {
        items(
            items = artistChoices,
            key = { it.name },
            contentType = { "artist_pick" },
        ) { splitArtist ->
            val tokens = LocalYumaDesignTokens.current
            val artistShape = rememberYumaArtistShape(tokens)
            ListItem(
                headlineContent = {
                    Text(
                        text = splitArtist.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingContent = {
                    val thumbUrl = splitArtist.originalArtist?.thumbnailUrl
                    if (thumbUrl.isNullOrBlank()) {
                        Box(
                            modifier =
                                Modifier
                                    .size(40.dp)
                                    .then(
                                        if (tokens.pixelCornersEnabled) {
                                            Modifier
                                                .yumaPixelClippedCover(
                                                    cornerRadiusDp = tokens.artistCornerRadiusDp,
                                                    tokens = tokens,
                                                )
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        } else {
                                            Modifier
                                                .clip(artistShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                                .yumaCoverBorder(shape = artistShape, tokens = tokens)
                                        },
                                    ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.music_note),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        AsyncImage(
                            model = thumbUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .size(40.dp)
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
                },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            splitArtist.originalArtist?.let { artist ->
                                val artistId = artist.id
                                if (SpotifyPageTargets.isYouTubeArtistId(artistId)) {
                                    navController.navigate("artist/$artistId")
                                    onDismiss()
                                    playerBottomSheetState.collapseSoft()
                                    onDismissMenu()
                                } else {
                                    coroutineScope.launch {
                                        val target =
                                            SpotifyPageTargets.artistId(
                                                songId = songId,
                                                artistId = artistId.orEmpty(),
                                                artistName = splitArtist.name,
                                                database = database,
                                            )
                                        if (target == null) {
                                            Toast.makeText(context, R.string.page_not_found_on_youtube, Toast.LENGTH_SHORT).show()
                                        } else {
                                            navController.navigate("artist/$target")
                                            onDismiss()
                                            playerBottomSheetState.collapseSoft()
                                            onDismissMenu()
                                        }
                                    }
                                }
                            }
                        },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}
