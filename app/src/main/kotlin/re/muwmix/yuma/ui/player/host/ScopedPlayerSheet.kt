/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.host

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import re.muwmix.yuma.R
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.playback.audio.AudioSignalPathState
import re.muwmix.yuma.spotify.SpotifyPageTargets
import re.muwmix.yuma.ui.PlayerViewModel
import re.muwmix.yuma.ui.component.lyrics.LocalParsedLyrics
import re.muwmix.yuma.ui.player.player_0.UnifiedPlayerSheetV2
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.player_0.sheets.PlayerArtistChoiceSheet

@Composable
internal fun ScopedPlayerSheet(
    playerViewModel: PlayerViewModel,
    playerConnection: PlayerConnection?,
    navController: NavController,
    bottomNavigationBarHeight: Dp,
    glassState: GlassState?,
    pureBlack: Boolean,
    blurRadius: Float,
    useRail: Boolean = false,
    dropState: MiniPlayerDropState = MiniPlayerDropState.Default,
    onExpansionFractionChanged: (Float) -> Unit,
    onSheetExpandedChanged: (Boolean) -> Unit,
) {
    val uiState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val queueState by playerViewModel.queueState.collectAsStateWithLifecycle()
    val audioSignalPath by playerConnection?.audioSignalPath?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(AudioSignalPathState()) }

    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val database = playerConnection?.database

    var showArtistChoiceSheet by rememberSaveable { mutableStateOf(false) }

    CompositionLocalProvider(LocalParsedLyrics provides playerViewModel.parsedLyrics) {
        UnifiedPlayerSheetV2(
            state = uiState,
            queueState = queueState,
            audioSignalPath = audioSignalPath,
            playbackProgress = playerViewModel.playbackProgress,
        onAction = { action ->
            when (action) {
                is PlayerAction.StartRadio -> {
                    playerConnection?.startRadioSeamlessly()
                }
                is PlayerAction.OpenArtist -> {
                    val currentMetadata = playerConnection?.mediaMetadata?.value
                        ?: playerConnection?.service?.currentMediaMetadata?.value
                    val artists = currentMetadata?.artists.orEmpty().filter { !it.id.isNullOrBlank() }
                    if (artists.size > 1) {
                        showArtistChoiceSheet = true
                    } else {
                        artists.firstOrNull()?.let { artist ->
                            val artistId = artist.id
                            if (SpotifyPageTargets.isYouTubeArtistId(artistId)) {
                                playerViewModel.requestSheetCollapse()
                                navController.navigate("artist/$artistId")
                            } else if (!artistId.isNullOrBlank() && database != null) {
                                coroutineScope.launch {
                                    val target =
                                        SpotifyPageTargets.artistId(
                                            songId = currentMetadata?.id.orEmpty(),
                                            artistId = artistId,
                                            artistName = artist.name,
                                            database = database,
                                        )
                                    if (target == null) {
                                        Toast.makeText(context, R.string.page_not_found_on_youtube, Toast.LENGTH_SHORT).show()
                                    } else {
                                        playerViewModel.requestSheetCollapse()
                                        navController.navigate("artist/$target")
                                    }
                                }
                            }
                        }
                    }
                }
                is PlayerAction.OpenAlbum -> {
                    val currentMetadata = playerConnection?.mediaMetadata?.value
                        ?: playerConnection?.service?.currentMediaMetadata?.value
                    val artists = currentMetadata?.artists.orEmpty().filter { !it.id.isNullOrBlank() }
                    val album =
                        playerConnection?.service?.currentMediaMetadata?.value?.album
                            ?: currentMetadata?.album
                    val albumId = album?.id
                    if (SpotifyPageTargets.isYouTubeAlbumId(albumId)) {
                        playerViewModel.requestSheetCollapse()
                        navController.navigate("album/$albumId")
                    } else if (!albumId.isNullOrBlank() && database != null) {
                        coroutineScope.launch {
                            val target =
                                SpotifyPageTargets.albumId(
                                    songId = currentMetadata?.id.orEmpty(),
                                    albumId = albumId,
                                    albumTitle = album.title,
                                    artistName = artists.firstOrNull()?.name,
                                    database = database,
                                )
                            if (target == null) {
                                Toast.makeText(context, R.string.page_not_found_on_youtube, Toast.LENGTH_SHORT).show()
                            } else {
                                playerViewModel.requestSheetCollapse()
                                navController.navigate("album/$target")
                            }
                        }
                    }
                }
                is PlayerAction.OpenQueueOrigin -> {
                    playerViewModel.requestSheetCollapse()
                    navController.navigate(action.route)
                }
                is PlayerAction.OpenEqualizer -> {
                    playerViewModel.requestSheetCollapse()
                    navController.navigate("settings/audio_lab/equalizer")
                }
                else -> playerViewModel.handleAction(action)
            }
        },
        onLyricsClick = { playerViewModel.setLyricsVisible(true) },
        onCloseLyricsClick = { playerViewModel.setLyricsVisible(false) },
        onOpenQueue = { playerViewModel.setQueueVisible(true) },
        onCloseQueueClick = { playerViewModel.setQueueVisible(false) },
        onSearchLyricsClick = { playerViewModel.fetchLyrics() },
        onSeek = { position -> playerViewModel.seekTo(position.toLong()) },
        onSeekStarted = { playerViewModel.onSeekStarted() },
        onBackgroundStyleChanged = { playerViewModel.setBlurBackgroundEnabled(it) },
        onImmersiveChanged = { playerViewModel.setImmersiveEnabled(it) },

        bottomBarHeight = bottomNavigationBarHeight,
        useRail = useRail,
        glassState = glassState,
        pureBlack = pureBlack,
        blurRadius = blurRadius,
        dropState = dropState,
        onExpansionFractionChanged = onExpansionFractionChanged,
        onSheetExpandedChanged = onSheetExpandedChanged,
        )
    }

    ScopedArtistChoiceSheet(
        isVisible = showArtistChoiceSheet,
        playerConnection = playerConnection,
        playerViewModel = playerViewModel,
        navController = navController,
        onDismiss = { showArtistChoiceSheet = false },
    )
}

