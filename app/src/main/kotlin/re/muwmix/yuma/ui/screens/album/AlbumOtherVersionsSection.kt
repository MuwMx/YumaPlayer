/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.album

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
import androidx.compose.foundation.lazy.itemsIndexed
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
import re.muwmix.yuma.R
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.ui.component.NavigationTitle
import re.muwmix.yuma.ui.component.RevealSeenState
import re.muwmix.yuma.ui.component.revealOnAppear
import re.muwmix.yuma.ui.screens.album.AlbumUiState
import re.muwmix.yuma.ui.component.YouTubeGridItem
import re.muwmix.yuma.ui.component.shimmer.ButtonPlaceholder
import re.muwmix.yuma.ui.component.shimmer.ListItemPlaceHolder
import re.muwmix.yuma.ui.component.shimmer.ShimmerHost
import re.muwmix.yuma.ui.component.shimmer.TextPlaceholder
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.screens.home.HomeLayoutConfig
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable

@OptIn(ExperimentalFoundationApi::class)
fun LazyListScope.albumOtherVersionsSection(
    otherVersions: List<AlbumItem>,
    activeAlbumId: String?,
    isPlaying: Boolean,
    coroutineScope: CoroutineScope,
    onAlbumClick: (String) -> Unit,
    onAlbumLongClick: (AlbumItem) -> Unit,
    revealSeenState: RevealSeenState,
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
                    itemsIndexed(
                        items = otherVersions.distinctBy { it.id },
                        key = { _, it -> it.id },
                    ) { index, item ->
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
                                    .revealOnAppear(
                                        key = "album_other_version_${item.id}_$index",
                                        seenState = revealSeenState,
                                        delayMillis = minOf(index, 4) * 60,
                                    )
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
    val tokens = LocalYumaDesignTokens.current
    val coverShape = rememberYumaCardShape(tokens, radiusOverrideDp = 16f)
    val actionShape = rememberYumaCardShape(tokens, radiusOverrideDp = 24f)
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
                        .clip(coverShape)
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
                            .clip(actionShape)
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
                            .clip(actionShape)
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
