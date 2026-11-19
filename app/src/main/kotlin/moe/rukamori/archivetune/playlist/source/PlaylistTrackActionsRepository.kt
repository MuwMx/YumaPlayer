/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import moe.rukamori.archivetune.constants.LikeSource
import moe.rukamori.archivetune.db.entities.SongEntity
import moe.rukamori.archivetune.spotify.models.SpotifyTrack

/**
 * Domain boundary for toggling per-track like state (Room/Online and Spotify)
 * and fetching per-track view counts so ViewModels and leaf Composables never
 * touch `MusicDatabase`, `SyncUtils`, or `YouTube` directly.
 */
interface PlaylistTrackActionsRepository {
    suspend fun toggleSongLike(
        seed: SongEntity,
        source: LikeSource,
    )

    suspend fun toggleSpotifyTrackLike(track: SpotifyTrack)

    suspend fun fetchViewCount(videoId: String): Int?
}
