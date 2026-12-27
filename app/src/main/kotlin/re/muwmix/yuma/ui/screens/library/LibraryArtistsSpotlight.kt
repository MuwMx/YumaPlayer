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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.screens.library.MostPlayedAlbumUiState
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover

fun LazyListScope.spotlightSection(
    albumUiState: MostPlayedAlbumUiState,
    onOpenAlbum: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
) {
    item(key = "most_played_album_spotlight", contentType = "spotlight") {
        if (albumUiState is MostPlayedAlbumUiState.Success) {
            MostPlayedAlbumSpotlightCard(
                album = albumUiState.album,
                onOpenAlbum = onOpenAlbum,
                onPlayAll = onPlayAll,
                onShuffle = onShuffle,
            )
        }
    }
}

fun LazyListScope.artistsRowSection(
    artists: List<Artist>,
    onOpenArtist: (Artist) -> Unit,
    onSeeAllArtists: () -> Unit,
) {
    if (artists.isNotEmpty()) {
        item(key = "your_artists") {
            val tokens = LocalYumaDesignTokens.current
            val artistShape = rememberYumaArtistShape(tokens)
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
                        text = stringResource(R.string.your_artists),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        fontFamily = LocalAccentFontFamily.current,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .yumaClickable { onSeeAllArtists() }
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
                    items(artists.take(10)) { item ->
                        val artist = item.artist
                        Column(
                            modifier =
                                Modifier
                                    .width(80.dp)
                                    .containerTransformSource(
                                        key = "artist-${artist.id}",
                                        coverUrl = artist.thumbnailUrl,
                                    )
                                    .yumaClickable {
                                        onOpenArtist(item)
                                    },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AsyncImage(
                                model = artist.thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier =
                                    Modifier
                                        .size(72.dp)
                                        .yumaHardShadow(shape = artistShape, enabled = tokens.hardShadowEnabled)
                                        .then(
                                            if (tokens.pixelCornersEnabled) {
                                                Modifier.yumaPixelClippedCover(
                                                    cornerRadiusDp = tokens.artistCornerRadiusDp,
                                                    tokens = tokens,
                                                )
                                            } else {
                                                Modifier
                                                    .clip(artistShape)
                                                    .yumaCoverBorder(artistShape, tokens)
                                            },
                                        ),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    item {
                        Column(
                            modifier =
                                Modifier
                                    .width(80.dp)
                                    .yumaClickable {
                                        onSeeAllArtists()
                                    },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(72.dp)
                                        .yumaHardShadow(shape = artistShape, enabled = tokens.hardShadowEnabled)
                                        .then(
                                            if (tokens.pixelCornersEnabled) {
                                                Modifier
                                                    .yumaPixelClippedCover(
                                                        cornerRadiusDp = tokens.artistCornerRadiusDp,
                                                        tokens = tokens,
                                                    )
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                            } else {
                                                Modifier
                                                    .clip(artistShape)
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                                    .yumaCoverBorder(artistShape, tokens)
                                            },
                                        ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.add),
                                    contentDescription = stringResource(R.string.more_label),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.more_label),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}
