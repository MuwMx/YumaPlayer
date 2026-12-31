/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings.account.header

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import re.muwmix.yuma.home.state.AccountChannelUiModel
import re.muwmix.yuma.home.state.AccountChannelsState
import re.muwmix.yuma.ui.screens.settings.account.menu.AccountActionGroup
import re.muwmix.yuma.ui.screens.settings.account.menu.AccountChannelsSection
import re.muwmix.yuma.ui.screens.settings.account.menu.AccountMenuSheet
import re.muwmix.yuma.ui.screens.settings.account.menu.SavedAccountsSection
import re.muwmix.yuma.utils.SavedAccount
import re.muwmix.yuma.utils.SavedAccountCollection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileAccountMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    accountChannelsState: AccountChannelsState,
    activeDataSyncId: String?,
    onSwitchAccountChannel: (AccountChannelUiModel) -> Unit,
    savedAccounts: SavedAccountCollection,
    activeInnerTubeCookie: String,
    onRemoveAccount: (SavedAccount) -> Unit,
    onSwitchAccount: (SavedAccount) -> Unit,
    isLoggedIn: Boolean,
    onSaveAccount: () -> Unit,
    onAddAnotherAccount: () -> Unit,
    onRetryAccountChannels: () -> Unit = {},
    onLogout: () -> Unit = {},
    onBrowserLogin: () -> Unit = {},
    onAdvancedLogin: () -> Unit = {},
) {
    if (!expanded) return

    val canSaveCurrentAccount =
        when (val channelsState = accountChannelsState) {
            is AccountChannelsState.Error -> !channelsState.isConfirmedAuthFailure
            else -> true
        }

    AccountMenuSheet(
        onDismissRequest = onDismissRequest,
    ) {
        if (isLoggedIn) {
            AccountChannelsSection(
                accountChannelsState = accountChannelsState,
                activeDataSyncId = activeDataSyncId,
                onSwitchAccountChannel = onSwitchAccountChannel,
                onDismissRequest = onDismissRequest,
                onRetry = onRetryAccountChannels,
                onSignInAgain = {
                    onDismissRequest()
                    onBrowserLogin()
                },
            )
        }

        SavedAccountsSection(
            savedAccounts = savedAccounts,
            activeInnerTubeCookie = activeInnerTubeCookie,
            onSwitchAccount = onSwitchAccount,
            onRemoveAccount = onRemoveAccount,
            onDismissRequest = onDismissRequest,
        )

        AccountActionGroup(
            isLoggedIn = isLoggedIn,
            isCurrentSaved = savedAccounts.accounts.any { it.innerTubeCookie == activeInnerTubeCookie },
            onSaveAccount = onSaveAccount,
            onAddAnotherAccount = onAddAnotherAccount,
            onAdvancedLogin = onAdvancedLogin,
            onDismissRequest = onDismissRequest,
            onLogout = onLogout,
            onBrowserLogin = onBrowserLogin,
            canSaveCurrentAccount = canSaveCurrentAccount,
        )
    }
}
