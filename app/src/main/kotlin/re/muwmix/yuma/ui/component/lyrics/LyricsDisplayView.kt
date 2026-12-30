/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import re.muwmix.yuma.ui.component.YumaEmptyMascot
import re.muwmix.yuma.ui.component.shimmer.ShimmerHost
import re.muwmix.yuma.ui.component.shimmer.TextPlaceholder

@Composable
internal fun LyricsDisplayView(
    lyrics: String?,
    isSynced: Boolean,
    plainLyrics: PlainLyrics,
    listState: LazyListState,
    selectedLineKeySet: Set<String>,
    textColor: Color,
    normalTextStyle: TextStyle,
    onPlainLineClicked: (String) -> Unit,
    onPlainLinePressed: (String) -> Unit,
    isParsing: Boolean = false,
    yumaDocument: YumaLyricsDocument = YumaLyricsDocument(emptyList()),
    lyricsSessionKey: Any = yumaDocument,
    yumaPositionMsProvider: () -> Long = { 0L },
    yumaStyle: YumaLyricsStyle = YumaLyricsStyle(),
    autoScrollEnabled: Boolean = true,
    onYumaSeek: (Long) -> Unit = {},
    onYumaLineLongPress: ((YumaLyricsLine) -> Unit)? = null,
    bottomOverlayPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize().padding(bottom = 12.dp),
    ) {
        when {
            lyrics == LYRICS_NOT_FOUND -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    YumaEmptyMascot(size = 120.dp)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.lyrics_not_found),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            lyrics == null || isParsing -> {
                ShimmerHost { repeat(6) { TextPlaceholder() } }
            }

            isSynced && yumaDocument.lines.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        YumaEmptyMascot(size = 120.dp)
                        Text(
                            text = stringResource(R.string.lyrics_not_found),
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor.copy(alpha = 0.6f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            !isSynced && plainLyrics.items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        YumaEmptyMascot(size = 120.dp)
                        Text(
                            text = stringResource(R.string.lyrics_not_found),
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor.copy(alpha = 0.6f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            !isSynced -> {
                PlainLyricsView(
                    lines = plainLyrics,
                    listState = listState,
                    selectedLineKeys = selectedLineKeySet,
                    textColor = textColor,
                    textStyle = normalTextStyle,
                    onLineClicked = onPlainLineClicked,
                    onLinePressed = onPlainLinePressed,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                )
            }

            else -> {
                YumaKaraokeView(
                    document = yumaDocument,
                    positionMsProvider = yumaPositionMsProvider,
                    sessionKey = lyricsSessionKey,
                    style = yumaStyle,
                    autoScrollEnabled = autoScrollEnabled,
                    resumeAutoscrollLabel = stringResource(R.string.resume_autoscroll),
                    writtenByFormat = stringResource(R.string.written_by),
                    bottomOverlayPadding = bottomOverlayPadding,
                    listState = listState,
                    onSeek = onYumaSeek,
                    onLineLongPress = onYumaLineLongPress,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                )
            }
        }
    }
}
