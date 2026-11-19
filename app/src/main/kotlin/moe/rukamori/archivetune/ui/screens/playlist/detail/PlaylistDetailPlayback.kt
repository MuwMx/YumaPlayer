/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.playback.queues.Queue
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.playlist.source.OnlinePlaylistEndpoints
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.playlist.source.PlaylistTrackOrigin
import moe.rukamori.archivetune.spotify.spotifyAwareQueue
import moe.rukamori.archivetune.spotify.toPlaceholderId
import moe.rukamori.archivetune.spotify.toPlaceholderMetadata

/**
 * Factory creating Media3 playback [Queue] instances from domain-layer
 * [WatchEndpoint]s so `playlist/source/` never imports `playback/`.
 */
internal object OnlinePlaylistQueueFactory {
    fun createPlaylistQueue(endpoint: WatchEndpoint): Queue = YouTubeQueue.playlist(endpoint)

    fun createRadioQueue(endpoint: WatchEndpoint): Queue = YouTubeQueue(endpoint)
}

/**
 * Hero PLAY — origin-accurate across all playlist routes.
 */
internal fun onPlaylistDetailPlay(
    routeKind: PlaylistRouteKind,
    onlineEndpoints: OnlinePlaylistEndpoints,
    playerConnection: PlayerConnection,
    title: String,
    tracks: List<PlaylistTrack>,
) {
    onlineEndpoints.playEndpoint?.let { endpoint ->
        playerConnection.playQueue(OnlinePlaylistQueueFactory.createPlaylistQueue(endpoint))
        return
    }
    if (routeKind is PlaylistRouteKind.Spotify) {
        playPlaylistDetailQueue(
            playerConnection = playerConnection,
            title = title,
            tracks = tracks,
            shuffled = false,
            startIndex = 0,
        )
        return
    }
    playerConnection.playQueue(
        ListQueue(
            title = title,
            items = tracks.mapNotNull { it.toPlaylistMediaItem() },
        ),
    )
}

/**
 * Hero SHUFFLE — origin-accurate across all playlist routes.
 */
internal fun onPlaylistDetailShuffle(
    routeKind: PlaylistRouteKind,
    onlineEndpoints: OnlinePlaylistEndpoints,
    playerConnection: PlayerConnection,
    title: String,
    tracks: List<PlaylistTrack>,
) {
    onlineEndpoints.shuffleEndpoint?.let { endpoint ->
        playerConnection.playQueue(OnlinePlaylistQueueFactory.createPlaylistQueue(endpoint))
        return
    }
    if (routeKind is PlaylistRouteKind.Spotify) {
        playPlaylistDetailQueue(
            playerConnection = playerConnection,
            title = title,
            tracks = tracks,
            shuffled = true,
            startIndex = 0,
        )
        return
    }
    playerConnection.playQueue(
        ListQueue(
            title = title,
            items = tracks.shuffled().mapNotNull { it.toPlaylistMediaItem() },
        ),
    )
}

/**
 * Hero RADIO (for online "LM" playlists with a radio endpoint).
 */
internal fun onPlaylistDetailRadio(
    onlineEndpoints: OnlinePlaylistEndpoints,
    playerConnection: PlayerConnection,
) {
    val endpoint = onlineEndpoints.radioEndpoint ?: return
    playerConnection.playQueue(OnlinePlaylistQueueFactory.createRadioQueue(endpoint))
}

/**
 * Unified playback core for Spotify placeholder-bearing playlists.
 */
internal fun playPlaylistDetailQueue(
    playerConnection: PlayerConnection,
    title: String,
    tracks: List<PlaylistTrack>,
    shuffled: Boolean,
    startIndex: Int,
) {
    val queueTracks = if (shuffled) tracks.shuffled() else tracks
    if (queueTracks.isEmpty()) return
    val items = queueTracks.mapNotNull { track -> track.toPlaylistQueueMetadata() }
    if (items.isEmpty()) return
    val requestedStartId =
        (queueTracks.getOrNull(startIndex)?.origin as? PlaylistTrackOrigin.Spotify)
            ?.track
            ?.toPlaceholderId()
    val queueStart =
        when {
            requestedStartId != null -> items.indexOfFirst { it.id == requestedStartId }.takeIf { it >= 0 } ?: return
            startIndex == 0 -> 0
            else -> return
        }

    val requestToken = playerConnection.beginPlayQueueRequest()
    playerConnection.playQueueIfCurrent(
        spotifyAwareQueue(
            title = title,
            items = items,
            startIndex = queueStart,
        ),
        generation = requestToken,
    )
}

internal fun PlaylistTrack.toPlaylistQueueMetadata(): MediaMetadata? =
    when (val origin = origin) {
        is PlaylistTrackOrigin.Spotify -> origin.track.toPlaceholderMetadata()
        is PlaylistTrackOrigin.Local,
        is PlaylistTrackOrigin.Online,
        is PlaylistTrackOrigin.Auto,
        is PlaylistTrackOrigin.Cache,
        is PlaylistTrackOrigin.Top,
        -> null
    }

internal fun onPlaylistDetailAddToQueue(
    playerConnection: PlayerConnection,
    tracks: List<PlaylistTrack>,
) {
    playerConnection.addToQueue(
        items = tracks.mapNotNull { it.toPlaylistMediaItem() },
    )
}
