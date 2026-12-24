/*
 * ArchiveTune (2026)
 * Â© Rukamori â€” github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package re.muwmix.yuma.ui.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import re.muwmix.yuma.R
import re.muwmix.yuma.search.SearchDiscoveryUiModel
import re.muwmix.yuma.ui.component.RevealSeenState
import re.muwmix.yuma.ui.component.YumaSegmentedControl
import re.muwmix.yuma.ui.component.revealOnAppear
import re.muwmix.yuma.ui.navigation.buildYouTubeBrowseRoute
import re.muwmix.yuma.ui.screens.moodandgenres.MoodAndGenresButton
import re.muwmix.yuma.ui.screens.moodandgenres.deriveMoodAndGenresKeys
import re.muwmix.yuma.ui.settings.SettingsDimensions

@Composable
internal fun SearchDiscoveryTabs(
    selectedTab: SearchDiscoveryTab,
    onTabSelected: (SearchDiscoveryTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = remember { SearchDiscoveryTab.entries }
    YumaSegmentedControl(
        items = tabs,
        selectedItem = selectedTab,
        onSelect = onTabSelected,
        label = { tab ->
            stringResource(
                when (tab) {
                    SearchDiscoveryTab.EXPLORE -> R.string.explore
                    SearchDiscoveryTab.SUGGESTIONS -> R.string.suggestions
                },
            )
        },
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    horizontal = SettingsDimensions.ScreenHorizontalPadding,
                    vertical = SettingsDimensions.SpaceS,
                ),
    )
}

private const val MoodAndGenresColumns = 2
private val MoodAndGenresGridHorizontalPadding = 12.dp
private val MoodAndGenresGridVerticalPadding = 5.dp
private val MoodAndGenresGridSpacing = 10.dp

internal fun LazyListScope.searchMoodAndGenresGrid(
    data: SearchDiscoveryUiModel,
    navController: NavController,
    revealSeenState: RevealSeenState,
    onDismiss: () -> Unit = {},
) {
    if (data.moodAndGenres.isEmpty()) return

    val rows = data.moodAndGenres.chunked(MoodAndGenresColumns)
    val itemKeys = deriveMoodAndGenresKeys(data.moodAndGenres)

    itemsIndexed(
        items = rows,
        key = { rowIndex, _ -> itemKeys[rowIndex * MoodAndGenresColumns] },
        contentType = { _, _ -> "mood_genres_row" },
    ) { rowIndex, rowItems ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(MoodAndGenresGridSpacing),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = MoodAndGenresGridHorizontalPadding,
                        vertical = MoodAndGenresGridVerticalPadding,
                    ),
        ) {
            rowItems.forEachIndexed { columnIndex, item ->
                val index = rowIndex * MoodAndGenresColumns + columnIndex
                MoodAndGenresButton(
                    title = item.title,
                    stripeColor = item.stripeColor,
                    endpoint = item.endpoint,
                    onClick = {
                        item.endpoint.browseId.takeIf { it.isNotBlank() }?.let { browseId ->
                            navController.navigate(buildYouTubeBrowseRoute(browseId, item.endpoint.params))
                            onDismiss()
                        }
                    },
                    modifier =
                        Modifier
                            .weight(1f)
                            .revealOnAppear(
                                key = "search_mood_${item.title}_$index",
                                seenState = revealSeenState,
                                delayMillis = minOf(index, 4) * 60,
                            ),
                )
            }
            if (rowItems.size < MoodAndGenresColumns) {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

internal val SuggestedSongGroupHorizontalPadding = 12.dp
internal val SuggestedSongGroupVerticalPadding = 2.dp