@Composable
private fun ScopedArtistChoiceSheet(
    isVisible: Boolean,
    playerConnection: PlayerConnection?,
    playerViewModel: PlayerViewModel,
    navController: NavController,
    onDismiss: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val database = playerConnection?.database
    var lastMetadata by remember {
        mutableStateOf(
            playerConnection?.mediaMetadata?.value
                ?: playerConnection?.service?.currentMediaMetadata?.value,
        )
    }
    if (isVisible) {
        val collectedMetadata by playerConnection?.mediaMetadata?.collectAsStateWithLifecycle()
            ?: remember { mutableStateOf(playerConnection?.service?.currentMediaMetadata?.value) }
        LaunchedEffect(collectedMetadata) {
            lastMetadata = collectedMetadata
        }
    }
    val artists = remember(lastMetadata?.artists) {
        lastMetadata?.artists.orEmpty().filter { !it.id.isNullOrBlank() }
    }

    PlayerArtistChoiceSheet(
        isVisible = isVisible,
        artists = artists,
        onArtistSelect = { id ->
            val currentMetadata = lastMetadata
            val selectedArtist = artists.firstOrNull { it.id == id }
            if (SpotifyPageTargets.isYouTubeArtistId(id)) {
                playerViewModel.requestSheetCollapse()
                navController.navigate("artist/$id")
            } else if (selectedArtist != null && database != null) {
                coroutineScope.launch {
                    val target =
                        SpotifyPageTargets.artistId(
                            songId = currentMetadata?.id.orEmpty(),
                            artistId = id,
                            artistName = selectedArtist.name,
                            database = database,
                        )
                    if (target == null) {
                        Toast.makeText(context, R.string.page_not_found_on_youtube, Toast.LENGTH_SHORT).show()
                    } else {
                        playerViewModel.requestSheetCollapse()
                        navController.navigate("artist/$target")
                    }
                }
            }
        },
        onDismiss = onDismiss,
    )
}
