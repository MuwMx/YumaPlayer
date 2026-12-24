// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.google.common.collect.ImmutableList
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.YumaThumbnailCornerRadius
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaSegmentPosition
import re.muwmix.yuma.ui.utils.SnapLayoutInfoProvider as buildSnapLayoutInfoProvider

private const val SearchChartRows = 3
private val SearchChartCardWidth = 300.dp
private val SearchChartThumbnailSize = 48.dp
private val SearchChartCardSpacing = 10.dp
private val SearchChartCardHeight = SettingsDimensions.SegmentedItemMinHeight

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SearchChartsSection(
    items: ImmutableList<YTItem>,
    navController: NavController,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val rows = minOf(SearchChartRows, items.size)
    val gridState = rememberLazyGridState()
    val snapLayoutInfoProvider = remember(gridState) { buildSnapLayoutInfoProvider(lazyGridState = gridState) }
    val playerConnection = LocalPlayerConnection.current

    SearchChartsHeader(modifier = modifier)
    LazyHorizontalGrid(
        rows = GridCells.Fixed(rows),
        state = gridState,
        flingBehavior = rememberSnapFlingBehavior(snapLayoutInfoProvider),
        contentPadding = PaddingValues(horizontal = SettingsDimensions.ScreenHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(SearchChartCardSpacing),
        verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentGap),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(SearchChartCardHeight * rows + SettingsDimensions.SegmentGap * (rows - 1)),
    ) {
        itemsIndexed(
            items = items,
            key = { _, item -> item.id },
            contentType = { _, _ -> "search_chart_item" },
        ) { index, item ->
            val rowIndex = index % rows
            SearchChartCard(
                item = item,
                shape = segmentedShapeForRow(index = rowIndex, count = rows),
                position = yumaSegmentPosition(rowIndex, rows),
                onClick = {
                    when (item) {
                        is SongItem -> {
                            playerConnection?.let { connection ->
                                if (item.id == connection.mediaMetadata.value?.id) {
                                    connection.player.togglePlayPause()
                                } else {
                                    connection.playQueue(YouTubeQueue.radio(item.toMediaMetadata()))
                                }
                            }
                        }

                        is AlbumItem -> navController.navigate("album/${item.id}")

                        is PlaylistItem -> navController.navigate("online_playlist/${item.id}")

                        is ArtistItem -> navController.navigate("artist/${item.id}")
                    }
                },
            )
        }
    }
}

@Composable
private fun SearchChartsHeader(modifier: Modifier = Modifier) {
    val colors = LocalYumaColors.current
    Text(
        text = stringResource(R.string.charts),
        style = MaterialTheme.typography.titleLarge,
        fontFamily = LocalAccentFontFamily.current,
        fontWeight = FontWeight.Bold,
        color = colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = SettingsDimensions.ScreenHorizontalPadding,
                    top = SettingsDimensions.SpaceL,
                    end = SettingsDimensions.ScreenHorizontalPadding,
                    bottom = SettingsDimensions.SpaceS,
                ),
    )
}

@Composable
private fun SearchChartCard(
    item: YTItem,
    shape: Shape,
    position: YumaSegmentPosition,
    onClick: () -> Unit,
) {
    val colors = LocalYumaColors.current
    val cardBackground =
        remember(colors.glassBackground) {
            colors.glassBackground.copy(alpha = (colors.glassBackground.alpha + 0.16f).coerceAtMost(1f))
        }
    val subtitle =
        when (item) {
            is SongItem -> item.artists.joinToString(separator = ", ") { it.name }

            is AlbumItem ->
                item.artists
                    ?.joinToString(separator = ", ") { it.name }
                    ?.takeIf { it.isNotBlank() }
                    ?: item.releaseType.name

            is PlaylistItem -> item.author?.name ?: item.songCountText.orEmpty()

            is ArtistItem ->
                item.subscriberCountText
                    ?: item.monthlyListenerCountText
                    ?: stringResource(R.string.artists)
        }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceM),
        modifier =
            Modifier
                .width(SearchChartCardWidth)
                .height(SearchChartCardHeight)
                .yumaClickable(
                    pressedScale = 0.985f,
                    onClick = onClick,
                )
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor = cardBackground,
                    borderColor = colors.glassBorder,
                    position = position,
                )
                .clip(shape)
                .padding(
                    horizontal = SettingsDimensions.SpaceM,
                    vertical = SettingsDimensions.RowVerticalPadding,
                ),
    ) {
        AsyncImage(
            model = item.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .size(SearchChartThumbnailSize)
                    .clip(RoundedCornerShape(YumaThumbnailCornerRadius))
                    .background(colors.glassBackground),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.RowTextSpacing),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun segmentedShapeForRow(
    index: Int,
    count: Int,
): Shape {
    val large = SettingsDimensions.SegmentedCornerLarge
    val small = SettingsDimensions.SegmentedCornerSmall
    return when {
        count <= 1 -> RoundedCornerShape(large)

        index == 0 -> {
            RoundedCornerShape(
                topStart = large,
                topEnd = large,
                bottomEnd = small,
                bottomStart = small,
            )
        }

        index == count - 1 -> {
            RoundedCornerShape(
                topStart = small,
                topEnd = small,
                bottomEnd = large,
                bottomStart = large,
            )
        }

        else -> RoundedCornerShape(small)
    }
}
