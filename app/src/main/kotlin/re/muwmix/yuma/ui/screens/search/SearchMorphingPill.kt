// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.search

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.OnlineSearchEngine
import re.muwmix.yuma.constants.SearchSource
import re.muwmix.yuma.ui.component.IconButton
import re.muwmix.yuma.ui.component.InputFieldHeight
import re.muwmix.yuma.ui.scaffold.ScaffoldSearchState
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaMotion
import re.muwmix.yuma.ui.theme.drawYumaPixelDynamicBorder
import re.muwmix.yuma.ui.theme.drawYumaPixelDynamicFill
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaPixelSurface

private val SearchPillExpandedTop = 70.dp
private val SearchPillAvatarReserve = 60.dp
private const val SearchPillActiveHighlightAlpha = 0.08f

@Composable
internal fun SearchMorphingPill(
    searchState: ScaffoldSearchState,
    placeholderResId: Int,
    effectiveSearchEngine: OnlineSearchEngine,
    isSpotifyAuthenticated: Boolean,
    collapseProgress: () -> Float,
    activeProgress: () -> Float,
    pureBlack: Boolean,
    onToggleEngine: () -> Unit,
    onVoiceSearch: () -> Unit,
    isSearchResultRoute: Boolean = false,
    onNavigateBack: () -> Unit = {},
    sortMenu: (@Composable () -> Unit)? = null,
) {
    val density = LocalDensity.current
    val travelPx = with(density) { SearchMorphingTravel.toPx() }
    val avatarReservePx = if (isSearchResultRoute) 0f else with(density) { SearchPillAvatarReserve.toPx() }
    val tokens = LocalYumaDesignTokens.current
    val basePillFillColor = if (pureBlack) Color.Black else LocalYumaColors.current.glassBackground
    val pillFillColor = if (!pureBlack && tokens.bgEffectAlpha != 0.12f) {
        basePillFillColor.copy(
            alpha = (basePillFillColor.alpha * (tokens.bgEffectAlpha / 0.12f)).coerceIn(0f, 0.95f),
        )
    } else {
        basePillFillColor
    }
    val highlightColor = MaterialTheme.colorScheme.primary
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val pixelFillColor = (if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainerHigh).copy(alpha = 1f)
    val pixelBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(
        alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
    )
    val pixelTopHighlightColor = Color.White.copy(alpha = if (isDark) 0.10f else 0.22f)
    val pixelRadiusDp = tokens.cornerRadiusDp.coerceAtMost(18f)
    val pillClickModifier =
        if (!searchState.active) {
            Modifier.yumaClickable(onClick = { searchState.onActiveChange(true) })
        } else {
            Modifier
        }
    val trailingShift: () -> Float = remember(collapseProgress, activeProgress, avatarReservePx) {
        {
            -avatarReservePx *
                collapseProgress().coerceIn(0f, 1f) *
                (1f - activeProgress().coerceIn(0f, 1f))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(
                top = SearchPillExpandedTop,
                start = SettingsDimensions.ScreenHorizontalPadding,
                end = SettingsDimensions.ScreenHorizontalPadding,
            )
            .graphicsLayer {
                val p = maxOf(
                    collapseProgress().coerceIn(0f, 1f),
                    activeProgress().coerceIn(0f, 1f),
                )
                translationY = -travelPx * p
            }
            .then(pillClickModifier)
            .height(InputFieldHeight)
            .drawWithContent draw@{
                val collapse = collapseProgress().coerceIn(0f, 1f)
                val active = activeProgress().coerceIn(0f, 1f)
                val currentWidth = (size.width - avatarReservePx * collapse * (1f - active)).coerceAtLeast(0f)
                if (currentWidth > 0f) {
                    if (tokens.pixelCornersEnabled) {
                        val pillSize = Size(currentWidth, size.height)
                        val fillColor = if (active > 0f) {
                            lerp(pixelFillColor, highlightColor, active * SearchPillActiveHighlightAlpha).copy(alpha = 1f)
                        } else {
                            pixelFillColor
                        }
                        drawYumaPixelDynamicFill(
                            color = fillColor,
                            cornerRadiusDp = pixelRadiusDp,
                            stepDp = tokens.pixelStepDp,
                            layoutDirection = layoutDirection,
                            rectSize = pillSize,
                        )
                        drawYumaPixelDynamicBorder(
                            borderColor = pixelBorderColor,
                            borderWidthDp = tokens.borderWidthDp,
                            topHighlightColor = pixelTopHighlightColor,
                            cornerRadiusDp = pixelRadiusDp,
                            stepDp = tokens.pixelStepDp,
                            layoutDirection = layoutDirection,
                            rectSize = pillSize,
                        )
                    } else {
                        val radius = CornerRadius(size.height / 2f)
                        drawRoundRect(
                            color = pillFillColor,
                            topLeft = Offset.Zero,
                            size = Size(currentWidth, size.height),
                            cornerRadius = radius,
                        )
                        if (active > 0f) {
                            drawRoundRect(
                                color = highlightColor.copy(alpha = active * SearchPillActiveHighlightAlpha),
                                topLeft = Offset.Zero,
                                size = Size(currentWidth, size.height),
                                cornerRadius = radius,
                            )
                        }
                        val strokeWidthPx = (tokens.borderWidthDp * 0.7f).dp.toPx()
                        val borderAlphaScale = (tokens.surfaceBorderAlpha / 0.22f).coerceIn(0f, 2f)
                        if (strokeWidthPx > 0f && currentWidth > strokeWidthPx && tokens.surfaceBorderAlpha > 0f) {
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = (SettingsDimensions.GlassBorderTopAlpha * borderAlphaScale).coerceIn(0f, 1f)),
                                        Color.Black.copy(alpha = (SettingsDimensions.GlassBorderBottomAlpha * borderAlphaScale).coerceIn(0f, 1f)),
                                    ),
                                    startY = 0f,
                                    endY = size.height,
                                ),
                                topLeft = Offset(strokeWidthPx / 2f, strokeWidthPx / 2f),
                                size = Size(currentWidth - strokeWidthPx, size.height - strokeWidthPx),
                                cornerRadius = CornerRadius((size.height - strokeWidthPx) / 2f),
                                style = Stroke(strokeWidthPx),
                            )
                        }
                    }
                }
                clipRect(left = 0f, top = 0f, right = currentWidth, bottom = size.height) {
                    this@draw.drawContent()
                }
            },
    ) {
        Crossfade(
            targetState = searchState.active,
            animationSpec = YumaMotion.morphSpec<Float>(),
            label = "SearchMorphingPillContent",
            modifier = Modifier.fillMaxSize(),
        ) { active ->
            if (active) {
                ActiveSearchPillContent(
                    searchState = searchState,
                    placeholderResId = placeholderResId,
                    effectiveSearchEngine = effectiveSearchEngine,
                    isSpotifyAuthenticated = isSpotifyAuthenticated,
                    trailingShift = trailingShift,
                    onToggleEngine = onToggleEngine,
                    onVoiceSearch = onVoiceSearch,
                )
            } else if (isSearchResultRoute) {
                ResultSearchPillContent(
                    searchState = searchState,
                    placeholderResId = placeholderResId,
                    effectiveSearchEngine = effectiveSearchEngine,
                    isSpotifyAuthenticated = isSpotifyAuthenticated,
                    trailingShift = trailingShift,
                    onToggleEngine = onToggleEngine,
                    onNavigateBack = onNavigateBack,
                    sortMenu = sortMenu,
                )
            } else {
                BrowseSearchPillContent(
                    searchSource = searchState.searchSource,
                    effectiveSearchEngine = effectiveSearchEngine,
                    placeholderResId = placeholderResId,
                    trailingShift = trailingShift,
                )
            }
        }
    }
}

