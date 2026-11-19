/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import kotlinx.coroutines.flow.Flow

/**
 * Immutable domain snapshot of row-badge membership (liked, in-library,
 * Spotify-liked + scoped Spotify→YouTube bridge). Mapped to an `@Immutable`
 * UI model at the ViewModel boundary.
 */
data class PlaylistBadgeSnapshot(
    val likedIds: Set<String> = emptySet(),
    val inLibraryIds: Set<String> = emptySet(),
    val spotifyLikedIds: Set<String> = emptySet(),
    val matchBySpotifyId: Map<String, String> = emptyMap(),
)

/**
 * Observes badge membership in the data layer on `Dispatchers.IO`, scoping
 * `spotify_match` queries strictly to the visible Spotify track IDs instead of
 * pulling the entire table.
 */
interface PlaylistBadgeRepository {
    fun observeBadges(visibleSpotifyIds: Flow<Set<String>>): Flow<PlaylistBadgeSnapshot>
}
