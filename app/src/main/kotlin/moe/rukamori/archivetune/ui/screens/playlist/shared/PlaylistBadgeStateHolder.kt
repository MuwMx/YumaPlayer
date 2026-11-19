/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.shared

import androidx.compose.runtime.Immutable
import moe.rukamori.archivetune.playlist.source.PlaylistBadgeSnapshot
import moe.rukamori.archivetune.spotify.SPOTIFY_PLACEHOLDER_PREFIX

/**
 * Immutable UI snapshot of row-badge membership (liked, in-library,
 * Spotify-liked + scoped Spotify→YouTube bridge). Produced in the data/VM
 * layer by [moe.rukamori.archivetune.playlist.source.PlaylistBadgeRepository]
 * so Composables never subscribe to DAOs directly.
 */
@Immutable
data class PlaylistBadgesState(
    val likedIds: Set<String> = emptySet(),
    val inLibraryIds: Set<String> = emptySet(),
    val spotifyLikedIds: Set<String> = emptySet(),
    val matchBySpotifyId: Map<String, String> = emptyMap(),
) {
    /** Union like flag (`song.liked`) for online rows. */
    fun isLiked(songId: String): Boolean = songId in likedIds

    fun isInLibrary(songId: String): Boolean = songId in inLibraryIds

    /**
     * Spotify-side like state (`likedSpotify`). [rawSpotifyId] is the track's
     * raw base62 id; matches may be keyed raw or `"spotify:track:"`-prefixed.
     */
    fun isSpotifyLiked(rawSpotifyId: String): Boolean {
        if (rawSpotifyId.isBlank()) return false
        if ("$SPOTIFY_PLACEHOLDER_PREFIX$rawSpotifyId" in spotifyLikedIds) return true
        if ("spotify:track:$rawSpotifyId" in spotifyLikedIds) return true
        val youtubeId =
            matchBySpotifyId[rawSpotifyId]
                ?: matchBySpotifyId["spotify:track:$rawSpotifyId"]
        return youtubeId != null && youtubeId in spotifyLikedIds
    }

    companion object {
        val Empty = PlaylistBadgesState()

        fun fromSnapshot(snapshot: PlaylistBadgeSnapshot): PlaylistBadgesState =
            PlaylistBadgesState(
                likedIds = snapshot.likedIds,
                inLibraryIds = snapshot.inLibraryIds,
                spotifyLikedIds = snapshot.spotifyLikedIds,
                matchBySpotifyId = snapshot.matchBySpotifyId,
            )
    }
}
