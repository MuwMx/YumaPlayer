/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.artist

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import moe.rukamori.archivetune.models.MediaMetadata
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import moe.rukamori.archivetune.constants.CONTENT_TYPE_HEADER
import moe.rukamori.archivetune.constants.CONTENT_TYPE_LIST
import moe.rukamori.archivetune.constants.CONTENT_TYPE_SONG
import moe.rukamori.archivetune.constants.SwipeToSongKey
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.extensions.togglePlayPause
import moe.rukamori.archivetune.innertube.models.AlbumItem
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.models.BrowseEndpoint
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.pages.ArtistPage
import moe.rukamori.archivetune.innertube.pages.ArtistSectionLayout
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.ui.component.MenuState
import moe.rukamori.archivetune.ui.component.NavigationTitle
import moe.rukamori.archivetune.ui.component.SwipeToSongBox
import moe.rukamori.archivetune.ui.component.YouTubeGridItem
import moe.rukamori.archivetune.ui.component.YumaTrackRow
import moe.rukamori.archivetune.ui.haptics.YumaHaptics
import moe.rukamori.archivetune.ui.navigation.containerTransformSource
import moe.rukamori.archivetune.ui.screens.home.HomeLayoutConfig
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.utils.rememberPreference
import timber.log.Timber

@OptIn(ExperimentalFoundationApi::class)
fun LazyListScope.artistOnlineSections(
    artistPage: ArtistPage?,
    artistId: String,
    navController: NavController,
    playerConnection: PlayerConnection,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    menuState: MenuState,
    haptics: YumaHaptics,
    coroutineScope: CoroutineScope,
) {
    artistPage?.sections?.fastForEach { section ->
        if (section.items.isNotEmpty()) {
            item(
                key = "youtube_section_header_${section.title}_${section.items.firstOrNull()?.id.orEmpty()}_${section.moreEndpoint?.browseId.orEmpty()}",
                contentType = CONTENT_TYPE_HEADER,
            ) {
                NavigationTitle(
                    title = section.title,
                    onClick =
                        section.moreEndpoint?.let { endpoint ->
                            {
                                val route = buildArtistItemsRoute(artistId, endpoint)
                                val safeRoute =
                                    "artist/${Uri.encode(artistId)}/items?browseId=${Uri.encode(endpoint.browseId)}" +
                                        if (endpoint.params.isNullOrBlank()) "" else "&params=<masked_len_${endpoint.params?.length}>"
                                Timber.tag("ArtistItemsTrace").d(
                                    "HeaderClick: sectionTitle=\"${section.title}\", browseId=${endpoint.browseId}, " +
                                        "paramsPresent=${!endpoint.params.isNullOrEmpty()}, paramsLength=${endpoint.params?.length ?: 0}, " +
                                        "safeRoute=$safeRoute"
                                )
                                navController.navigate(route)
                            }
                        },
                )
            }
        }

        if (section.layout == ArtistSectionLayout.LIST && section.items.all { it is SongItem }) {
            itemsIndexed(
                items = section.items.distinctBy { it.id },
                key = { index, song -> "youtube_song_${song.id}_$index" },
                contentType = { _, _ -> CONTENT_TYPE_SONG },
            ) { _, song ->
                val songItem = song as SongItem
                val swipeEnabled by rememberPreference(SwipeToSongKey, defaultValue = false)
                val openSongMenu = {
                    showYTItemMenu(
                        menuState = menuState,
                        item = songItem,
                        navController = navController,
                        coroutineScope = coroutineScope,
                    )
                }

                @Composable
                fun rowContent(rowModifier: Modifier) {
                    YumaTrackRow(
                        title = songItem.title,
                        subtitle = songItem.artists.joinToString { it.name },
                        thumbnailUrl = songItem.thumbnail,
                        durationMs = (songItem.duration ?: 0) * 1000L,
                        isExplicit = songItem.explicit,
                        onClick = {
                            if (songItem.id == mediaMetadata?.id) {
                                playerConnection.player.togglePlayPause()
                            } else {
                                onYTItemClick(
                                    item = songItem,
                                    navController = navController,
                                    playerConnection = playerConnection,
                                )
                            }
                        },
                        onLongClick = {
                            haptics.longPress()
                            openSongMenu()
                        },
                        onMenuClick = openSongMenu,
                        isActive = songItem.isActive(mediaMetadata),
                        isPlaying = isPlaying,
                        modifier = rowModifier,
                    )
                }

                if (swipeEnabled) {
                    SwipeToSongBox(
                        mediaItem = songItem.toMediaItem(),
                        modifier = Modifier.animateItem(),
                    ) {
                        rowContent(Modifier)
                    }
                } else {
                    rowContent(Modifier.animateItem())
                }
            }
        } else {
            item(
                key = "youtube_section_grid_${section.title}_${section.items.firstOrNull()?.id.orEmpty()}_${section.moreEndpoint?.browseId.orEmpty()}",
                contentType = CONTENT_TYPE_LIST,
            ) {
                BoxWithConstraints {
                    val cardWidth = HomeLayoutConfig.cardWidth(maxWidth)
                    val artistSize = HomeLayoutConfig.artistSize(maxWidth)

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = HomeLayoutConfig.shelfHorizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(HomeLayoutConfig.shelfSpacing),
                    ) {
                        items(
                            items = section.items.distinctBy { it.id },
                            key = { "youtube_${it.contentKey}" },
                            contentType = { it.contentType },
                        ) { item ->
                            val itemHeight = if (item is ArtistItem) artistSize else cardWidth

                            YouTubeGridItem(
                                item = item,
                                isActive = item.isActive(mediaMetadata),
                                isPlaying = isPlaying,
                                fillMaxWidth = false,
                                thumbnailRatio = 1f,
                                thumbnailHeight = itemHeight,
                                coroutineScope = coroutineScope,
                                modifier =
                                    Modifier
                                        .containerTransformSource(
                                            key =
                                                when (item) {
                                                    is AlbumItem -> "album-${item.id}"
                                                    is ArtistItem -> "artist-${item.id}"
                                                    is PlaylistItem -> "playlist-${item.id}"
                                                    else -> null
                                                },
                                            coverUrl = item.thumbnail,
                                        )
                                        .yumaClickable(
                                            pressedScale = 0.96f,
                                            onLongClick = {
                                                haptics.longPress()
                                                showYTItemMenu(
                                                    menuState = menuState,
                                                    item = item,
                                                    navController = navController,
                                                    coroutineScope = coroutineScope,
                                                )
                                            },
                                            onClick = {
                                                onYTItemClick(
                                                    item = item,
                                                    navController = navController,
                                                    playerConnection = playerConnection,
                                                )
                                            },
                                        ).animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }
}

fun buildArtistItemsRoute(
    artistId: String,
    endpoint: BrowseEndpoint,
): String {
    val encodedArtistId = Uri.encode(artistId)
    val encodedBrowseId = Uri.encode(endpoint.browseId)
    val encodedParams =
        endpoint.params
            ?.takeIf { it.isNotBlank() }
            ?.let { Uri.encode(it) }

    return buildString {
        append("artist/")
        append(encodedArtistId)
        append("/items?browseId=")
        append(encodedBrowseId)
        if (encodedParams != null) {
            append("&params=")
            append(encodedParams)
        }
    }
}