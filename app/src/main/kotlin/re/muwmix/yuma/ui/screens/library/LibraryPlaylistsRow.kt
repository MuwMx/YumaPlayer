/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Playlist
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.rememberYumaPixelOnColor
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.ui.utils.resize

fun LazyListScope.playlistsRowSection(
    visiblePlaylists: List<Playlist>,
    visibleSpotifyPlaylists: List<SpotifyPlaylist>,
    isSpotifyActive: Boolean,
    likedSongsTotal: Int,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onPlaySpotifyLiked: () -> Unit,
    onOpenSpotifyPlaylist: (SpotifyPlaylist) -> Unit,
    onSeeAll: () -> Unit,
    onOpenSpotifyLiked: () -> Unit,
) {
    if (visiblePlaylists.isNotEmpty() || visibleSpotifyPlaylists.isNotEmpty() || isSpotifyActive) {
        item(key = "your_playlists") {
            val context = LocalContext.current
            val density = LocalDensity.current
            val tokens = LocalYumaDesignTokens.current
            val cardRadius = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
            val cardShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = cardRadius)
            val coverRadius = (tokens.cornerRadiusDp * (SettingsDimensions.LibrarySmallRadius.value / 16f)).coerceAtMost(32f)
            val coverShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = coverRadius)
            val playShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = 14f)
            val moreIconShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = 28f)
            val coverSizePx = remember(density) { with(density) { 106.dp.roundToPx().coerceIn(160, 360) } }

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = tokens.sectionSpacingDp.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.your_playlists),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        fontFamily = LocalAccentFontFamily.current,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .yumaClickable { onSeeAll() }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.see_all),
                            style =
                                MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                ),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            painter = painterResource(id = R.drawable.ic_arrow_right),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SettingsDimensions.RowChevronAlpha),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = tokens.sectionSpacingDp.dp),
                    horizontalArrangement = Arrangement.spacedBy(tokens.cardSpacingDp.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(
                        items = visiblePlaylists.take(8),
                        key = { playlist -> "playlist_${playlist.id}" },
                        contentType = { "library_playlist" },
                    ) { playlist ->
                        val thumbnailUrl = playlist.thumbnails.getOrNull(0)
                        val imageRequest = remember(context, thumbnailUrl, coverSizePx) {
                            ImageRequest.Builder(context)
                                .data(thumbnailUrl?.resize(coverSizePx, coverSizePx))
                                .size(coverSizePx, coverSizePx)
                                .allowHardware(true)
                                .build()
                        }
                        val isOnlinePlaylist =
                            !playlist.playlist.isEditable &&
                                playlist.playlist.browseId?.startsWith("VL") == true &&
                                (playlist.songCount == 0 || playlist.playlist.remoteSongCount == 0)
                        val transformKey =
                            if (isOnlinePlaylist) {
                                "playlist-${playlist.playlist.browseId}"
                            } else {
                                "playlist-${playlist.id}"
                            }
                        Column(
                            modifier =
                                Modifier
                                    .width(130.dp)
                                    .containerTransformSource(
                                        key = transformKey,
                                        cornerRadius = cardRadius.dp,
                                        coverUrl = thumbnailUrl,
                                    )
                                    .yumaClickable(
                                        pressedScale = SettingsAnimations.PressScale,
                                        onClick = { onOpenPlaylist(playlist) },
                                    )
                                    .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
                                    .yumaGlassCard(
                                        shape = cardShape,
                                        position = YumaSegmentPosition.Single,
                                    )
                                    .clip(cardShape)
                                    .padding(tokens.cardPaddingDp.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(106.dp)
                                        .clip(coverShape)
                                        .yumaCoverBorder(coverShape, tokens),
                            ) {
                                AsyncImage(
                                    model = imageRequest,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                val playBg = MaterialTheme.colorScheme.primary.copy(alpha = 1f)
                                val playFg = if (tokens.pixelCornersEnabled) rememberYumaPixelOnColor(playBg) else MaterialTheme.colorScheme.onPrimary
                                Box(
                                    modifier =
                                        Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                            .size(28.dp)
                                            .yumaClickable { onPlayPlaylist(playlist) }
                                            .then(
                                                if (tokens.pixelCornersEnabled) {
                                                    Modifier.yumaPixelSurface(
                                                        backgroundColor = playBg,
                                                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                                            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                                                        ),
                                                        borderWidth = tokens.borderWidthDp.dp,
                                                        cornerRadiusDp = (tokens.cornerRadiusDp * 0.6f).coerceAtMost(8f),
                                                        tokens = tokens,
                                                    )
                                                } else {
                                                    Modifier
                                                        .clip(playShape)
                                                        .background(MaterialTheme.colorScheme.primary)
                                                },
                                            ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.play),
                                        contentDescription = null,
                                        tint = playFg,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = playlist.playlist.name,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = pluralStringResource(R.plurals.n_track, playlist.songCount, playlist.songCount),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = LocalAccentFontFamily.current,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (isSpotifyActive) {
                        item(key = "spotify_liked_songs_card", contentType = "spotify_liked_card") {
                            Column(
                                modifier =
                                    Modifier
                                        .width(130.dp)
                                        .yumaClickable(
                                            pressedScale = SettingsAnimations.PressScale,
                                            onClick = onOpenSpotifyLiked,
                                        )
                                        .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
                                        .yumaGlassCard(
                                            shape = cardShape,
                                            position = YumaSegmentPosition.Single,
                                        )
                                        .clip(cardShape)
                                        .padding(tokens.cardPaddingDp.dp),
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(106.dp)
                                            .clip(coverShape)
                                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.16f))
                                            .yumaCoverBorder(coverShape, tokens),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.favorite),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(44.dp),
                                    )
                                    val likedPlayBg = MaterialTheme.colorScheme.primary.copy(alpha = 1f)
                                    val likedPlayFg = if (tokens.pixelCornersEnabled) rememberYumaPixelOnColor(likedPlayBg) else MaterialTheme.colorScheme.onPrimary
                                    Box(
                                        modifier =
                                            Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(6.dp)
                                                .size(28.dp)
                                                .yumaClickable { onPlaySpotifyLiked() }
                                                .then(
                                                    if (tokens.pixelCornersEnabled) {
                                                        Modifier.yumaPixelSurface(
                                                            backgroundColor = likedPlayBg,
                                                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                                                alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                                                            ),
                                                            borderWidth = tokens.borderWidthDp.dp,
                                                            cornerRadiusDp = (tokens.cornerRadiusDp * 0.6f).coerceAtMost(8f),
                                                            tokens = tokens,
                                                        )
                                                    } else {
                                                        Modifier
                                                            .clip(playShape)
                                                            .background(MaterialTheme.colorScheme.primary)
                                                    },
                                                ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.play),
                                            contentDescription = stringResource(R.string.play),
                                            tint = likedPlayFg,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.spotify_liked_songs),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = pluralStringResource(R.plurals.n_track, likedSongsTotal, likedSongsTotal),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    items(
                        items = visibleSpotifyPlaylists.take(8),
                        key = { playlist -> "spotify_playlist_${playlist.id}" },
                        contentType = { "library_spotify_playlist" },
                    ) { playlist ->
                        SpotifyPlaylistCompactCard(
                            playlist = playlist,
                            onClick = { onOpenSpotifyPlaylist(playlist) },
                        )
                    }

                    item {
                        Column(
                            modifier =
                                Modifier
                                    .width(130.dp)
                                    .height(168.dp)
                                    .yumaClickable(
                                        pressedScale = SettingsAnimations.PressScale,
                                        onClick = onSeeAll,
                                    )
                                    .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
                                    .yumaGlassCard(
                                        shape = cardShape,
                                        position = YumaSegmentPosition.Single,
                                    )
                                    .clip(cardShape),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(56.dp)
                                        .clip(moreIconShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.expand_more),
                                    contentDescription = stringResource(R.string.more_playlists_desc),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(SettingsDimensions.SectionSpacing))
                            Text(
                                text = stringResource(R.string.more_label),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}
