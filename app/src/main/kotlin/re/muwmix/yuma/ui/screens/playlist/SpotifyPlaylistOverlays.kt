/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 * Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.screens.playlist

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.PlaylistSongSortType
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyPlaybackResolver
import moe.rukamori.archivetune.spotify.auth.SpotifyAuthManager
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.ui.component.MenuSurfaceSection
import moe.rukamori.archivetune.ui.component.NewMenuItem
import moe.rukamori.archivetune.ui.component.YumaDropdownMenu
import moe.rukamori.archivetune.ui.component.YumaDropdownMenuItem
import moe.rukamori.archivetune.ui.component.YumaSortPill
import timber.log.Timber
import java.text.Collator


private val SPOTIFY_PLAYLIST_SORT_TYPES =
    listOf(
        PlaylistSongSortType.CUSTOM,
        PlaylistSongSortType.NAME,
        PlaylistSongSortType.ARTIST,
        PlaylistSongSortType.CREATE_DATE,
    )

@Composable
internal fun SpotifyPlaylistSortHeader(
    sortType: PlaylistSongSortType,
    sortDescending: Boolean,
    onSortTypeChange: (PlaylistSongSortType) -> Unit,
    onSortDescendingChange: (Boolean) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val sortTypeLabelRes = { type: PlaylistSongSortType ->
        when (type) {
            PlaylistSongSortType.CUSTOM -> R.string.sort_by_custom
            PlaylistSongSortType.NAME -> R.string.sort_by_name
            PlaylistSongSortType.ARTIST -> R.string.sort_by_artist
            PlaylistSongSortType.CREATE_DATE -> R.string.sort_by_create_date
            PlaylistSongSortType.PLAY_TIME -> R.string.sort_by_play_time
        }
    }

    Box(modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp)) {
        YumaSortPill(
            sortTypeLabel = stringResource(sortTypeLabelRes(sortType)),
            sortDescending = sortDescending,
            onSortTypeClick = { menuExpanded = true },
            onSortDescendingToggle = { onSortDescendingChange(!sortDescending) },
            showSortDirection = sortType != PlaylistSongSortType.CUSTOM,
        )

        YumaDropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier.widthIn(min = 172.dp),
        ) {
            SPOTIFY_PLAYLIST_SORT_TYPES.forEach { type ->
                YumaDropdownMenuItem(
                    text = stringResource(sortTypeLabelRes(type)),
                    selected = sortType == type,
                    onClick = {
                        onSortTypeChange(type)
                        menuExpanded = false
                    },
                )
            }
        }
    }
}

internal fun sortSpotifyPlaylistTracks(
    tracks: List<SpotifyTrack>,
    sortType: PlaylistSongSortType,
    sortDescending: Boolean,
): List<SpotifyTrack> {
    if (tracks.isEmpty() || sortType == PlaylistSongSortType.CUSTOM) return tracks
    val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
    val comparator =
        Comparator<Pair<Int, SpotifyTrack>> { (indexA, trackA), (indexB, trackB) ->
            val cmp =
                when (sortType) {
                    PlaylistSongSortType.NAME -> {
                        val c = collator.compare(trackA.name, trackB.name)
                        if (sortDescending) -c else c
                    }
                    PlaylistSongSortType.ARTIST -> {
                        val artistA = trackA.artists.joinToString(", ") { it.name }
                        val artistB = trackB.artists.joinToString(", ") { it.name }
                        val c = collator.compare(artistA, artistB)
                        if (sortDescending) -c else c
                    }
                    PlaylistSongSortType.CREATE_DATE -> {
                        val dateA = trackA.album?.releaseDate?.takeIf { it.isNotBlank() }
                        val dateB = trackB.album?.releaseDate?.takeIf { it.isNotBlank() }
                        when {
                            dateA == null && dateB == null -> 0
                            dateA == null -> 1
                            dateB == null -> -1
                            else -> {
                                val c = dateA.compareTo(dateB)
                                if (sortDescending) -c else c
                            }
                        }
                    }
                    else -> 0
                }
            if (cmp != 0) cmp else indexA.compareTo(indexB)
        }
    return tracks
        .mapIndexed { index, track -> index to track }
        .sortedWith(comparator)
        .map { it.second }
}

