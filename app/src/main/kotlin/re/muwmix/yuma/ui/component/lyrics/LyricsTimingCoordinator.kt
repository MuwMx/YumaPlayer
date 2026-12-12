/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.component.lyrics

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.media3.common.Player

@Stable
internal class LyricsTimingState(
    val seekTo: (Long) -> Unit,
)

@Composable
internal fun rememberLyricsTimingState(
    player: Player,
    lyricsSessionKey: Pair<String, String?>,
    listState: LazyListState,
    onSessionReset: () -> Unit = {},
): LyricsTimingState {
    val latestOnSessionReset = rememberUpdatedState(onSessionReset)

    LaunchedEffect(lyricsSessionKey) {
        latestOnSessionReset.value()
        if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
            listState.scrollToItem(0, 0)
        }
    }

    val seekTo: (Long) -> Unit =
        remember(player) {
            { targetPositionMs ->
                player.seekTo(targetPositionMs)
            }
        }

    return remember(seekTo) {
        LyricsTimingState(seekTo = seekTo)
    }
}
