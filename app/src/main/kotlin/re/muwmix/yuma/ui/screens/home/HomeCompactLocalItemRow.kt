/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.YumaThumbnailCornerRadius
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.db.entities.LocalItem
import re.muwmix.yuma.db.entities.Playlist
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.PlayingIndicator
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.AlbumMenu
import re.muwmix.yuma.ui.menu.ArtistMenu
import re.muwmix.yuma.ui.menu.PlaylistMenu
import re.muwmix.yuma.ui.menu.SongMenu
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.screens.settings.components.segmentedSettingsItemShape
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.rememberYumaPixelActiveSurfaceColor
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover

@Composable
internal fun HomeCompactLocalItemRow(
    item: LocalItem,
    index: Int,
    count: Int,
    position: YumaSegmentPosition,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    navController: NavController,
    menuState: MenuState,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shape = segmentedSettingsItemShape(index, count)
    val artistShape = rememberYumaArtistShape(tokens)
    val cardThumbnailShape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * 0.75f).coerceAtMost(32f),
    )
    val haptics = rememberYumaHaptics()
    val currentMetadata = mediaMetadata()
    val isActive =
        when (item) {
            is Album -> item.id == currentMetadata?.album?.id
            is Artist -> currentMetadata?.artists?.any { it.id == item.id } == true
            else -> false
        }
    val isPlayingNow = isPlaying()
    val thumbnailUrl =
        when (item) {
            is Album -> item.album.thumbnailUrl
            is Artist -> item.artist.thumbnailUrl
            is Playlist -> item.thumbnails.firstOrNull()
            is Song -> item.song.thumbnailUrl
        }
    val subtitle =
        when (item) {
            is Album -> item.artists.joinToString { it.name }
            is Artist -> pluralStringResource(R.plurals.n_track, item.songCount, item.songCount)
            is Playlist -> pluralStringResource(R.plurals.n_track, item.songCount, item.songCount)
            is Song -> item.artists.joinToString { it.name }
        }
    val thumbnailShape =
        if (item is Artist) {
            artistShape
        } else {
            cardThumbnailShape
        }
    val anchorModifier =
        when (item) {
            is Album ->
                Modifier.containerTransformSource(
                    key = "album-${item.id}",
                    cornerRadius = YumaThumbnailCornerRadius,
                    coverUrl = item.album.thumbnailUrl,
                )
            is Artist ->
                Modifier.containerTransformSource(
                    key = "artist-${item.id}",
                    coverUrl = item.artist.thumbnailUrl,
                    isCircle = true,
                )
            else -> Modifier
        }
    val onClick: () -> Unit =
        when (item) {
            is Album -> { { navController.navigate("album/${item.id}") } }
            is Artist -> { { navController.navigate("artist/${item.id}") } }
            is Playlist -> {
                {
                    val browseId = item.playlist.browseId
                    navController.navigate(
                        if (browseId != null) "online_playlist/$browseId" else "local_playlist/${item.id}",
                    )
                }
            }
            is Song -> { {} }
        }
    val onLongClick: () -> Unit = {
        haptics.longPress()
        menuState.show {
            when (item) {
                is Album ->
                    AlbumMenu(
                        originalAlbum = item,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
                is Artist ->
                    ArtistMenu(
                        originalArtist = item,
                        coroutineScope = scope,
                        onDismiss = menuState::dismiss,
                    )
                is Playlist ->
                    PlaylistMenu(
                        playlist = item,
                        coroutineScope = scope,
                        onDismiss = menuState::dismiss,
                    )
                is Song ->
                    SongMenu(
                        originalSong = item,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
            }
        }
    }

    val activePixelBg = if (isActive && tokens.pixelCornersEnabled) rememberYumaPixelActiveSurfaceColor() else null
    val resolvedRowSurfaceColor = if (tokens.pixelCornersEnabled) {
        activePixelBg ?: MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        LocalYumaSurfaceColor.current
    }

    Box(
        modifier =
            modifier
                .yumaClickable(
                    pressedScale = 0.97f,
                    onLongClick = onLongClick,
                    onClick = onClick,
                )
                .yumaHardShadow(
                    shape = shape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                    segmentPosition = position,
                )
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor =
                        when {
                            activePixelBg != null -> activePixelBg
                            isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            else -> colors.glassBackground
                        },
                    borderColor =
                        if (isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            colors.glassBorder
                        },
                    position = position,
                )
                .clip(shape)
                .padding(horizontal = tokens.cardPaddingDp.dp, vertical = 8.dp),
    ) {
        CompositionLocalProvider(LocalYumaSurfaceColor provides resolvedRowSurfaceColor) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tokens.cardSpacingDp.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(52.dp)
                        .then(anchorModifier)
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier.yumaPixelClippedCover(
                                    cornerRadiusDp = if (item is Artist) {
                                        tokens.artistCornerRadiusDp
                                    } else {
                                        (tokens.cornerRadiusDp * 0.75f).coerceAtMost(32f)
                                    },
                                    tokens = tokens,
                                )
                            } else {
                                Modifier
                                    .clip(thumbnailShape)
                                    .yumaCoverBorder(thumbnailShape, tokens)
                            },
                        ),
            ) {
                if (thumbnailUrl != null) {
                    AsyncImage(
                        model = thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp),
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.music_note),
                        contentDescription = null,
                        tint = colors.glassBorder.copy(alpha = 0.8f),
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (isActive) {
                PlayingIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    isActive = isPlayingNow,
                    modifier = Modifier.height(16.dp),
                )
            }
        }
        }
    }
}
