/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.menu

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.ui.main.LocalDownloadUtil
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.yumaFavoritePainter
import re.muwmix.yuma.constants.ArtistSeparatorsKey
import re.muwmix.yuma.constants.SpeedDialSongIdsKey
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.playback.ExoDownloadService
import re.muwmix.yuma.ui.component.YouTubeListItem
import re.muwmix.yuma.ui.menu.youtube.album.YouTubeAlbumAddToPlaylistDialog
import re.muwmix.yuma.ui.menu.youtube.album.YouTubeAlbumArtistSelectDialog
import re.muwmix.yuma.ui.menu.youtube.album.YouTubeAlbumErrorPlaylistAddDialog
import re.muwmix.yuma.ui.menu.youtube.album.YouTubeAlbumMenuContent
import re.muwmix.yuma.ui.menu.youtube.album.rememberYouTubeAlbumSplitArtists
import re.muwmix.yuma.ui.utils.HeaderDownloadItem
import re.muwmix.yuma.ui.utils.sendAddMissingDownloads
import re.muwmix.yuma.utils.SpeedDialPin
import re.muwmix.yuma.utils.SpeedDialPinType
import re.muwmix.yuma.utils.parseSpeedDialPins
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.utils.reportException
import re.muwmix.yuma.utils.serializeSpeedDialPins
import re.muwmix.yuma.utils.toggleSpeedDialPin

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("MutableCollectionMutableState")
@Composable
fun YouTubeAlbumMenu(
    albumItem: AlbumItem,
    navController: NavController,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val downloadUtil = LocalDownloadUtil.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val album by database.albumWithSongs(albumItem.id).collectAsState(initial = null)
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        database.album(albumItem.id).collect { album ->
            if (album == null) {
                YouTube
                    .album(albumItem.id)
                    .onSuccess { albumPage ->
                        database.transaction {
                            insert(albumPage)
                        }
                    }.onFailure {
                        reportException(it)
                    }
            }
        }
    }

    var downloadState by remember {
        mutableIntStateOf(Download.STATE_STOPPED)
    }

    LaunchedEffect(album) {
        val songs = album?.songs?.map { it.id } ?: return@LaunchedEffect
        downloadUtil.downloads.collect { downloads ->
            downloadState =
                if (songs.all { downloads[it]?.state == Download.STATE_COMPLETED }) {
                    Download.STATE_COMPLETED
                } else if (songs.all {
                        downloads[it]?.state == Download.STATE_QUEUED ||
                            downloads[it]?.state == Download.STATE_DOWNLOADING ||
                            downloads[it]?.state == Download.STATE_COMPLETED
                    }
                ) {
                    Download.STATE_DOWNLOADING
                } else {
                    Download.STATE_STOPPED
                }
        }
    }

    val (artistSeparators) = rememberPreference(ArtistSeparatorsKey, defaultValue = ",;/&")
    val (speedDialSongIds, onSpeedDialSongIdsChange) = rememberPreference(SpeedDialSongIdsKey, "")
    val speedDialPins = remember(speedDialSongIds) { parseSpeedDialPins(speedDialSongIds) }
    val albumPin = remember(albumItem.id) { SpeedDialPin(type = SpeedDialPinType.ALBUM, id = albumItem.id) }
    val isInSpeedDial =
        remember(speedDialPins, albumPin) {
            speedDialPins.any { it.type == albumPin.type && it.id == albumPin.id }
        }

    val splitArtists = rememberYouTubeAlbumSplitArtists(album?.artists, artistSeparators)

    var showChoosePlaylistDialog by rememberSaveable { mutableStateOf(false) }
    var showErrorPlaylistAddDialog by rememberSaveable { mutableStateOf(false) }
    var showSelectArtistDialog by rememberSaveable { mutableStateOf(false) }
    val notAddedList by remember { mutableStateOf(mutableListOf<Song>()) }

    YouTubeAlbumAddToPlaylistDialog(
        isVisible = showChoosePlaylistDialog,
        songIds = album?.songs?.map { it.id }.orEmpty(),
        onDismiss = { showChoosePlaylistDialog = false },
    )

    YouTubeAlbumErrorPlaylistAddDialog(
        isVisible = showErrorPlaylistAddDialog,
        notAddedList = notAddedList,
        onDismiss = {
            showErrorPlaylistAddDialog = false
            onDismiss()
        },
    )

    YouTubeAlbumArtistSelectDialog(
        isVisible = showSelectArtistDialog,
        splitArtists = splitArtists,
        onDismiss = { showSelectArtistDialog = false },
        onSelectArtist = { artistId ->
            navController.navigate("artist/$artistId")
            showSelectArtistDialog = false
            onDismiss()
        },
    )

    YouTubeListItem(
        item = albumItem,
        badges = {},
        trailingContent = {
            IconButton(
                onClick = {
                    database.query {
                        album?.album?.toggleLike()?.let(::update)
                    }
                },
            ) {
                Icon(
                    painter = yumaFavoritePainter(isLiked = album?.album?.bookmarkedAt != null),
                    tint = if (album?.album?.bookmarkedAt != null) MaterialTheme.colorScheme.error else LocalContentColor.current,
                    contentDescription = null,
                )
            }
        },
    )

    Spacer(modifier = Modifier.height(16.dp))

    YouTubeAlbumMenuContent(
        albumItem = albumItem,
        album = album,
        isInSpeedDial = isInSpeedDial,
        downloadState = downloadState,
        downloads = downloadUtil.downloads.value,
        playerConnection = playerConnection,
        context = context,
        onDismiss = onDismiss,
        onAddToPlaylist = { showChoosePlaylistDialog = true },
        onToggleSpeedDial = {
            coroutineScope.launch {
                val shouldTogglePin =
                    if (isInSpeedDial) {
                        true
                    } else {
                        withContext(Dispatchers.IO) {
                            if (album != null) {
                                true
                            } else {
                                val result = YouTube.album(albumItem.id)
                                result
                                    .onSuccess { albumPage ->
                                        database.transaction {
                                            insert(albumPage)
                                        }
                                    }.onFailure(::reportException)
                                result.isSuccess
                            }
                        }
                    }

                if (!shouldTogglePin) return@launch

                val updatedPins = toggleSpeedDialPin(speedDialPins, albumPin)
                onSpeedDialSongIdsChange(serializeSpeedDialPins(updatedPins))
                onDismiss()
            }
        },
        onViewArtist = {
            if (splitArtists.size == 1 && splitArtists[0].originalArtist != null) {
                navController.navigate("artist/${splitArtists[0].originalArtist!!.id}")
                onDismiss()
            } else {
                showSelectArtistDialog = true
            }
        },
    )
}
