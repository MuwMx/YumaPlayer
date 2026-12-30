/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.artist

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.innertube.pages.ArtistPage
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.MenuSurfaceSection
import re.muwmix.yuma.ui.component.NewMenuItem
import re.muwmix.yuma.ui.component.shimmer.ButtonPlaceholder
import re.muwmix.yuma.ui.component.shimmer.ListItemPlaceHolder
import re.muwmix.yuma.ui.component.shimmer.ShimmerHost
import re.muwmix.yuma.ui.component.shimmer.TextPlaceholder
import re.muwmix.yuma.ui.screens.artist.ArtistAction
import re.muwmix.yuma.ui.screens.artist.ArtistBlockState
import re.muwmix.yuma.ui.screens.artist.ArtistEvent
import re.muwmix.yuma.ui.screens.artist.ArtistViewModel
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape

@Composable
fun rememberArtistUiState(
    loadedArtistPage: ArtistPage?,
    libraryArtist: Artist?,
    loadedLibrarySongs: List<Song>,
    loadedLibraryAlbums: List<Album>,
    blockState: ArtistBlockState,
    showLocal: Boolean,
): ArtistUiState {
    val isArtistBlocked = (blockState as? ArtistBlockState.Success)?.isBlocked == true
    val artistPage =
        remember(loadedArtistPage, isArtistBlocked) {
            if (isArtistBlocked) {
                loadedArtistPage?.copy(
                    artist =
                        loadedArtistPage.artist.copy(
                            playEndpoint = null,
                            shuffleEndpoint = null,
                            radioEndpoint = null,
                        ),
                    sections = emptyList(),
                )
            } else {
                loadedArtistPage
            }
        }
    val librarySongs = remember(loadedLibrarySongs, isArtistBlocked) { loadedLibrarySongs.takeUnless { isArtistBlocked }.orEmpty() }
    val libraryAlbums = remember(loadedLibraryAlbums, isArtistBlocked) { loadedLibraryAlbums.takeUnless { isArtistBlocked }.orEmpty() }

    return remember(artistPage, libraryArtist, librarySongs, libraryAlbums, blockState, showLocal) {
        ArtistUiState(
            artistPage = artistPage,
            libraryArtist = libraryArtist,
            librarySongs = librarySongs,
            libraryAlbums = libraryAlbums,
            blockState = blockState,
            showLocal = showLocal,
        )
    }
}

@Composable
fun rememberArtistActions(
    viewModel: ArtistViewModel,
    onShowLocalChange: (Boolean) -> Unit = {},
): ArtistActions {
    return remember(viewModel, onShowLocalChange) {
        ArtistActions(
            onBlock = { viewModel.onAction(ArtistAction.ToggleBlock) },
            onShare = { viewModel.onAction(ArtistAction.Share) },
            onShowLocal = onShowLocalChange,
        )
    }
}

@Composable
fun ArtistEffects(
    viewModel: ArtistViewModel,
    snackbarHostState: SnackbarHostState,
    context: Context,
    libraryArtist: Artist?,
    onShowLocalChange: (Boolean) -> Unit,
) {
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ArtistEvent.Share -> {
                    val shareIntent =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, event.link)
                        }
                    context.startActivity(Intent.createChooser(shareIntent, null))
                }

                is ArtistEvent.CopyLink -> {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.copy_link), event.link))
                    Toast.makeText(context, R.string.link_copied, Toast.LENGTH_SHORT).show()
                }

                is ArtistEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(context.getString(event.messageRes))
                }
            }
        }
    }

    LaunchedEffect(libraryArtist) {
        onShowLocalChange(libraryArtist?.artist?.isLocal == true)
    }
}

fun LazyListScope.artistShimmerItem(
    expandedHeight: Dp,
    topPadding: Dp,
) {
    item(key = ARTIST_KEY_SHIMMER, contentType = "shimmer") {
        ShimmerHost {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = topPadding),
            ) {
                Spacer(modifier = Modifier.height(expandedHeight * 0.55f))

                TextPlaceholder(
                    height = 32.dp,
                    modifier =
                        Modifier
                            .fillMaxWidth(0.5f)
                            .align(Alignment.CenterHorizontally),
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 48.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    repeat(3) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            TextPlaceholder(
                                height = 20.dp,
                                modifier = Modifier.width(40.dp),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            TextPlaceholder(
                                height = 14.dp,
                                modifier = Modifier.width(50.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val actionButtonShape =
                        rememberYumaCardShape(LocalYumaDesignTokens.current, radiusOverrideDp = 24f)
                    ButtonPlaceholder(
                        modifier =
                            Modifier
                                .size(48.dp),
                        shape = actionButtonShape,
                    )
                    ButtonPlaceholder(
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(48.dp),
                        shape = actionButtonShape,
                    )
                    repeat(2) {
                        ButtonPlaceholder(
                            modifier =
                                Modifier
                                    .size(48.dp),
                            shape = actionButtonShape,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }

            repeat(5) {
                ListItemPlaceHolder()
            }
        }
    }
}

fun showArtistOverflowMenu(
    menuState: MenuState,
    uiState: ArtistUiState,
    onAction: (ArtistAction) -> Unit,
) {
    val isArtistBlocked = (uiState.blockState as? ArtistBlockState.Success)?.isBlocked == true
    val blockActionEnabled =
        uiState.blockState !is ArtistBlockState.Loading &&
            (
                uiState.artistPage?.artist?.title.orEmpty().isNotBlank() ||
                    uiState.libraryArtist?.artist?.name.orEmpty().isNotBlank()
            )
    menuState.show {
        ArtistOverflowMenu(
            isBlocked = isArtistBlocked,
            blockActionEnabled = blockActionEnabled,
            onAction = { action ->
                onAction(action)
                menuState.dismiss()
            },
        )
    }
}

@Composable
fun ArtistOverflowMenu(
    isBlocked: Boolean,
    blockActionEnabled: Boolean,
    onAction: (ArtistAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    MenuSurfaceSection(
        modifier = modifier.padding(bottom = 24.dp),
    ) {
        ArtistOverflowMenuItem(
            text = stringResource(R.string.share),
            iconRes = R.drawable.ic_share,
            index = 0,
            count = ArtistOverflowMenuItemCount,
            onClick = { onAction(ArtistAction.Share) },
        )
        ArtistOverflowMenuItem(
            text = stringResource(R.string.copy_link),
            iconRes = R.drawable.copy,
            index = 1,
            count = ArtistOverflowMenuItemCount,
            onClick = { onAction(ArtistAction.CopyLink) },
        )
        ArtistOverflowMenuItem(
            text = stringResource(if (isBlocked) R.string.unblock_artist else R.string.block_artist),
            iconRes = R.drawable.block,
            index = 2,
            count = ArtistOverflowMenuItemCount,
            enabled = blockActionEnabled,
            onClick = { onAction(ArtistAction.ToggleBlock) },
        )
    }
}

@Composable
private fun ArtistOverflowMenuItem(
    text: String,
    iconRes: Int,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    NewMenuItem(
        headlineContent = {
            Text(text = text)
        },
        leadingContent = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
            )
        },
        onClick = onClick,
        enabled = enabled,
        index = index,
        count = count,
        modifier = modifier,
    )
}

private const val ArtistOverflowMenuItemCount = 3
