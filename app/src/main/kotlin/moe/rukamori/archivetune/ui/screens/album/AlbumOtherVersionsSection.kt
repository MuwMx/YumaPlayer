/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.album

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.valentinilk.shimmer.shimmer
import kotlinx.coroutines.CoroutineScope
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.innertube.models.AlbumItem
import moe.rukamori.archivetune.ui.component.NavigationTitle
import moe.rukamori.archivetune.ui.screens.album.AlbumUiState
import moe.rukamori.archivetune.ui.component.YouTubeGridItem
import moe.rukamori.archivetune.ui.component.shimmer.ButtonPlaceholder
import moe.rukamori.archivetune.ui.component.shimmer.ListItemPlaceHolder
import moe.rukamori.archivetune.ui.component.shimmer.ShimmerHost
import moe.rukamori.archivetune.ui.component.shimmer.TextPlaceholder
import moe.rukamori.archivetune.ui.navigation.containerTransformSource
import moe.rukamori.archivetune.ui.screens.home.HomeLayoutConfig
import moe.rukamori.archivetune.ui.theme.yumaClickable

@OptIn(ExperimentalFoundationApi::class)
fun LazyListScope.albumOtherVersionsSection(
    otherVersions: List<AlbumItem>,
    activeAlbumId: String?,
    isPlaying: Boolean,
    coroutineScope: CoroutineScope,
    onAlbumClick: (String) -> Unit,
    onAlbumLongClick: (AlbumItem) -> Unit,
) {
    if (otherVersions.isNotEmpty()) {
        item(key = ALBUM_KEY_OTHER_VERSIONS_HEADER, contentType = CONTENT_TYPE_ALBUM_OTHER_VERSIONS_HEADER) {
            NavigationTitle(
                title = stringResource(R.string.other_versions),
            )
        }
        item(key = ALBUM_KEY_OTHER_VERSIONS_LIST, contentType = CONTENT_TYPE_ALBUM_OTHER_VERSIONS_LIST) {
            BoxWithConstraints {
                val cardWidth = HomeLayoutConfig.cardWidth(maxWidth)

                LazyRow(
                    contentPadding = PaddingValues(horizontal = HomeLayoutConfig.shelfHorizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(HomeLayoutConfig.shelfSpacing),
                ) {
                    items(
                        items = otherVersions.distinctBy { it.id },
                        key = { it.id },
                    ) { item ->
                        val haptic = LocalHapticFeedback.current
                        YouTubeGridItem(
                            item = item,
                            isActive = activeAlbumId == item.id,
                            isPlaying = isPlaying,
                            fillMaxWidth = false,
                            thumbnailRatio = 1f,
                            thumbnailHeight = cardWidth,
                            coroutineScope = coroutineScope,
                            modifier =
                                Modifier
                                    .containerTransformSource(
                                        key = "album-${item.id}",
                                        coverUrl = item.thumbnail,
                                    )
                                    .yumaClickable(
                                        pressedScale = 0.96f,
                                        onClick = { onAlbumClick(item.id) },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onAlbumLongClick(item)
                                        },
                                    ).animateItem(),
                        )
                    }
                }
            }
        }
    }
}
fun LazyListScope.albumStatePlaceholders(
    uiState: AlbumUiState,
    topPadding: Dp,
    onRetry: () -> Unit,
) {
    when (uiState) {
        AlbumUiState.Loading,
        AlbumUiState.Content,
        -> albumShimmerPlaceholder(topPadding)

        AlbumUiState.Empty -> albumEmptyPlaceholder(topPadding)

        is AlbumUiState.Error -> albumErrorPlaceholder(uiState, topPadding, onRetry)
    }
}
fun LazyListScope.albumShimmerPlaceholder(
    topPadding: Dp,
) {
    item(key = ALBUM_KEY_SHIMMER, contentType = CONTENT_TYPE_ALBUM_SHIMMER) {
        AlbumShimmerContent(topPadding = topPadding)
    }
}
fun LazyListScope.albumEmptyPlaceholder(
    topPadding: Dp,
) {
    item(key = ALBUM_KEY_EMPTY, contentType = CONTENT_TYPE_ALBUM_EMPTY) {
        AlbumEmptyContent(topPadding = topPadding)
    }
}
fun LazyListScope.albumErrorPlaceholder(
    state: AlbumUiState.Error,
    topPadding: Dp,
    onRetry: () -> Unit,
) {
    item(key = ALBUM_KEY_ERROR, contentType = CONTENT_TYPE_ALBUM_ERROR) {
        AlbumErrorContent(
            isNotFound = state.isNotFound,
            topPadding = topPadding,
            onRetry = onRetry,
        )
    }
}
@Composable
internal fun AlbumShimmerContent(
    topPadding: Dp,
    modifier: Modifier = Modifier,
) {
    ShimmerHost {
        Column(
            modifier =
                modifier
                    .fillMaxWidth()
                    .padding(top = topPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .padding(top = 8.dp, bottom = 20.dp)
                        .size(240.dp)
                        .shimmer()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.onSurface),
            )

            TextPlaceholder(
                height = 28.dp,
                modifier =
                    Modifier
                        .fillMaxWidth(0.6f)
                        .padding(horizontal = 32.dp),
            )

            Spacer(modifier = Modifier.height(8.dp))

            TextPlaceholder(
                height = 20.dp,
                modifier = Modifier.fillMaxWidth(0.4f),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                repeat(3) {
                    TextPlaceholder(
                        height = 32.dp,
                        modifier = Modifier.width(70.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .shimmer()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface),
                )
                ButtonPlaceholder(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(48.dp),
                )
                ButtonPlaceholder(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(48.dp),
                )
                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .shimmer()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        repeat(6) {
            ListItemPlaceHolder()
        }
    }
}
