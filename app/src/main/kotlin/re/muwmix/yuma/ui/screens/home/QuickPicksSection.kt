/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.QuickPicksDisplayMode
import moe.rukamori.archivetune.db.entities.LocalItem
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.models.SimilarRecommendation
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.ui.component.MenuState
import moe.rukamori.archivetune.ui.screens.recap.RecapHomeEntrySummary
import moe.rukamori.archivetune.ui.theme.LocalAccentFontFamily

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickPicksSection(
    quickPicks: List<Song>,
    mediaMetadata: () -> MediaMetadata?,
    isPlaying: () -> Boolean,
    displayMode: QuickPicksDisplayMode,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    modifier: Modifier = Modifier,
    heroCarouselRichCards: Boolean = true,
    keepListening: List<LocalItem> = emptyList(),
    forgottenFavorites: List<Song> = emptyList(),
    similarRecommendations: List<SimilarRecommendation> = emptyList(),
    accountPlaylists: List<PlaylistItem> = emptyList(),
    activeRecapSummary: RecapHomeEntrySummary? = null,
    onOpenRecap: (Int) -> Unit = {},
    scope: CoroutineScope = rememberCoroutineScope(),
) {
    val distinctQuickPicks = remember(quickPicks) { quickPicks.distinctBy { it.id } }
    val context = LocalContext.current

    Column(modifier = modifier.fillMaxWidth()) {
        if (displayMode != QuickPicksDisplayMode.HERO) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.quick_picks),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    fontFamily = LocalAccentFontFamily.current,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                )
                FilledTonalButton(
                    onClick = {
                        if (distinctQuickPicks.isNotEmpty()) {
                            playerConnection.playQueue(
                                ListQueue(
                                    title = context.getString(R.string.quick_picks),
                                    items = distinctQuickPicks.map { it.toMediaItem() },
                                ),
                            )
                        }
                    },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.play),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.play_all))
                }
            }
        }

        when (displayMode) {
            QuickPicksDisplayMode.HERO -> {
                QuickPicksHeroContent(
                    distinctQuickPicks = distinctQuickPicks,
                    mediaMetadata = mediaMetadata,
                    isPlaying = isPlaying,
                    navController = navController,
                    playerConnection = playerConnection,
                    menuState = menuState,
                    heroCarouselRichCards = heroCarouselRichCards,
                    keepListening = keepListening,
                    forgottenFavorites = forgottenFavorites,
                    similarRecommendations = similarRecommendations,
                    accountPlaylists = accountPlaylists,
                    activeRecapSummary = activeRecapSummary,
                    onOpenRecap = onOpenRecap,
                    scope = scope,
                )
            }

            QuickPicksDisplayMode.CARD -> {
                QuickPicksCardContent(
                    distinctQuickPicks = distinctQuickPicks,
                    mediaMetadata = mediaMetadata,
                    isPlaying = isPlaying,
                    navController = navController,
                    playerConnection = playerConnection,
                    menuState = menuState,
                )
            }

            QuickPicksDisplayMode.LIST -> {
                QuickPicksListContent(
                    distinctQuickPicks = distinctQuickPicks,
                    mediaMetadata = mediaMetadata,
                    isPlaying = isPlaying,
                    navController = navController,
                    playerConnection = playerConnection,
                    menuState = menuState,
                )
            }
        }
    }
}