@Composable
private fun ResultSearchPillContent(
    searchState: ScaffoldSearchState,
    placeholderResId: Int,
    effectiveSearchEngine: OnlineSearchEngine,
    isSpotifyAuthenticated: Boolean,
    trailingShift: () -> Float,
    onToggleEngine: () -> Unit,
    onNavigateBack: () -> Unit,
    sortMenu: (@Composable () -> Unit)?,
) {
    val hasQuery = searchState.query.text.isNotBlank()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxSize(),
    ) {
        IconButton(
            onClick = onNavigateBack,
            onLongClick = {},
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_right),
                contentDescription = null,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer(scaleX = -1f),
            )
        }
        Text(
            text = if (hasQuery) searchState.query.text else stringResource(placeholderResId),
            style = MaterialTheme.typography.bodyLarge,
            color = if (hasQuery) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer { translationX = trailingShift() },
        ) {
            val canToggleEngine = searchState.searchSource == SearchSource.ONLINE && isSpotifyAuthenticated
            if (canToggleEngine) {
                IconButton(
                    onClick = onToggleEngine,
                    onLongClick = {},
                ) {
                    SearchProviderBadge(
                        searchSource = searchState.searchSource,
                        effectiveSearchEngine = effectiveSearchEngine,
                    )
                }
            } else {
                SearchProviderBadge(
                    searchSource = searchState.searchSource,
                    effectiveSearchEngine = effectiveSearchEngine,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            sortMenu?.invoke()
        }
    }
}

