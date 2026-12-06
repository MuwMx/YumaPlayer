/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlistcopy

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.spotify.MatchPriority
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyPlaceholders
import moe.rukamori.archivetune.spotify.SpotifyPlaybackResolver
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.toPlaceholderMetadata
import moe.rukamori.archivetune.spotify.toPlaceholderSpotifyTrack
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

class PlaylistCopier internal constructor(
    private val database: MusicDatabase,
    private val spotifyReader: SpotifyPlaylistReader,
    private val personalReader: PersonalPlaylistReader,
    private val youTubeReader: YouTubePlaylistReader,
    private val writer: PlaylistCopyWriter,
    private val resolveSpotifyTrack: suspend (SpotifyTrack) -> MediaMetadata?,
    private val resolveToSpotifyTrackId: suspend (CopyTrack) -> String?,
) {
    internal constructor(
        database: MusicDatabase,
        spotifyReader: SpotifyPlaylistReader,
        personalReader: PersonalPlaylistReader,
        youTubeReader: YouTubePlaylistReader,
        writer: PlaylistCopyWriter,
        resolveSpotifyTrack: suspend (SpotifyTrack) -> MediaMetadata?,
    ) : this(database, spotifyReader, personalReader, youTubeReader, writer, resolveSpotifyTrack, { null })

    @Inject
    constructor(
        database: MusicDatabase,
        spotifyReader: SpotifyPlaylistReader,
        personalReader: PersonalPlaylistReader,
        youTubeReader: YouTubePlaylistReader,
        writer: PlaylistCopyWriter,
    ) : this(
        database,
        spotifyReader,
        personalReader,
        youTubeReader,
        writer,
        { track ->
            SpotifyPlaybackResolver.resolveToMetadata(
                track = track,
                database = database,
                priority = MatchPriority.UPCOMING,
                throwOnSearchFailure = true,
            )
        },
        { track ->
            resolveSpotifyIdForCopyTrack(track, database)
        },
    )

    suspend fun copy(
        request: PlaylistCopyRequest,
        onProgress: (PlaylistCopyProgress) -> Unit = {},
    ): PlaylistCopyState =
        try {
            copyOrThrow(request, onProgress)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Copy failed")
            PlaylistCopyState.Failure()
        }

    private suspend fun copyOrThrow(
        request: PlaylistCopyRequest,
        onProgress: (PlaylistCopyProgress) -> Unit,
    ): PlaylistCopyState {
        val destination = request.destination
        val existingTarget =
            (destination as? PlaylistCopyDestination.Existing)?.let {
                database.getPlaylistById(it.playlistId) ?: error("The playlist to copy into no longer exists")
            }
        val toSpotify = destination is PlaylistCopyDestination.NewSpotify
        val toYouTube = destination is PlaylistCopyDestination.NewYouTube || existingTarget?.playlist?.browseId != null
        val remoteTarget = toYouTube || toSpotify

        onProgress(PlaylistCopyProgress(PlaylistCopyStage.READING))
        val source = readSource(request.source, toYouTube = toYouTube, toSpotify = toSpotify, onProgress = onProgress)
        val (uploadable, localFiles) = source.matched.partition { !remoteTarget || !it.isLocalFile }
        val failed =
            source.failed +
                localFiles.map {
                    CopyFailure(
                        title = it.metadata?.title ?: it.songId,
                        artist = it.metadata?.artists?.joinToString { artist -> artist.name }.orEmpty(),
                        reason = CopyFailureReason.LOCAL_FILE,
                    )
                }
        if (uploadable.isEmpty()) return PlaylistCopyState.Failure(failed)

        onProgress(PlaylistCopyProgress(PlaylistCopyStage.WRITING, total = uploadable.size))
        val thumbnailUrl = request.source.thumbnailUrl
        val written =
            when (destination) {
                is PlaylistCopyDestination.NewPersonal ->
                    writer.createPersonal(destination.name, destination.sourceSpotifyId, thumbnailUrl, uploadable)
                is PlaylistCopyDestination.NewYouTube ->
                    writer.createYouTube(destination.name, thumbnailUrl, uploadable)
                is PlaylistCopyDestination.NewSpotify ->
                    writer.createSpotify(destination.name, uploadable)
                is PlaylistCopyDestination.Existing -> {
                    val added =
                        if (toYouTube) {
                            writer.appendYouTube(destination.playlistId, uploadable)
                        } else {
                            writer.appendPersonal(destination.playlistId, uploadable)
                        }
                    PlaylistWrite(destination.playlistId, added)
                }
            }
        return PlaylistCopyState.Success(PlaylistCopyResult(written.playlistId, written.added, failed))
    }

    suspend fun editableCopyDestination(
        spotifyId: String,
        name: String,
    ): PlaylistCopyDestination =
        database.playlistBySpotifySourceId(spotifyId)?.let { PlaylistCopyDestination.Existing(it.id) }
            ?: PlaylistCopyDestination.NewPersonal(name, sourceSpotifyId = spotifyId)

    private suspend fun readSource(
        source: PlaylistCopySource,
        toYouTube: Boolean,
        toSpotify: Boolean,
        onProgress: (PlaylistCopyProgress) -> Unit,
    ): CopyMatchResult =
        when (source) {
            is PlaylistCopySource.Spotify -> {
                val tracks = spotifyReader.read(source.playlistId)
                if (toYouTube) {
                    matchSpotifyTracks(tracks, resolveSpotifyTrack) { completed ->
                        onProgress(PlaylistCopyProgress(PlaylistCopyStage.MATCHING, completed, tracks.size))
                    }
                } else {
                    val placeholders = tracks.mapNotNull { it.toPlaceholderMetadata() }
                    CopyMatchResult(placeholders.map { CopyTrack(songId = it.id, metadata = it) }, emptyList())
                }
            }
            is PlaylistCopySource.Personal -> {
                val tracks = personalReader.read(source.playlistId)
                when {
                    toYouTube -> matchPlaceholders(tracks, onProgress)
                    toSpotify -> matchTracksForSpotify(tracks, onProgress)
                    else -> CopyMatchResult(tracks, emptyList())
                }
            }
            is PlaylistCopySource.YouTube -> {
                val tracks = youTubeReader.read(source.browseId)
                if (toSpotify) matchTracksForSpotify(tracks, onProgress) else CopyMatchResult(tracks, emptyList())
            }
        }

    private suspend fun matchTracksForSpotify(
        tracks: List<CopyTrack>,
        onProgress: (PlaylistCopyProgress) -> Unit,
    ): CopyMatchResult {
        val toResolve = tracks.filter { !it.isLocalFile && !SpotifyPlaceholders.isPlaceholder(it.songId) }
        val resolvedBySongId =
            if (toResolve.isEmpty()) {
                emptyMap()
            } else {
                withContext(Dispatchers.IO) {
                    val permits = Semaphore(4)
                    val completed = AtomicInteger()
                    coroutineScope {
                        toResolve
                            .map { track ->
                                async {
                                    val result =
                                        permits.withPermit {
                                            try {
                                                resolveToSpotifyTrackId(track)?.let { id -> SpotifyMatch.Found(id) }
                                                    ?: SpotifyMatch.NotFound
                                            } catch (_: IOException) {
                                                SpotifyMatch.SearchFailed
                                            }
                                        }
                                    onProgress(PlaylistCopyProgress(PlaylistCopyStage.MATCHING, completed.incrementAndGet(), toResolve.size))
                                    track.songId to result
                                }
                            }.awaitAll()
                            .toMap()
                    }
                }
            }

        val matched = ArrayList<CopyTrack>(tracks.size)
        val failed = ArrayList<CopyFailure>()
        tracks.forEach { track ->
            when {
                track.isLocalFile -> matched += track
                SpotifyPlaceholders.isPlaceholder(track.songId) -> {
                    val spotifyId = track.songId.removePrefix("spotify:")
                    matched += CopyTrack(songId = "spotify:track:$spotifyId", metadata = track.metadata)
                }
                else -> {
                    when (val match = resolvedBySongId[track.songId]) {
                        is SpotifyMatch.Found ->
                            matched += CopyTrack(songId = "spotify:track:${match.spotifyId}", metadata = track.metadata)
                        SpotifyMatch.NotFound, null ->
                            failed += track.toCopyFailure(CopyFailureReason.NO_MATCH)
                        SpotifyMatch.SearchFailed ->
                            failed += track.toCopyFailure(CopyFailureReason.SEARCH_FAILED)
                    }
                }
            }
        }
        return CopyMatchResult(matched, failed)
    }

    private sealed interface SpotifyMatch {
        data class Found(
            val spotifyId: String,
        ) : SpotifyMatch

        data object NotFound : SpotifyMatch

        data object SearchFailed : SpotifyMatch
    }

    private suspend fun matchPlaceholders(
        tracks: List<CopyTrack>,
        onProgress: (PlaylistCopyProgress) -> Unit,
    ): CopyMatchResult {
        val placeholders = tracks.filter { SpotifyPlaceholders.isPlaceholder(it.songId) && it.metadata != null }
        if (placeholders.isEmpty()) return CopyMatchResult(tracks, emptyList())

        val matches =
            resolveSpotifyTracks(placeholders.map { it.metadata!!.toPlaceholderSpotifyTrack() }, resolveSpotifyTrack) { completed ->
                onProgress(PlaylistCopyProgress(PlaylistCopyStage.MATCHING, completed, placeholders.size))
            }
        val matchByPlaceholder = placeholders.map { it.songId }.zip(matches).toMap()
        val matched = ArrayList<CopyTrack>(tracks.size)
        val failed = ArrayList<CopyFailure>()
        tracks.forEach { track ->
            when (val match = matchByPlaceholder[track.songId]) {
                null -> matched += track
                is TrackMatch.Found -> matched += CopyTrack(songId = match.metadata.id, metadata = match.metadata)
                TrackMatch.NotFound -> failed += track.toCopyFailure(CopyFailureReason.NO_MATCH)
                TrackMatch.SearchFailed -> failed += track.toCopyFailure(CopyFailureReason.SEARCH_FAILED)
            }
        }
        return CopyMatchResult(matched, failed)
    }

    private fun CopyTrack.toCopyFailure(reason: CopyFailureReason) =
        CopyFailure(
            title = metadata?.title ?: songId,
            artist = metadata?.artists?.joinToString { it.name }.orEmpty(),
            reason = reason,
        )

    private val PlaylistCopySource.thumbnailUrl: String?
        get() =
            when (this) {
                is PlaylistCopySource.Spotify -> thumbnailUrl
                is PlaylistCopySource.YouTube -> thumbnailUrl
                is PlaylistCopySource.Personal -> thumbnailUrl
            }

    private companion object {
        const val TAG = "PlaylistCopy"

        suspend fun resolveSpotifyIdForCopyTrack(
            track: CopyTrack,
            database: MusicDatabase,
        ): String? {
            database.getSpotifyMatchesByYouTubeIds(listOf(track.songId))
                .firstOrNull()
                ?.spotifyId
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }

            val title = track.metadata?.title?.trim().orEmpty()
            val artist = track.metadata?.artists?.joinToString(" ") { it.name }?.trim().orEmpty()
            val query = "$title $artist".trim()
            if (query.isBlank()) return null

            return Spotify
                .search(query, types = listOf("track"), limit = 1)
                .getOrThrow()
                .tracks
                ?.items
                ?.firstOrNull()
                ?.id
                ?.takeIf { it.isNotBlank() }
        }
    }
}
