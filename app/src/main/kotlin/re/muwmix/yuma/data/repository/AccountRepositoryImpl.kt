/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import re.muwmix.yuma.constants.AccountChannelHandleKey
import re.muwmix.yuma.constants.AccountEmailKey
import re.muwmix.yuma.constants.AccountNameKey
import re.muwmix.yuma.constants.DataSyncIdKey
import re.muwmix.yuma.constants.InnerTubeCookieKey
import re.muwmix.yuma.constants.SavedAccountsKey
import re.muwmix.yuma.innertube.PlaybackAuthState
import re.muwmix.yuma.innertube.network.AuthSessionStore
import re.muwmix.yuma.innertube.utils.hasYouTubeLoginCookie
import re.muwmix.yuma.utils.PreferenceStore
import re.muwmix.yuma.utils.SavedAccountCollection
import re.muwmix.yuma.utils.clearPlaybackAuthSession
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.decodeSavedAccounts
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : AccountRepository {
    private val dataStore: DataStore<Preferences> = context.dataStore

    override fun getAccountInfo(): Flow<UserAccountInfo> {
        return dataStore.data.map { preferences ->
            val cookie = preferences[InnerTubeCookieKey].orEmpty()
            val isLoggedIn = hasYouTubeLoginCookie(cookie)
            val savedJson = preferences[SavedAccountsKey].orEmpty()
            val savedAccounts = SavedAccountCollection(decodeSavedAccounts(savedJson))

            UserAccountInfo(
                name = preferences[AccountNameKey].orEmpty(),
                email = preferences[AccountEmailKey].orEmpty(),
                handle = preferences[AccountChannelHandleKey].orEmpty(),
                avatarUrl = null,
                savedAccounts = savedAccounts,
                activeInnerTubeCookie = cookie,
                activeDataSyncId = preferences[DataSyncIdKey].orEmpty(),
                isLoggedIn = isLoggedIn
            )
        }
    }

    override suspend fun logout(): Result<Unit> {
        return try {
            AuthSessionStore.onAccountBoundaryChanged("logout")
            AuthSessionStore.authState = PlaybackAuthState.EMPTY
            PreferenceStore.launchEdit(context.dataStore) {
                clearPlaybackAuthSession(clearAccountIdentity = true)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
