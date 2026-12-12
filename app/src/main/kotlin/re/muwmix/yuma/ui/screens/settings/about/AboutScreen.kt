/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)

package re.muwmix.yuma.ui.screens.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import re.muwmix.yuma.ui.component.YumaCollapsingScaffold
import re.muwmix.yuma.ui.component.rememberCollapseProgress
import re.muwmix.yuma.ui.screens.settings.components.SettingsScreenBackground
import re.muwmix.yuma.ui.screens.settings.components.playerAwareBottomInset
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.utils.backToMain
import re.muwmix.yuma.about.AboutScreenEffect
import re.muwmix.yuma.about.AboutScreenState
import re.muwmix.yuma.about.AboutViewModel

@Composable
fun AboutScreen(
    navController: NavController,
    viewModel: AboutViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(viewModel, uriHandler) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is AboutScreenEffect.OpenUri -> uriHandler.openUri(effect.uri)
            }
        }
    }

    val actions = remember(viewModel, navController) {
        AboutUiActions(
            onNavigateUp = navController::navigateUp,
            onNavigateHome = navController::backToMain,
            onOpenUri = viewModel::openUri,
            onShowOverflowMenu = viewModel::showOverflowMenu,
            onDismissOverflowMenu = viewModel::dismissOverflowMenu,
            onOpenTranslationContributors = viewModel::openTranslationContributors,
            onOpenDependencyLicenses = viewModel::openDependencyLicenses,
            onDismissDialog = viewModel::dismissDialog,
            onRetryTranslationContributors = viewModel::retryTranslationContributors,
            onRetryDependencyLicenses = viewModel::retryDependencyLicenses,
            onRetryContributors = viewModel::retryContributors,
        )
    }

    AboutScreenContent(
        state = state,
        actions = actions,
    )
}

@Composable
internal fun AboutScreenContent(
    state: AboutScreenState,
    actions: AboutUiActions,
) {
    AboutScreenContent(
        state = state,
        onNavigateUp = actions.onNavigateUp,
        onNavigateHome = actions.onNavigateHome,
        onOpenUri = actions.onOpenUri,
        onShowOverflowMenu = actions.onShowOverflowMenu,
        onDismissOverflowMenu = actions.onDismissOverflowMenu,
        onOpenTranslationContributors = actions.onOpenTranslationContributors,
        onOpenDependencyLicenses = actions.onOpenDependencyLicenses,
        onDismissDialog = actions.onDismissDialog,
        onRetryTranslationContributors = actions.onRetryTranslationContributors,
        onRetryDependencyLicenses = actions.onRetryDependencyLicenses,
        onRetryContributors = actions.onRetryContributors,
    )
}

@Composable
internal fun AboutScreenContent(
    state: AboutScreenState,
    onNavigateUp: () -> Unit,
    onNavigateHome: () -> Unit,
    onOpenUri: (String) -> Unit,
    onShowOverflowMenu: () -> Unit,
    onDismissOverflowMenu: () -> Unit,
    onOpenTranslationContributors: () -> Unit,
    onOpenDependencyLicenses: () -> Unit,
    onDismissDialog: () -> Unit,
    onRetryTranslationContributors: () -> Unit,
    onRetryDependencyLicenses: () -> Unit,
    onRetryContributors: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val collapseProgressState = rememberCollapseProgress(listState)

    SettingsScreenBackground {
        YumaCollapsingScaffold(
            title = stringResource(R.string.about),
            onBack = onNavigateUp,
            onBackLongClick = onNavigateHome,
            progressProvider = { collapseProgressState.value },
            actions = {
                if (state is AboutScreenState.Success) {
                    AboutOverflowMenu(
                        expanded = state.model.isOverflowMenuExpanded,
                        onShowMenu = onShowOverflowMenu,
                        onDismissMenu = onDismissOverflowMenu,
                        onOpenTranslationContributors = onOpenTranslationContributors,
                        onOpenDependencyLicenses = onOpenDependencyLicenses,
                    )
                }
            },
        ) { innerPadding ->
            val stateModifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                        ),
                    )

            when (state) {
                AboutScreenState.Loading -> {
                    AboutLoadingContent(modifier = stateModifier)
                }

                AboutScreenState.Empty -> {
                    AboutMessageContent(
                        message = stringResource(R.string.no_results_found),
                        modifier = stateModifier,
                    )
                }

                is AboutScreenState.Error -> {
                    AboutMessageContent(
                        message = stringResource(state.messageResId),
                        modifier = stateModifier,
                    )
                }

                is AboutScreenState.Success -> {
                    AboutSuccessContent(
                        model = state.model,
                        onOpenUri = onOpenUri,
                        onRetryContributors = onRetryContributors,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(
                                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
                                ),
                        contentPadding =
                            PaddingValues(
                                top = innerPadding.calculateTopPadding() + 8.dp,
                                bottom = SettingsDimensions.ScreenBottomPadding + playerAwareBottomInset(),
                            ),
                        listState = listState,
                    )
                }
            }
        }

        if (state is AboutScreenState.Success) {
            AboutFullScreenDialogs(
                model = state.model,
                onDismiss = onDismissDialog,
                onRetryTranslationContributors = onRetryTranslationContributors,
                onRetryDependencyLicenses = onRetryDependencyLicenses,
            )
        }
    }
}