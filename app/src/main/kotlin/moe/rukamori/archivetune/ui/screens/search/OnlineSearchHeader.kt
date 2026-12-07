/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.AppBarHeight
import moe.rukamori.archivetune.constants.OnlineSearchEngine
import moe.rukamori.archivetune.innertube.SearchFilter
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_ALBUM
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_ARTIST
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_COMMUNITY_PLAYLIST
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_FEATURED_PLAYLIST
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_SONG
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_VIDEO
import moe.rukamori.archivetune.ui.component.YumaChip

@Composable
fun SearchFilterHeader(
    searchFilter: SearchFilter?,
    onFilterChange: (SearchFilter?) -> Unit,
    modifier: Modifier = Modifier,
    searchEngine: OnlineSearchEngine = OnlineSearchEngine.YOUTUBE_MUSIC,
    isSpotifyAuthenticated: Boolean = false,
    onSearchEngineChange: (OnlineSearchEngine) -> Unit = {},
) {
    Surface(
        color = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier =
            modifier
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top).add(WindowInsets(top = AppBarHeight)))
                .fillMaxWidth(),
    ) {
        val chips =
            if (searchEngine == OnlineSearchEngine.SPOTIFY) {
                listOf(
                    null to stringResource(R.string.filter_all),
                    FILTER_SONG to stringResource(R.string.filter_songs),
                    FILTER_ALBUM to stringResource(R.string.filter_albums),
                    FILTER_ARTIST to stringResource(R.string.filter_artists),
                    FILTER_COMMUNITY_PLAYLIST to stringResource(R.string.filter_playlists),
                )
            } else {
                listOf(
                    null to stringResource(R.string.filter_all),
                    FILTER_SONG to stringResource(R.string.filter_songs),
                    FILTER_VIDEO to stringResource(R.string.filter_videos),
                    FILTER_ALBUM to stringResource(R.string.filter_albums),
                    FILTER_ARTIST to stringResource(R.string.filter_artists),
                    FILTER_COMMUNITY_PLAYLIST to stringResource(R.string.filter_community_playlists),
                    FILTER_FEATURED_PLAYLIST to stringResource(R.string.filter_featured_playlists),
                )
            }
        val icons = mapOf(
            null to R.drawable.ic_search,
            FILTER_SONG to R.drawable.music_note,
            FILTER_VIDEO to R.drawable.slow_motion_video,
            FILTER_ALBUM to R.drawable.album,
            FILTER_ARTIST to R.drawable.person,
            FILTER_COMMUNITY_PLAYLIST to R.drawable.queue_music,
            FILTER_FEATURED_PLAYLIST to R.drawable.playlist_play,
        )
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isSpotifyAuthenticated) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    YumaChip(
                        label = stringResource(R.string.home_provider_youtube_music),
                        selected = searchEngine == OnlineSearchEngine.YOUTUBE_MUSIC,
                        onClick = { onSearchEngineChange(OnlineSearchEngine.YOUTUBE_MUSIC) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.language),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                    YumaChip(
                        label = stringResource(R.string.spotify_integration),
                        selected = searchEngine == OnlineSearchEngine.SPOTIFY,
                        onClick = { onSearchEngineChange(OnlineSearchEngine.SPOTIFY) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.music_note),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(
                    items = chips,
                    key = { it.first?.value ?: "all" },
                ) { (filter, label) ->
                    val iconRes = icons[filter]
                    YumaChip(
                        label = label,
                        selected = searchFilter == filter,
                        onClick = { onFilterChange(filter) },
                        leadingIcon = iconRes?.let { res ->
                            {
                                Icon(
                                    painter = painterResource(res),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun OnlineSearchHeader(
    searchFilter: SearchFilter?,
    onFilterChange: (SearchFilter?) -> Unit,
    modifier: Modifier = Modifier,
) {
    SearchFilterHeader(
        searchFilter = searchFilter,
        onFilterChange = onFilterChange,
        modifier = modifier,
    )
}
