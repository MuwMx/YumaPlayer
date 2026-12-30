/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.SearchHistory
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaSegmentPosition

internal fun LazyListScope.onlineSearchSuggestions(
    history: List<SearchHistory>,
    suggestions: List<String>,
    pureBlack: Boolean,
    onSearch: (String) -> Unit,
    onDismiss: () -> Unit,
    onDeleteHistory: (SearchHistory) -> Unit,
    onQueryChange: (TextFieldValue) -> Unit,
    revealSeen: RevealSeenState,
    compactHistory: Boolean = false,
) {
    if (history.isNotEmpty()) {
        item(
            key = "history_header",
            contentType = "section_header",
        ) {
            SearchSectionHeader(
                title = stringResource(R.string.search_history),
                pureBlack = pureBlack,
                modifier =
                    Modifier
                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                        .yumaPillMorphIn(
                            key = "history_header",
                            seenState = revealSeen,
                            cascade = true,
                        ),
            )
        }

        if (compactHistory) {
            item(
                key = "history_compact",
                contentType = "history_compact",
            ) {
                RecentQueriesRow(
                    queries = history.take(SearchRecentQueriesLimit),
                    onQueryClick = { query ->
                        onSearch(query)
                        onDismiss()
                    },
                    modifier =
                        Modifier
                            .animateItem(fadeInSpec = null, fadeOutSpec = null)
                            .yumaPillMorphIn(
                                key = "history_compact",
                                seenState = revealSeen,
                                cascade = true,
                            ),
                )
            }
        } else {
            itemsIndexed(
                items = history,
                key = { _, historyItem -> "history_${historyItem.query}" },
                contentType = { _, _ -> "history" },
            ) { index, historyItem ->
                val position =
                    remember(index, history.size) {
                        yumaSegmentPosition(index, history.size)
                    }
                SuggestionItem(
                    query = historyItem.query,
                    online = false,
                    onClick = {
                        onSearch(historyItem.query)
                        onDismiss()
                    },
                    onDelete = {
                        onDeleteHistory(historyItem)
                    },
                    onFillTextField = {
                        onQueryChange(TextFieldValue(historyItem.query, TextRange(historyItem.query.length)))
                    },
                    position = position,
                    modifier =
                        Modifier
                            .animateItem(fadeInSpec = null, fadeOutSpec = null)
                            .yumaPillMorphIn(
                                key = "history_${historyItem.query}",
                                seenState = revealSeen,
                                cascade = true,
                            ),
                    pureBlack = pureBlack,
                )
            }
        }
    }

    if (suggestions.isNotEmpty()) {
        item(
            key = "suggestions_header",
            contentType = "section_header",
        ) {
            SearchSectionHeader(
                title = stringResource(R.string.suggestions),
                pureBlack = pureBlack,
                modifier =
                    Modifier
                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                        .yumaPillMorphIn(
                            key = "suggestions_header",
                            seenState = revealSeen,
                            cascade = true,
                        ),
            )
        }

        itemsIndexed(
            items = suggestions,
            key = { _, suggestion -> "suggestion_$suggestion" },
            contentType = { _, _ -> "suggestion" },
        ) { index, suggestion ->
            val position =
                remember(index, suggestions.size) {
                    yumaSegmentPosition(index, suggestions.size)
                }
            SuggestionItem(
                query = suggestion,
                online = true,
                onClick = {
                    onSearch(suggestion)
                    onDismiss()
                },
                onFillTextField = {
                    onQueryChange(TextFieldValue(suggestion, TextRange(suggestion.length)))
                },
                position = position,
                modifier =
                    Modifier
                        .animateItem(fadeInSpec = null, fadeOutSpec = null)
                        .yumaPillMorphIn(
                            key = "suggestion_$suggestion",
                            seenState = revealSeen,
                            cascade = true,
                        ),
                pureBlack = pureBlack,
            )
        }
    }
}

@Composable
fun SuggestionItem(
    modifier: Modifier = Modifier,
    query: String,
    online: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit = {},
    onFillTextField: () -> Unit,
    pureBlack: Boolean,
    position: YumaSegmentPosition = YumaSegmentPosition.Single,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val itemShape = segmentedSearchItemShape(position)
    val iconShape = rememberYumaCardShape(tokens, radiusOverrideDp = SettingsDimensions.SegmentedCornerSmall.value)
    val bgScale = if (tokens.bgEffectAlpha != 0.12f) tokens.bgEffectAlpha / 0.12f else 1f
    val iconContainerColor =
        if (pureBlack) {
            Color.White.copy(alpha = (0.08f * bgScale).coerceIn(0f, 0.95f))
        } else {
            colors.glassBackground.copy(alpha = (colors.glassBackground.alpha * bgScale).coerceIn(0f, 0.95f))
        }

    val iconTint =
        if (pureBlack) {
            Color.White.copy(alpha = 0.78f)
        } else {
            colors.textSecondary
        }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
                .padding(end = shadowPad, bottom = shadowPad)
                .yumaClickable(onClick = onClick)
                .yumaHardShadow(
                    shape = itemShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                    segmentPosition = position,
                )
                .yumaGlassCard(
                    shape = itemShape,
                    position = position,
                )
                .then(if (tokens.pixelCornersEnabled) Modifier else Modifier.clip(itemShape))
                .heightIn(min = SearchRowMinHeight)
                .padding(start = SettingsDimensions.SpaceM, end = SettingsDimensions.SpaceXS, top = SettingsDimensions.SpaceS, bottom = SettingsDimensions.SpaceS),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(40.dp)
                    .background(
                        color = iconContainerColor,
                        shape = iconShape,
                    ),
        ) {
            Icon(
                painterResource(if (online) R.drawable.ic_search else R.drawable.history),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
        }

        Spacer(Modifier.width(14.dp))

        Text(
            text = query,
            style = MaterialTheme.typography.bodyLarge,
            color = if (pureBlack) Color.White.copy(alpha = 0.92f) else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (!online) {
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.close),
                    contentDescription = stringResource(R.string.remove_from_history),
                    tint =
                        if (pureBlack) {
                            Color.White.copy(alpha = 0.62f)
                        } else {
                            colors.textSecondary
                        },
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        IconButton(onClick = onFillTextField) {
            Icon(
                painter = painterResource(R.drawable.arrow_top_left),
                contentDescription = stringResource(R.string.search),
                tint =
                    if (pureBlack) {
                        Color.White.copy(alpha = 0.62f)
                    } else {
                        colors.textSecondary
                    },
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun RecentQueriesRow(
    queries: List<SearchHistory>,
    onQueryClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onDelete: ((SearchHistory) -> Unit)? = null,
) {
    val scrollState = rememberScrollState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceS),
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding, vertical = 2.dp),
    ) {
        queries.forEach { historyItem ->
            YumaChip(
                label = historyItem.query,
                selected = false,
                onClick = { onQueryClick(historyItem.query) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.history),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                trailingIcon =
                    if (onDelete != null) {
                        {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier =
                                    Modifier
                                        .size(20.dp)
                                        .yumaClickable(onClick = { onDelete(historyItem) }),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.close),
                                    contentDescription = stringResource(R.string.remove_from_history),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    } else {
                        null
                    },
                modifier = Modifier.widthIn(max = 200.dp),
            )
        }
    }
}

private val SearchRowMinHeight = 64.dp
