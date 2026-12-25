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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import re.muwmix.yuma.R
import re.muwmix.yuma.spotify.SpotifyMapper
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow

@Composable
internal fun SpotifyPlaylistCompactCard(
    playlist: SpotifyPlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbnailUrl = remember(playlist) { SpotifyMapper.getPlaylistThumbnail(playlist) }
    val tokens = LocalYumaDesignTokens.current
    val cardRadius = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
    val cardShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = cardRadius)
    val coverRadius = (tokens.cornerRadiusDp * (SettingsDimensions.LibrarySmallRadius.value / 16f)).coerceAtMost(32f)
    val coverShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = coverRadius)
    val badgeShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = 14f)

    Column(
        modifier =
            modifier
                .width(130.dp)
                .containerTransformSource(
                    key = "playlist-${playlist.id}",
                    cornerRadius = cardRadius.dp,
                    coverUrl = thumbnailUrl,
                )
                .yumaClickable(
                    pressedScale = SettingsAnimations.PressScale,
                    onClick = onClick,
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
                model = thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(badgeShape)
                        .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.spotify_icon),
                    contentDescription = stringResource(R.string.spotify_account),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = playlist.name,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground,
        )
        val trackCount = playlist.tracks?.total ?: 0
        Text(
            text = pluralStringResource(R.plurals.n_track, trackCount, trackCount),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = LocalAccentFontFamily.current,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
        )
    }
}
