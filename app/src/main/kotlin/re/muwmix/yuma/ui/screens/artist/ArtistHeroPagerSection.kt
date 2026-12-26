/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.artist

import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.WatchEndpoint
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.innertube.pages.ArtistPage
import re.muwmix.yuma.innertube.pages.ArtistSectionLayout
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.settings.SettingsDimensions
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ArtistHeroPagerSection(
    artistPage: ArtistPage?,
    artistName: String?,
    playerConnection: PlayerConnection,
    onAboutClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestRelease = remember(artistPage) { findArtistLatestRelease(artistPage) }
    val description = artistPage?.description?.takeIf { it.isNotBlank() }
    val pageCount = (if (latestRelease != null) 1 else 0) + (if (description != null) 1 else 0)
    if (pageCount == 0) return

    val resolvedArtistName = artistName ?: stringResource(R.string.unknown_artist)
    val playLabel = stringResource(R.string.play)

    key(pageCount) {
        val pagerState = rememberPagerState(pageCount = { pageCount })

        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            contentPadding = PaddingValues(start = 20.dp, end = if (pageCount == 2) 44.dp else 20.dp),
            key = { page ->
                if (latestRelease != null && page == 0) {
                    "artist_latest_${latestRelease.id}"
                } else {
                    "artist_about"
                }
            },
            modifier =
                modifier
                    .fillMaxWidth()
                    .padding(top = SettingsDimensions.SpaceM)
                    .height(98.dp),
        ) { page ->
            if (latestRelease != null && page == 0) {
                val onPlayLatestRelease = {
                    when (val item = latestRelease) {
                        is SongItem -> {
                            playerConnection.playQueue(
                                YouTubeQueue(
                                    item.endpoint ?: WatchEndpoint(videoId = item.id),
                                    item.toMediaMetadata(),
                                ),
                            )
                        }
                        is AlbumItem -> {
                            playerConnection.playQueue(
                                YouTubeQueue(
                                    WatchEndpoint(playlistId = item.playlistId),
                                ),
                            )
                        }
                        else -> Unit
                    }
                }
                ArtistLatestReleaseCard(
                    item = latestRelease,
                    artistName = resolvedArtistName,
                    playLabel = playLabel,
                    onPlay = onPlayLatestRelease,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (description != null) {
                ArtistAboutPreviewCard(
                    description = description,
                    artistName = resolvedArtistName,
                    onClick = onAboutClick,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun ArtistLatestReleaseCard(
    item: YTItem,
    artistName: String,
    playLabel: String,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shape = rememberYumaCardShape(tokens, radiusOverrideDp = SettingsDimensions.SegmentedCornerLarge.value)
    val coverShape = rememberYumaCardShape(tokens, radiusOverrideDp = SettingsDimensions.LibraryCardRadius.value)
    val playRadiusDp = 20f
    val playShape = rememberYumaCardShape(tokens, radiusOverrideDp = playRadiusDp)
    val subtitle =
        when (item) {
            is AlbumItem -> listOfNotNull(artistName, item.year?.toString()).joinToString(" • ")
            is SongItem -> item.artists.joinToString { it.name }.ifBlank { artistName }
            else -> artistName
        }

    Row(
        modifier =
            modifier
                .yumaClickable(pressedScale = 0.98f, onClick = onPlay)
                .yumaHardShadow(shape = shape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor = yumaColors.artworkGlassBackground,
                    borderColor = yumaColors.artworkGlassBorder,
                )
                .clip(shape)
                .padding(12.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = "${item.title}, $playLabel"
                    role = Role.Button
                },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(74.dp)
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier.yumaCoverBorder(
                                shape = coverShape,
                                tokens = tokens,
                                useTrueClip = true,
                            )
                        } else {
                            Modifier
                                .clip(coverShape)
                                .yumaCoverBorder(shape = coverShape, tokens = tokens)
                        },
                    ),
        ) {
            item.thumbnail?.takeIf { it.isNotBlank() }?.let { thumbnailUrl ->
                AsyncImage(
                    model = thumbnailUrl.resize(216, 216, smartCrop = false),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.new_releases),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .yumaHardShadow(shape = playShape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = MaterialTheme.colorScheme.primary,
                                borderColor =
                                    MaterialTheme.colorScheme.outlineVariant.copy(
                                        alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                                    ),
                                borderWidth = tokens.borderWidthDp.dp,
                                cornerRadiusDp = playRadiusDp,
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(playShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .then(
                                    if (tokens.hardShadowEnabled) {
                                        Modifier.yumaCoverBorder(shape = playShape, tokens = tokens)
                                    } else {
                                        Modifier
                                    },
                                )
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            val playTint = if (tokens.pixelCornersEnabled) {
                rememberYumaPixelOnColor(MaterialTheme.colorScheme.primary)
            } else {
                MaterialTheme.colorScheme.onPrimary
            }
            Icon(
                painter = painterResource(R.drawable.play),
                contentDescription = null,
                tint = playTint,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun ArtistAboutPreviewCard(
    description: String,
    artistName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shape = rememberYumaCardShape(tokens, radiusOverrideDp = SettingsDimensions.SegmentedCornerLarge.value)
    val aboutTitle = "${stringResource(R.string.about)} $artistName"

    Column(
        modifier =
            modifier
                .yumaClickable(pressedScale = 0.98f, onClick = onClick)
                .yumaHardShadow(shape = shape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor = yumaColors.artworkGlassBackground,
                    borderColor = yumaColors.artworkGlassBorder,
                )
                .clip(shape)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = aboutTitle
                    role = Role.Button
                },
    ) {
        Text(
            text = aboutTitle,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ArtistAboutSection(
    description: String,
    artistName: String?,
    modifier: Modifier = Modifier,
) {
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shape = rememberYumaCardShape(tokens, radiusOverrideDp = SettingsDimensions.SegmentedCornerLarge.value)
    val resolvedArtistName = artistName ?: stringResource(R.string.unknown_artist)
    val aboutTitle = "${stringResource(R.string.about)} $resolvedArtistName"

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .yumaHardShadow(shape = shape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor = yumaColors.glassBackground,
                    borderColor = yumaColors.glassBorder,
                    position = YumaSegmentPosition.Single,
                )
                .clip(shape)
                .padding(16.dp),
    ) {
        Text(
            text = aboutTitle,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

internal fun findArtistLatestRelease(artistPage: ArtistPage?): YTItem? {
    val sections = artistPage?.sections.orEmpty()
    val latestSectionItem =
        sections
            .firstOrNull { section ->
                section.title.contains("latest", ignoreCase = true) ||
                    section.title.contains("new release", ignoreCase = true)
            }?.items
            ?.firstOrNull()
    if (latestSectionItem != null) return latestSectionItem

    val items = sections.asSequence().flatMap { it.items.asSequence() }
    return items.firstOrNull { it is AlbumItem } ?: items.firstOrNull { it is SongItem }
}

internal fun artistAboutItemIndex(
    artistPage: ArtistPage?,
    showLocal: Boolean,
    librarySongs: List<Song>,
    libraryAlbums: List<Album>,
    hideExplicit: Boolean,
): Int {
    // Index 0 is the hero header, index 1 is the separate hero pager item.
    var index = 2

    if (showLocal) {
        if (librarySongs.isNotEmpty()) {
            index += 1
            val filteredLibrarySongs =
                if (hideExplicit) {
                    librarySongs.filter { !it.song.explicit }
                } else {
                    librarySongs
                }
            index += minOf(filteredLibrarySongs.size, 5)
            if (filteredLibrarySongs.size > 5) index += 1
        }
        if (libraryAlbums.isNotEmpty()) {
            index += 2
        }
    } else {
        artistPage?.sections?.forEach { section ->
            if (section.items.isNotEmpty()) index += 1
            if (section.layout == ArtistSectionLayout.LIST && section.items.all { it is SongItem }) {
                index += section.items.distinctBy { it.id }.size
            } else {
                index += 1
            }
        }
    }

    return index
}
