/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package re.muwmix.yuma.ui.screens.musicrecognition

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.R
import re.muwmix.yuma.musicrecognition.MusicRecognitionScreenState
import re.muwmix.yuma.ui.component.YumaCollapsingScaffold
import re.muwmix.yuma.ui.component.YumaIconButton
import re.muwmix.yuma.ui.component.rememberCollapseProgress
import re.muwmix.yuma.ui.screens.settings.components.playerAwareBottomInset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicRecognitionContent(
    state: MusicRecognitionScreenState,
    onNavigateBack: () -> Unit,
    onShowHistory: () -> Unit,
    onListen: () -> Unit,
    onCancel: () -> Unit,
    onAllowPermission: () -> Unit,
    onSearch: (String) -> Unit,
    onOpenUri: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    val collapseProgressState = rememberCollapseProgress(listState)
    val animationsDisabled = LocalAnimationsDisabled.current
    val windowSizeClass = currentWindowAdaptiveInfo().windowSizeClass
    val useWideLayout =
        windowSizeClass.isWidthAtLeastBreakpoint(
            WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
        )
    val maximumContentWidth = if (useWideLayout) 1_040.dp else 680.dp

    YumaCollapsingScaffold(
        title = stringResource(R.string.music_recognition),
        onBack = onNavigateBack,
        progressProvider = { collapseProgressState.value },
        actions = {
            YumaIconButton(
                onClick = onShowHistory,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                size = 40.dp,
            ) {
                Icon(
                    painter = painterResource(R.drawable.history),
                    contentDescription = stringResource(R.string.music_recognition_history),
                )
            }
        },
    ) { contentPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
                    ),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier =
                    Modifier
                        .widthIn(max = maximumContentWidth)
                        .fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        start = if (useWideLayout) 24.dp else 16.dp,
                        top = contentPadding.calculateTopPadding() + 24.dp,
                        end = if (useWideLayout) 24.dp else 16.dp,
                        bottom = 40.dp + playerAwareBottomInset(),
                    ),
            ) {
                item(
                    key = MusicRecognitionStateItemKey,
                    contentType = MusicRecognitionStateItemContentType,
                ) {
                    val motionScheme = MaterialTheme.motionScheme
                    AnimatedContent(
                        targetState = state,
                        contentKey = MusicRecognitionScreenState::contentKey,
                        transitionSpec = {
                            if (animationsDisabled) {
                                fadeIn(snap()) togetherWith fadeOut(snap())
                            } else {
                                (
                                    fadeIn(motionScheme.defaultEffectsSpec()) +
                                        scaleIn(
                                            animationSpec = motionScheme.defaultSpatialSpec(),
                                            initialScale = StateTransitionInitialScale,
                                        )
                                ).togetherWith(
                                    fadeOut(motionScheme.fastEffectsSpec()) +
                                        scaleOut(
                                            animationSpec = motionScheme.fastSpatialSpec(),
                                            targetScale = StateTransitionTargetScale,
                                        ),
                                )
                            }
                        },
                        label = "MusicRecognitionState",
                    ) { animatedState ->
                        when (animatedState) {
                            is MusicRecognitionScreenState.Empty -> {
                                RecognitionTaskState(
                                    phase = null,
                                    onListen = onListen,
                                    onCancel = onCancel,
                                )
                            }

                            is MusicRecognitionScreenState.Loading -> {
                                RecognitionTaskState(
                                    phase = animatedState.phase,
                                    onListen = onListen,
                                    onCancel = onCancel,
                                )
                            }

                            is MusicRecognitionScreenState.Error -> {
                                RecognitionErrorState(
                                    error = animatedState.error,
                                    onListen = onListen,
                                    onAllowPermission = onAllowPermission,
                                )
                            }

                            is MusicRecognitionScreenState.Success -> {
                                val searchResult =
                                    remember(animatedState.track.searchQuery, onSearch) {
                                        { onSearch(animatedState.track.searchQuery) }
                                    }
                                RecognitionResultContent(
                                    track = animatedState.track,
                                    useWideLayout = useWideLayout,
                                    onListenAgain = onListen,
                                    onSearch = searchResult,
                                    onOpenUri = onOpenUri,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
