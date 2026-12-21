/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.search

import android.util.Base64
import androidx.navigation.NavHostController

internal const val OnlineSearchResultRoute = "search/{encodedQuery}"
internal const val OnlineSearchResultRoutePrefix = "search/"
internal const val OnlineSearchResultArgument = "encodedQuery"

private const val EmptyOnlineSearchQuery = "~"
private val OnlineSearchQueryEncodingFlags =
    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING

internal fun onlineSearchResultRoute(query: String): String {
    val encodedQuery =
        if (query.isEmpty()) {
            EmptyOnlineSearchQuery
        } else {
            Base64.encodeToString(
                query.toByteArray(Charsets.UTF_8),
                OnlineSearchQueryEncodingFlags,
            )
        }

    return "$OnlineSearchResultRoutePrefix$encodedQuery"
}

// Replace an open search results screen instead of stacking a new one per query,
// so one Back press leaves search no matter how many searches were run.
internal fun NavHostController.navigateToOnlineSearch(query: String) {
    val currentEntry = currentBackStackEntry
    navigate(onlineSearchResultRoute(query)) {
        if (currentEntry?.destination?.route?.startsWith(OnlineSearchResultRoutePrefix) == true) {
            popUpTo(currentEntry.destination.id) { inclusive = true }
        }
    }
}

internal fun decodeOnlineSearchQuery(encodedQuery: String): String =
    if (encodedQuery == EmptyOnlineSearchQuery) {
        ""
    } else {
        runCatching {
            String(
                Base64.decode(encodedQuery, OnlineSearchQueryEncodingFlags),
                Charsets.UTF_8,
            )
        }.getOrElse {
            encodedQuery
        }
    }
