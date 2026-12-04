// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

// RecapStoryPages.kt
//
// Dispatcher for recap story pages.

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun StoryPages(
    s: StoryState,
    data: RecapStoryData,
    time: RecapTime,
    bottomInsetDp: Dp = 0.dp,
    onPreviewSong: (String?) -> Unit,
    onPrebufferSongs: (List<String>) -> Unit = {},
    onSelectPalette: (RecapPalette?) -> Unit = {},
) {
    val p = s.pages
    Box(modifier = Modifier.fillMaxSize()) {
        if (visible(p[P_HEY])) HeyPage(s, data)
        if (visible(p[P_JOURNEY])) JourneyPage(s, data, time)
        if (data.stats.totalMs > 0L && visible(p[P_MINUTES_CASCADE])) MinutesCascadePage(s, data, time)
        if (data.stats.firstSong != null && visible(p[P_FIRST_SONG])) FirstSongPage(s, data, bottomInsetDp = bottomInsetDp)
        if (visible(p[P_MONTH])) MonthPage(s, data, time)
        if (visible(p[P_WEEKDAY])) WeekdayPage(s, data, time)
        if (visible(p[P_RHYTHM])) RhythmPage(s, data)
        if (data.stats.habits != null && visible(p[P_HABITS])) HabitsPage(s, data)
        if (data.heroArtist != null && visible(p[P_ARTISTS], p[P_ARTIST])) {
            ArtistSequence(s, data, time, bottomInsetDp = bottomInsetDp)
        }
        if (data.genres.isNotEmpty() && visible(p[P_GENRES])) {
            GenresReelPage(s, data, bottomInsetDp = bottomInsetDp)
        }
        if (visible(p[P_SONGS], p[P_MELODY], p[P_SONG])) SongSequence(s, data, time)
        if (data.songs.size >= 3 && visible(p[P_SONG_3])) SongCountdownPage(s, data, rank = 3, bottomInsetDp = bottomInsetDp)
        if (data.songs.size >= 2 && visible(p[P_SONG_2])) SongCountdownPage(s, data, rank = 2, bottomInsetDp = bottomInsetDp)
        if (data.songs.isNotEmpty() && visible(p[P_SONG_1])) SongCountdownPage(s, data, rank = 1, bottomInsetDp = bottomInsetDp)
        if (data.stats.topAlbums.isNotEmpty() && visible(p[P_ALBUMS])) {
            AlbumsDeckPage(
                s,
                data,
                bottomInsetDp = bottomInsetDp,
                onPreviewSong = onPreviewSong,
                onPrebufferSongs = onPrebufferSongs,
                onSelectPalette = onSelectPalette,
            )
        }
        if (data.stats.repeat != null && visible(p[P_REPEAT])) RepeatPage(s, data, bottomInsetDp = bottomInsetDp)
        if (data.stats.newSongCount > 0 && visible(p[P_DISCOVERIES])) DiscoveriesPage(s, data)
        if (visible(p[P_RECEIPT])) ReceiptPage(s, data)
        if (visible(p[P_END])) EndPage(s, data, time)
    }
}
