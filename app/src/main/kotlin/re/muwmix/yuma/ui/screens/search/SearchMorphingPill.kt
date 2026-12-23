// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.search

import android.graphics.Shader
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.OnlineSearchEngine
import re.muwmix.yuma.constants.SearchSource
import re.muwmix.yuma.ui.component.IconButton
import re.muwmix.yuma.ui.component.InputFieldHeight
import re.muwmix.yuma.ui.component.glass.GlassPillBackground
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.scaffold.ScaffoldSearchState
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.YumaMotion
import re.muwmix.yuma.ui.theme.glassStroke
import re.muwmix.yuma.ui.theme.yumaClickable

private val SearchPillExpandedTop = 70.dp
private val SearchPillAvatarReserve = 56.dp
private const val SearchPillActiveHighlightAlpha = 0.08f

@Composable
internal fun SearchMorphingPill(
    searchState: ScaffoldSearchState,
    placeholderResId: Int,
    effectiveSearchEngine: OnlineSearchEngine,
    isSpotifyAuthenticated: Boolean,
    collapseProgress: () -> Float,
    activeProgress: () -> Float,
    glassState: GlassState?,
    pureBlack: Boolean,
    onToggleEngine: () -> Unit,
    onVoiceSearch: () -> Unit,
) {
    val density = LocalDensity.current
    val travelPx = with(density) { SearchMorphingTravel.toPx() }
    val avatarReservePx = with(density) { SearchPillAvatarReserve.toPx() }
    val pillShape = RoundedCornerShape(InputFieldHeight / 2f)
    val containerColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer
    val pillClickModifier =
        if (!searchState.active) {
            Modifier.yumaClickable(onClick = { searchState.onActiveChange(true) })
        } else {
            Modifier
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
            .layout { measurable, constraints ->
                val collapse = collapseProgress().coerceIn(0f, 1f)
                val active = activeProgress().coerceIn(0f, 1f)
                val reservePx = (avatarReservePx * collapse * (1f - active)).roundToInt()
                val width = (constraints.maxWidth - reservePx).coerceAtLeast(0)
                val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                layout(width, placeable.height) { placeable.placeRelative(0, 0) }
            }
            .graphicsLayer {
                val p = maxOf(
                    collapseProgress().coerceIn(0f, 1f),
                    activeProgress().coerceIn(0f, 1f),
                )
                translationY = -travelPx * p
            }
            .then(pillClickModifier)
            .height(InputFieldHeight)
            .clip(pillShape)
            .then(
                if (glassState != null) {
                    Modifier.glassStroke(
                        shape = pillShape,
                        strokeWidth = SettingsDimensions.GlassBorderThickness,
                        topAlpha = SettingsDimensions.GlassBorderTopAlpha,
                        bottomAlpha = SettingsDimensions.GlassBorderBottomAlpha,
                        topColor = Color.White,
                        bottomColor = Color.Black,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        if (glassState != null) {
            GlassPillBackground(
                state = glassState,
                blurRadius = { SettingsDimensions.BlurRadiusDefault },
                tint = containerColor.copy(
                    alpha = if (pureBlack) {
                        SettingsDimensions.HazePureBlackTintAlpha
                    } else {
                        SettingsDimensions.HazeDefaultTintAlpha
                    },
                ),
                foundationColor = containerColor,
                shape = pillShape,
                tileMode = Shader.TileMode.CLAMP,
                bleed = true,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(containerColor),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    alpha = activeProgress().coerceIn(0f, 1f) * SearchPillActiveHighlightAlpha
                }
                .background(MaterialTheme.colorScheme.primary),
        )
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
                    onToggleEngine = onToggleEngine,
                    onVoiceSearch = onVoiceSearch,
                )
            } else {
                BrowseSearchPillContent(
                    searchSource = searchState.searchSource,
                    effectiveSearchEngine = effectiveSearchEngine,
                    placeholderResId = placeholderResId,
                )
            }
        }
    }
}

@Composable
private fun BrowseSearchPillContent(
    searchSource: SearchSource,
    effectiveSearchEngine: OnlineSearchEngine,
    placeholderResId: Int,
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
            modifier = Modifier.padding(end = 12.dp),
        )
    }
}

@Composable
private fun ActiveSearchPillContent(
    searchState: ScaffoldSearchState,
    placeholderResId: Int,
    effectiveSearchEngine: OnlineSearchEngine,
    isSpotifyAuthenticated: Boolean,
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
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(containerColor),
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
