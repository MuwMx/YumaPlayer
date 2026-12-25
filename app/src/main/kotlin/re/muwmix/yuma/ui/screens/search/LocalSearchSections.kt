/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.search

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.db.entities.LocalItem
import re.muwmix.yuma.db.entities.Playlist
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.screens.search.LocalFilter
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow

internal fun LazyListScope.localSearchSectionHeader(
    filter: LocalFilter,
    pureBlack: Boolean,
    onClick: () -> Unit,
) {
    item(key = filter) {
        val colors = LocalYumaColors.current
        val tokens = LocalYumaDesignTokens.current
        val filterIcon = localFilterIcon(filter)
        val cardShape = rememberYumaCardShape(
            tokens,
            radiusOverrideDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f),
        )
        val iconShape = rememberYumaCardShape(tokens, radiusOverrideDp = SettingsDimensions.SegmentedCornerSmall.value)
        val bgScale = if (tokens.bgEffectAlpha != 0.12f) tokens.bgEffectAlpha / 0.12f else 1f

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
                    .focusable()
                    .yumaClickable(onClick = onClick)
                    .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                    .yumaGlassCard(shape = cardShape)
                    .clip(cardShape)
                    .padding(horizontal = SettingsDimensions.SpaceL, vertical = SettingsDimensions.SpaceM),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(36.dp)
                        .background(
                            color =
                                if (pureBlack) {
                                    Color.White.copy(
                                        alpha = (0.08f * bgScale).coerceIn(0f, 0.95f),
                                    )
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = (0.08f * bgScale).coerceIn(0f, 0.95f))
                                },
                            shape = iconShape,
                        ),
            ) {
                Icon(
                    painter = painterResource(filterIcon),
                    contentDescription = null,
                    tint = if (pureBlack) Color.White.copy(alpha = SettingsDimensions.AlphaMedium) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(Modifier.width(14.dp))

            Text(
                text = stringResource(localFilterTitle(filter)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (pureBlack) Color.White.copy(alpha = 0.92f) else colors.textPrimary,
                modifier = Modifier.weight(1f),
            )

            Icon(
                painter = painterResource(R.drawable.ic_arrow_right),
                contentDescription = null,
                tint =
                    if (pureBlack) {
                        Color.White.copy(
                            alpha = 0.3f,
                        )
                    } else {
                        colors.textSecondary.copy(alpha = 0.6f)
                    },
            )
        }
    }
}
@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.localSearchItems(
    items: List<LocalItem>,
    allSongs: List<Song>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    playerConnection: PlayerConnection,
    navController: NavController,
    menuState: MenuState,
    onDismiss: () -> Unit,
    isFromCache: Boolean,
    context: Context,
) {
    items(
        items = items.distinctBy { it.id },
        key = { it.id },
        contentType = { CONTENT_TYPE_LOCAL_SEARCH_ITEM },
    ) { item ->
        when (item) {
            is Song -> {
                LocalSearchSongItem(
                    song = item,
                    allSongs = allSongs,
                    mediaMetadata = mediaMetadata,
                    isPlaying = isPlaying,
                    playerConnection = playerConnection,
                    navController = navController,
                    menuState = menuState,
                    onDismiss = onDismiss,
                    isFromCache = isFromCache,
                    context = context,
                )
            }

            is Album -> {
                LocalSearchAlbumItem(
                    album = item,
                    mediaMetadata = mediaMetadata,
                    isPlaying = isPlaying,
                    navController = navController,
                    onDismiss = onDismiss,
                )
            }

            is Artist -> {
                LocalSearchArtistItem(
                    artist = item,
                    navController = navController,
                    onDismiss = onDismiss,
                )
            }

            is Playlist -> {
                LocalSearchPlaylistItem(
                    playlist = item,
                    navController = navController,
                    onDismiss = onDismiss,
                )
            }
        }
    }
}
@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.localSearchSongBranch(
    songs: List<Song>,
    allSongs: List<Song>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    playerConnection: PlayerConnection,
    navController: NavController,
    menuState: MenuState,
    onDismiss: () -> Unit,
    isFromCache: Boolean,
    context: Context,
) {
    items(
        items = songs.distinctBy { it.id },
        key = { it.id },
        contentType = { CONTENT_TYPE_LOCAL_SEARCH_ITEM },
    ) { song ->
        LocalSearchSongItem(
            song = song,
            allSongs = allSongs,
            mediaMetadata = mediaMetadata,
            isPlaying = isPlaying,
            playerConnection = playerConnection,
            navController = navController,
            menuState = menuState,
            onDismiss = onDismiss,
            isFromCache = isFromCache,
            context = context,
        )
    }
}
internal fun LazyListScope.localSearchAlbumBranch(
    albums: List<Album>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    onDismiss: () -> Unit,
) {
    items(
        items = albums.distinctBy { it.id },
        key = { it.id },
        contentType = { CONTENT_TYPE_LOCAL_SEARCH_ITEM },
    ) { album ->
        LocalSearchAlbumItem(
            album = album,
            mediaMetadata = mediaMetadata,
            isPlaying = isPlaying,
            navController = navController,
            onDismiss = onDismiss,
        )
    }
}
