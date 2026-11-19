/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.resolvers

import moe.rukamori.archivetune.constants.PlaybackSource
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.playlist.cache.TrackFormatLengthLookup
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackTrackFormatLengthLookup
    @Inject
    constructor(
        private val database: MusicDatabase,
    ) : TrackFormatLengthLookup {
        override suspend fun contentLengthFor(
            mediaId: String,
            source: PlaybackSource,
        ): Long = database.getFormatForSource(mediaId, source)?.contentLength?.takeIf { it > 0L } ?: -1L
    }
