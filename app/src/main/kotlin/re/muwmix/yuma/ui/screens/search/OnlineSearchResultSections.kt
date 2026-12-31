/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.ListThumbnailSize
import re.muwmix.yuma.constants.YumaThumbnailCornerRadius
import re.muwmix.yuma.innertube.pages.SearchSummary
import re.muwmix.yuma.spotify.SpotifyMapper
import re.muwmix.yuma.spotify.models.SpotifyAlbum
import re.muwmix.yuma.spotify.models.SpotifyArtist
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.spotify.models.SpotifyTrack
import re.muwmix.yuma.ui.component.ItemExplicitBadge
import re.muwmix.yuma.ui.component.ItemSpotifySourceBadge
import re.muwmix.yuma.ui.component.ItemThumbnail
import re.muwmix.yuma.ui.component.ListItem
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.component.YumaEmptyState
import re.muwmix.yuma.ui.component.YumaLoadingMascot
import re.muwmix.yuma.ui.component.YumaMood
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaCombinedClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.utils.joinByBullet
import re.muwmix.yuma.utils.makeTimeString

@Composable
internal fun OnlineSearchSectionHeader(
    summary: SearchSummary,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier.padding(
                horizontal = SettingsDimensions.ScreenHorizontalPadding,
                vertical = SettingsDimensions.SpaceM,
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text =
                when {
                    summary.isTopResults -> stringResource(R.string.top_results)
                    summary.title.isBlank() -> stringResource(R.string.search_section_other)
                    else -> summary.title
                },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun OnlineSearchLoadingBlock() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        YumaLoadingMascot(size = 56.dp)
    }
}

@Composable
internal fun OnlineSearchEmptyBlock() {
    YumaEmptyState(
        title = stringResource(R.string.no_results_found),
        mood = YumaMood.Search,
        useAnimatedMascot = true,
    )
}

@Composable
internal fun OnlineSearchErrorBlock(
    error: SearchLoadError,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    YumaEmptyState(
        title =
            when (error) {
                SearchLoadError.OFFLINE -> stringResource(R.string.error_no_internet)
                SearchLoadError.AUTH_REQUIRED -> stringResource(R.string.error_youtube_auth_required)
                SearchLoadError.FAILED -> stringResource(R.string.error_unknown)
            },
        mood =
            when (error) {
                SearchLoadError.OFFLINE -> YumaMood.NoInternet
                SearchLoadError.AUTH_REQUIRED -> YumaMood.Oops
                SearchLoadError.FAILED -> YumaMood.Oops
            },
        modifier = modifier,
        action = {
            YumaButton(
                onClick = onRetry,
                variant = YumaButtonVariant.Primary,
            ) {
                Text(stringResource(R.string.retry))
            }
        },
    )
}

@Composable
internal fun SpotifySearchTrackRow(
    track: SpotifyTrack,
    isActive: Boolean,
    isPlaying: Boolean,
    position: YumaSegmentPosition = YumaSegmentPosition.Single,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = segmentedSearchItemShape(position)
    val thumbShape = rememberYumaCardShape(tokens, radiusOverrideDp = YumaThumbnailCornerRadius.value)
    val subtitle =
        joinByBullet(
            track.artists.joinToString { it.name },
            makeTimeString(track.durationMs.toLong(), context),
        )
    ListItem(
        title = track.name,
        subtitle = subtitle,
        badges = {
            ItemSpotifySourceBadge()
            if (track.explicit) ItemExplicitBadge()
        },
        thumbnailContent = {
            ItemThumbnail(
                thumbnailUrl = SpotifyMapper.getTrackThumbnailMedium(track),
                isActive = isActive,
                isPlaying = isPlaying,
                shape = thumbShape,
                modifier = Modifier
                    .size(ListThumbnailSize)
                    .yumaCoverBorder(shape = thumbShape, tokens = tokens),
            )
        },
        trailingContent = {
            IconButton(onClick = onMenuClick) {
                Icon(
                    painter = painterResource(R.drawable.more_vert),
                    contentDescription = null,
                )
            }
        },
        modifier =
            modifier
                .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
                .padding(end = shadowPad, bottom = shadowPad)
                .yumaCombinedClickable(
                    onClick = onClick,
                    onLongClick = onMenuClick,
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
                    position = position,
                )
                .clip(shape),
    )
}

