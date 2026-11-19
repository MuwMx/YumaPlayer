/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.cache

import moe.rukamori.archivetune.constants.PlaybackSource

/**
 * Domain boundary for resolving persisted content-lengths per playback source,
 * keeping `playlist/` decoupled from `playback/resolvers/`.
 */
interface TrackFormatLengthLookup {
    suspend fun contentLengthFor(
        mediaId: String,
        source: PlaybackSource,
    ): Long
}
