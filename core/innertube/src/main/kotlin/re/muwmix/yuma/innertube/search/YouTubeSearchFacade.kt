/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.innertube.search

import re.muwmix.yuma.innertube.SearchFilter
import re.muwmix.yuma.innertube.models.SearchSuggestions
import re.muwmix.yuma.innertube.models.YouTubeLocale
import re.muwmix.yuma.innertube.pages.SearchResult
import re.muwmix.yuma.innertube.pages.SearchSummaryPage

interface YouTubeSearchFacade {
    suspend fun searchSuggestions(query: String): Result<SearchSuggestions>

    suspend fun searchSummary(
        query: String,
        useAccountContext: Boolean = true,
    ): Result<SearchSummaryPage>

    suspend fun search(
        query: String,
        filter: SearchFilter? = null,
        useAccountContext: Boolean = true,
        localeOverride: YouTubeLocale? = null,
    ): Result<SearchResult>

    suspend fun searchContinuation(
        continuation: String,
        useAccountContext: Boolean = true,
    ): Result<SearchResult>
}
