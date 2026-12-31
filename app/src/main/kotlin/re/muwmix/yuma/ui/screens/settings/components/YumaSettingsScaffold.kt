/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)

package re.muwmix.yuma.ui.screens.settings.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.constants.AppBarHeight
import re.muwmix.yuma.ui.component.YumaCollapsingScaffoldInternal
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.rememberCollapseProgress
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily

@Composable
fun SettingsScreenBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        content()
    }
}

/** Bottom player-aware inset; apply inside the scroll container so content can pass behind the mini player. */
@Composable
fun Modifier.playerAwareBottomPadding(): Modifier =
    windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom))

/** Bottom player-aware inset for a lazy list's content padding. */
@Composable
fun playerAwareBottomInset(): Dp =
    LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

@Composable
fun settingsHeaderHeight(): Dp {
    val statusBarTop = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    return AppBarHeight + statusBarTop
}

@Composable
fun YumaSettingsScaffold(
    title: @Composable () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onBackLongClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    scrollable: Boolean = true,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    scrollProgress: (() -> Float)? = null,
    isScrolled: Boolean? = null,
    glassState: GlassState? = null,
    opaqueHeaderBackdrop: Boolean = false,
    content: @Composable ColumnScope.(PaddingValues) -> Unit,
) {
    val internalScrollState = rememberScrollState()
    val collapseProgressState = rememberCollapseProgress(internalScrollState)
    val animationsDisabled = LocalAnimationsDisabled.current
    val isScrolledProgressState = if (isScrolled != null) {
        animateFloatAsState(
            targetValue = if (isScrolled) 1f else 0f,
            animationSpec = if (animationsDisabled) {
                snap()
            } else {
                MaterialTheme.motionScheme.defaultSpatialSpec()
            },
            label = "yumaSettingsIsScrolledProgress",
        )
    } else {
        null
    }

    val effectiveProgress: () -> Float = when {
        scrollProgress != null -> scrollProgress
        isScrolledProgressState != null -> { { isScrolledProgressState.value } }
        scrollBehavior != null -> {
            {
                val limit = scrollBehavior.state.heightOffsetLimit
                if (limit != 0f) {
                    (-scrollBehavior.state.heightOffset / -limit).coerceIn(0f, 1f)
                } else {
                    scrollBehavior.state.collapsedFraction
                }
            }
        }
        scrollable -> { { collapseProgressState.value } }
        else -> { { 0f } }
    }

    SettingsScreenBackground(modifier = modifier) {
        YumaCollapsingScaffoldInternal(
            titleContent = {
                ProvideTextStyle(
                    value = TextStyle(fontFamily = LocalAccentFontFamily.current),
                ) {
                    title()
                }
            },
            modifier = if (scrollBehavior != null) {
                Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
            } else {
                Modifier
            },
            onBack = onBackClick,
            onBackLongClick = onBackLongClick,
            progressProvider = effectiveProgress,
            actions = actions,
            snackbarHost = snackbarHost,
            externalGlassState = glassState,
            opaqueHeaderBackdrop = opaqueHeaderBackdrop,
        ) { headerPadding ->
            val baseModifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
                )

            if (scrollable) {
                Column(
                    modifier = baseModifier
                        .verticalScroll(internalScrollState)
                        .playerAwareBottomPadding()
                        .padding(bottom = SettingsDimensions.ScreenBottomPadding),
                ) {
                    Spacer(Modifier.height(headerPadding.calculateTopPadding()))
                    content(headerPadding)
                }
            } else {
                Column(modifier = baseModifier) {
                    content(headerPadding)
                }
            }
        }
    }
}