@Composable
internal fun SpotifyPlaylistSelectionMenu(
    selectedTracks: List<SpotifyTrack>,
    playlistId: String?,
    canModifyTracks: Boolean,
    onAddToPlaylist: () -> Unit,
    onReload: () -> Unit,
    onClearSelection: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val database = playerConnection?.service?.database ?: LocalDatabase.current
    val scope = rememberCoroutineScope()

    val canRemoveFromPlaylist =
        canModifyTracks &&
            !playlistId.isNullOrBlank() &&
            Spotify.isAuthenticated() &&
            selectedTracks.any { it.id.isNotBlank() }
    val itemCount = (if (playerConnection != null) 2 else 0) + 1 + (if (canRemoveFromPlaylist) 1 else 0)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        MenuSurfaceSection {
            var idx = 0
            if (playerConnection != null) {
                NewMenuItem(
                    headlineContent = { Text(text = stringResource(R.string.play_next)) },
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.playlist_play),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDismiss()
                        onClearSelection()
                        scope.launch {
                            val items =
                                withContext(Dispatchers.IO) {
                                    selectedTracks.mapNotNull { track ->
                                        SpotifyPlaybackResolver.resolveToMediaItem(track, database)
                                    }
                                }
                            if (items.isNotEmpty()) {
                                withContext(Dispatchers.Main) {
                                    playerConnection.playNext(items)
                                }
                            }
                        }
                    },
                    index = idx++,
                    count = itemCount,
                )
                NewMenuItem(
                    headlineContent = { Text(text = stringResource(R.string.add_to_queue)) },
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.queue_music),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDismiss()
                        onClearSelection()
                        scope.launch {
                            val items =
                                withContext(Dispatchers.IO) {
                                    selectedTracks.mapNotNull { track ->
                                        SpotifyPlaybackResolver.resolveToMediaItem(track, database)
                                    }
                                }
                            if (items.isNotEmpty()) {
                                withContext(Dispatchers.Main) {
                                    playerConnection.addToQueue(items)
                                }
                            }
                        }
                    },
                    index = idx++,
                    count = itemCount,
                )
            }
            NewMenuItem(
                headlineContent = { Text(text = stringResource(R.string.add_to_playlist)) },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.playlist_add),
                        contentDescription = null,
                    )
                },
                onClick = onAddToPlaylist,
                index = idx++,
                count = itemCount,
            )
            if (canRemoveFromPlaylist) {
                NewMenuItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.remove_from_playlist),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.delete),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        val targetPlaylistId = playlistId
                        val refs =
                            selectedTracks.mapNotNull { track ->
                                track.id.takeIf { it.isNotBlank() }?.let { id ->
                                    Spotify.PlaylistItemRef(uri = id, uid = "")
                                }
                            }
                        if (refs.isEmpty()) return@NewMenuItem
                        scope.launch(Dispatchers.IO) {
                            val first = Spotify.removeTracksFromPlaylist(targetPlaylistId, refs)
                            val result =
                                if ((first.exceptionOrNull() as? Spotify.SpotifyException)?.statusCode == 401 &&
                                    SpotifyAuthManager.get(context).refreshAccessToken().isSuccess
                                ) {
                                    Spotify.removeTracksFromPlaylist(targetPlaylistId, refs)
                                } else {
                                    first
                                }
                            if (result.isSuccess) {
                                Timber.tag("SpotifySync").i("remove_tracks count=%d outcome=ok", refs.size)
                            } else {
                                val err = result.exceptionOrNull()
                                Timber.tag("SpotifySync").w(
                                    "remove_tracks count=%d outcome=error error=%s",
                                    refs.size,
                                    err?.let { it::class.simpleName } ?: "Unknown",
                                )
                            }
                            withContext(Dispatchers.Main) {
                                if (result.isSuccess) {
                                    onClearSelection()
                                    onDismiss()
                                    onReload()
                                } else {
                                    Toast.makeText(context, R.string.spotify_playlist_action_failed, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    index = idx,
                    count = itemCount,
                )
            }
        }
    }
}