@Composable
private fun BrowseSearchPillContent(
    searchSource: SearchSource,
    effectiveSearchEngine: OnlineSearchEngine,
    placeholderResId: Int,
    trailingShift: () -> Float,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 8.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = stringResource(placeholderResId),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        )
        SearchProviderBadge(
            searchSource = searchSource,
            effectiveSearchEngine = effectiveSearchEngine,
            modifier =
                Modifier
                    .graphicsLayer { translationX = trailingShift() }
                    .padding(end = 12.dp),
        )
    }
}

@Composable
private fun ActiveSearchPillContent(
    searchState: ScaffoldSearchState,
    placeholderResId: Int,
    effectiveSearchEngine: OnlineSearchEngine,
    isSpotifyAuthenticated: Boolean,
    trailingShift: () -> Float,
    onToggleEngine: () -> Unit,
    onVoiceSearch: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxSize(),
    ) {
        IconButton(
            onClick = { searchState.onActiveChange(false) },
            onLongClick = {},
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_right),
                contentDescription = null,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer(scaleX = -1f),
            )
        }
        BasicTextField(
            value = searchState.query,
            onValueChange = searchState.onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { searchState.onSearch(searchState.query.text) }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(searchState.searchBarFocusRequester)
                .focusProperties {
                    left = searchState.tvRailFocusRequester
                },
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (searchState.query.text.isEmpty()) {
                        Text(
                            text = stringResource(placeholderResId),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer { translationX = trailingShift() },
        ) {
            if (searchState.query.text.isNotEmpty()) {
                IconButton(
                    onClick = { searchState.onQueryChange(TextFieldValue("")) },
                    onLongClick = {},
                ) {
                    Icon(painterResource(R.drawable.close), contentDescription = null)
                }
            } else {
                IconButton(
                    onClick = onVoiceSearch,
                    onLongClick = {},
                ) {
                    Icon(
                        painter = painterResource(R.drawable.mic),
                        contentDescription = stringResource(R.string.voice_search),
                    )
                }
            }
            if (searchState.searchSource == SearchSource.ONLINE && isSpotifyAuthenticated) {
                IconButton(
                    onClick = onToggleEngine,
                    onLongClick = {},
                ) {
                    SearchProviderBadge(
                        searchSource = searchState.searchSource,
                        effectiveSearchEngine = effectiveSearchEngine,
                    )
                }
            }
            IconButton(
                onClick = { searchState.onSearchSourceChange(searchState.searchSource.toggle()) },
                onLongClick = {},
            ) {
                Icon(
                    painter = painterResource(
                        if (searchState.searchSource == SearchSource.LOCAL) {
                            R.drawable.library_music
                        } else {
                            R.drawable.language
                        },
                    ),
                    contentDescription = null,
                )
            }
        }
    }
}

@Composable
private fun SearchProviderBadge(
    searchSource: SearchSource,
    effectiveSearchEngine: OnlineSearchEngine,
    modifier: Modifier = Modifier,
) {
    val isLocal = searchSource == SearchSource.LOCAL
    val isSpotify = !isLocal && effectiveSearchEngine == OnlineSearchEngine.SPOTIFY
    val containerColor =
        when {
            isSpotify -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.secondaryContainer
        }
    val contentColor =
        when {
            isSpotify -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSecondaryContainer
        }
    val iconRes =
        when {
            isLocal -> R.drawable.library_music
            isSpotify -> R.drawable.spotify_icon
            else -> R.drawable.yt_music_icon
        }
    val descriptionRes =
        when {
            isLocal -> R.string.search_library
            isSpotify -> R.string.spotify_integration
            else -> R.string.home_provider_youtube_music
        }
    val tokens = LocalYumaDesignTokens.current
    val badgeShape = rememberYumaCardShape(tokens, radiusOverrideDp = 14f)
    Box(
        modifier = modifier
            .size(28.dp)
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier.yumaPixelSurface(
                        backgroundColor = containerColor,
                        cornerRadiusDp = 10f,
                        tokens = tokens,
                    )
                } else {
                    Modifier
                        .clip(badgeShape)
                        .background(containerColor)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = stringResource(descriptionRes),
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
    }
}
