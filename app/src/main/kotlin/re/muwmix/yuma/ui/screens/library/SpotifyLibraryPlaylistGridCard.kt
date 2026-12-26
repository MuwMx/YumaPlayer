/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import re.muwmix.yuma.spotify.SpotifyMapper
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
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

@Composable
fun SpotifyLibraryPlaylistGridCard(
    playlist: SpotifyPlaylist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val cardRadius = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
    val cardShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = cardRadius)
    val coverRadius = (tokens.cornerRadiusDp * (SettingsDimensions.LibrarySmallRadius.value / 16f)).coerceAtMost(32f)
    val coverShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = coverRadius)
    val playButtonShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = 16f)
    val thumbnailUrl = remember(playlist) { SpotifyMapper.getPlaylistThumbnail(playlist) }
    val coverSizePx = remember(density) { with(density) { 160.dp.roundToPx().coerceIn(160, 360) } }
    val imageRequest = remember(context, thumbnailUrl, coverSizePx) {
        ImageRequest.Builder(context)
            .data(thumbnailUrl?.resize(coverSizePx, coverSizePx))
            .size(coverSizePx, coverSizePx)
            .allowHardware(true)
            .build()
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .containerTransformSource(
                    key = "playlist-${playlist.id}",
                    cornerRadius = cardRadius.dp,
                    coverUrl = thumbnailUrl,
                )
                .yumaClickable(
                    pressedScale = SettingsAnimations.PressScale,
                    onLongClick = onLongClick,
                    onClick = onClick,
                )
                .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
                .yumaGlassCard(
                    shape = cardShape,
                    backgroundColor = yumaColors.glassBackground,
                    borderColor = yumaColors.glassBorder,
                    position = YumaSegmentPosition.Single,
                )
                .clip(cardShape)
                .padding(tokens.cardPaddingDp.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(coverShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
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
                        .padding(8.dp)
                        .size(32.dp)
                        .yumaClickable(onClick = onPlay)
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier.yumaPixelSurface(
                                    backgroundColor = playBg,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                        alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                                    ),
                                    borderWidth = tokens.borderWidthDp.dp,
                                    cornerRadiusDp = (tokens.cornerRadiusDp * 0.7f).coerceAtMost(10f),
                                    tokens = tokens,
                                )
                            } else {
                                Modifier
                                    .clip(playButtonShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            },
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.play),
                    contentDescription = stringResource(R.string.play),
                    tint = playFg,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = playlist.name,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        val trackCount = playlist.tracks?.total ?: 0
        Text(
            text = pluralStringResource(R.plurals.n_track, trackCount, trackCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalAccentFontFamily.current,
        )
    }
}