@Composable
internal fun SpotifySearchAlbumRow(
    album: SpotifyAlbum,
    position: YumaSegmentPosition = YumaSegmentPosition.Single,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = segmentedSearchItemShape(position)
    val thumbShape = rememberYumaCardShape(tokens, radiusOverrideDp = YumaThumbnailCornerRadius.value)
    val thumbnailUrl = SpotifyMapper.getAlbumThumbnail(album)
    ListItem(
        title = album.name,
        subtitle = joinByBullet(album.artists.joinToString { it.name }, album.releaseDate?.take(4)),
        badges = {
            ItemSpotifySourceBadge()
        },
        thumbnailContent = {
            ItemThumbnail(
                thumbnailUrl = thumbnailUrl,
                isActive = false,
                isPlaying = false,
                shape = thumbShape,
                modifier = Modifier
                    .size(ListThumbnailSize)
                    .yumaCoverBorder(shape = thumbShape, tokens = tokens),
            )
        },
        trailingContent = {
            IconButton(onClick = onMenuClick) {
                Icon(
                    painter = painterResource(R.drawable.more_vert),
                    contentDescription = null,
                )
            }
        },
        modifier =
            modifier
                .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
                .padding(end = shadowPad, bottom = shadowPad)
                .containerTransformSource(
                    key = "spotify_album-${album.id}",
                    coverUrl = thumbnailUrl,
                )
                .yumaCombinedClickable(
                    onClick = onClick,
                    onLongClick = onMenuClick,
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
                    position = position,
                )
                .clip(shape),
    )
}

@Composable
internal fun SpotifySearchArtistRow(
    artist: SpotifyArtist,
    position: YumaSegmentPosition = YumaSegmentPosition.Single,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = segmentedSearchItemShape(position)
    val artistShape = rememberYumaArtistShape(tokens)
    ListItem(
        title = artist.name,
        subtitle = stringResource(R.string.spotify_integration),
        badges = {
            ItemSpotifySourceBadge()
        },
        thumbnailContent = {
            ItemThumbnail(
                thumbnailUrl = SpotifyMapper.getArtistThumbnail(artist),
                isActive = false,
                isPlaying = false,
                shape = artistShape,
                useTrueClip = true,
                modifier = Modifier.size(ListThumbnailSize),
            )
        },
        trailingContent = {
            IconButton(onClick = onMenuClick) {
                Icon(
                    painter = painterResource(R.drawable.more_vert),
                    contentDescription = null,
                )
            }
        },
        modifier =
            modifier
                .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
                .padding(end = shadowPad, bottom = shadowPad)
                .yumaCombinedClickable(
                    onClick = onClick,
                    onLongClick = onMenuClick,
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
                    position = position,
                )
                .clip(shape),
    )
}

@Composable
internal fun SpotifySearchPlaylistRow(
    playlist: SpotifyPlaylist,
    position: YumaSegmentPosition = YumaSegmentPosition.Single,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = segmentedSearchItemShape(position)
    val thumbShape = rememberYumaCardShape(tokens, radiusOverrideDp = YumaThumbnailCornerRadius.value)
    val thumbnailUrl = SpotifyMapper.getPlaylistThumbnail(playlist)
    val trackCount = playlist.tracks?.total ?: 0
    val countText = if (trackCount > 0) pluralStringResource(R.plurals.n_track, trackCount, trackCount) else null
    ListItem(
        title = playlist.name,
        subtitle = joinByBullet(playlist.owner?.displayName, countText),
        badges = {
            ItemSpotifySourceBadge()
        },
        thumbnailContent = {
            ItemThumbnail(
                thumbnailUrl = thumbnailUrl,
                isActive = false,
                isPlaying = false,
                shape = thumbShape,
                modifier = Modifier
                    .size(ListThumbnailSize)
                    .yumaCoverBorder(shape = thumbShape, tokens = tokens),
            )
        },
        trailingContent = {
            IconButton(onClick = onMenuClick) {
                Icon(
                    painter = painterResource(R.drawable.more_vert),
                    contentDescription = null,
                )
            }
        },
        modifier =
            modifier
                .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
                .padding(end = shadowPad, bottom = shadowPad)
                .containerTransformSource(
                    key = "spotify_playlist-${playlist.id}",
                    coverUrl = thumbnailUrl,
                )
                .yumaCombinedClickable(
                    onClick = onClick,
                    onLongClick = onMenuClick,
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
                    position = position,
                )
                .clip(shape),
    )
}
