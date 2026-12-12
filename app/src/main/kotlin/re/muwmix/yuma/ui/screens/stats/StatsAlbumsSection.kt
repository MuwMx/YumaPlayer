/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.stats

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.models.MediaMetadata
import androidx.navigation.NavController
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.ui.component.LocalAlbumsGrid
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.NavigationTitle
import re.muwmix.yuma.ui.haptics.YumaHaptics
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.menu.AlbumMenu
import re.muwmix.yuma.utils.joinByBullet
import re.muwmix.yuma.utils.makeTimeString

@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.statsAlbumsSection(
    mostPlayedAlbums: List<Album>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    menuState: MenuState,
    haptics: YumaHaptics,
) {
    item(key = "mostPlayedAlbumsHeader", contentType = "sectionHeader") {
        NavigationTitle(
            title = pluralStringResource(R.plurals.n_album, mostPlayedAlbums.size, mostPlayedAlbums.size),
            modifier = Modifier.animateItem(),
        )
    }

    item(key = "albumsRow", contentType = "albums_row") {
        if (mostPlayedAlbums.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = mostPlayedAlbums,
                    key = { _, album -> album.id },
                    contentType = { _, _ -> "album_grid" },
                ) { index, album ->
                    val context = LocalContext.current
                    LocalAlbumsGrid(
                        title = "${index + 1}. ${album.album.title}",
                        subtitle =
                            joinByBullet(
                                pluralStringResource(
                                    R.plurals.n_time,
                                    album.songCountListened ?: 0,
                                    album.songCountListened ?: 0,
                                ),
                                makeTimeString(album.timeListened?.toLong(), context),
                            ),
                        thumbnailUrl = album.album.thumbnailUrl,
                        isActive = album.id == mediaMetadata?.album?.id,
                        isPlaying = isPlaying,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .containerTransformSource(
                                    key = "album-${album.id}",
                                    coverUrl = album.album.thumbnailUrl,
                                )
                                .combinedClickable(
                                    onClick = { navController.navigate("album/${album.id}") },
                                    onLongClick = {
                                        haptics.longPress()
                                        menuState.show {
                                            AlbumMenu(
                                                originalAlbum = album,
                                                navController = navController,
                                                onDismiss = menuState::dismiss,
                                            )
                                        }
                                    },
                                ).animateItem(),
                    )
                }
            }
        }
    }
}
