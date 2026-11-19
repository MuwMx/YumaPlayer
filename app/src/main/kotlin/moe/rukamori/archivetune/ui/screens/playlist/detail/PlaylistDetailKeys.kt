/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.playlist.source.PlaylistTrackOrigin

/**
 * Computes stable, index-independent LazyColumn keys for [tracks].
 *
 * Every origin uses its natural stable identifier:
 * - [PlaylistTrackOrigin.Local]   -> `origin.playlistSong.map.id` (Room PK)
 * - [PlaylistTrackOrigin.Online]  -> `origin.songItem.setVideoId ?: origin.songItem.id`
 * - [PlaylistTrackOrigin.Spotify] -> `"spotify_${origin.track.id}"`
 * - [PlaylistTrackOrigin.Auto]    -> `"auto_${origin.song.id}"`
 * - [PlaylistTrackOrigin.Cache]   -> `"cache_${origin.cachedSong.id}"`
 * - [PlaylistTrackOrigin.Top]     -> `"top_${origin.song.id}"`
 *
 * When a playlist legitimately contains duplicate entries with the same base
 * key (e.g. a Spotify playlist containing the same track multiple times), only
 * the 2nd+ occurrence receives a `#dupN` suffix so LazyColumn never crashes on
 * duplicate keys while unique tracks keep completely stable keys across edits
 * and reorders.
 */
internal fun playlistDetailTrackKeys(tracks: List<PlaylistTrack>): List<Any> {
    if (tracks.isEmpty()) return emptyList()
    val seenCounts = HashMap<Any, Int>(tracks.size)
    return tracks.map { track ->
        val baseKey = playlistDetailBaseTrackKey(track)
        val occurrence = seenCounts.getOrDefault(baseKey, 0)
        seenCounts[baseKey] = occurrence + 1
        if (occurrence == 0) {
            baseKey
        } else {
            "${baseKey}_dup$occurrence"
        }
    }
}

/**
 * Base stable key for a single [PlaylistTrack] without list-index suffixes.
 */
internal fun playlistDetailBaseTrackKey(track: PlaylistTrack): Any =
    when (val origin = track.origin) {
        is PlaylistTrackOrigin.Local -> origin.playlistSong.map.id
        is PlaylistTrackOrigin.Online -> origin.songItem.setVideoId ?: origin.songItem.id
        is PlaylistTrackOrigin.Spotify -> "spotify_${origin.track.id}"
        is PlaylistTrackOrigin.Auto -> "auto_${origin.song.id}"
        is PlaylistTrackOrigin.Cache -> "cache_${origin.cachedSong.id}"
        is PlaylistTrackOrigin.Top -> "top_${origin.song.id}"
    }
