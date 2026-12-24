/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Spotui / ArchiveTune (2026) | Original work by © Spotui & Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.spotify.sync

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import re.muwmix.yuma.App
import re.muwmix.yuma.constants.LikeSource
import re.muwmix.yuma.constants.SpotifySyncLikesKey
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.SongEntity
import re.muwmix.yuma.db.entities.SpotifyMatchEntity
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.spotify.SpotifyPageTargets
import re.muwmix.yuma.spotify.models.SpotifyTrack
import re.muwmix.yuma.spotify.toPlaceholderMetadata
import re.muwmix.yuma.utils.LikeSourceResolver
import re.muwmix.yuma.utils.SyncUtils
import re.muwmix.yuma.utils.dataStore
import timber.log.Timber

object SpotifyLibraryMutations {
    private const val TAG = "SpotifyLibraryMutations"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    data class ResolvedSpotifyMatch(
        val spotifyId: String,
        val matchToPersist: SpotifyMatchEntity? = null,
    )

    fun syncLike(spotifyId: String, isLiked: Boolean) = setTrackSaved(App.instance, spotifyId, isLiked)

    fun syncLike(context: Context, spotifyId: String, isLiked: Boolean) = setTrackSaved(context, spotifyId, isLiked)

    fun setTrackSaved(context: Context, trackId: String, saved: Boolean) {
        val rawId = LikeSourceResolver.extractCleanSpotifyId(trackId)
        if (rawId == null || !LikeSourceResolver.isValidSpotifyId(rawId)) {
            Timber.tag(TAG).w("Invalid Spotify trackId=%s — skipped setTrackSaved(saved=%s)", trackId, saved)
            return
        }
        setSaved(context, rawId, "spotify:track:$rawId", saved)
    }

    suspend fun toggleTrackLike(
        track: SpotifyTrack,
        database: MusicDatabase,
        syncUtils: SyncUtils,
    ) {
        val syncSpotifyLikes = App.instance.dataStore.data.first()[SpotifySyncLikesKey] ?: false
        val cleanSpotifyId = LikeSourceResolver.extractCleanSpotifyId(track.id)
        val isrc = track.externalIds?.isrc?.takeIf { it.isNotBlank() }
        val song = database.withTransaction {
            val currentSongEntity =
                database.getSongByMetadata(
                    songId = track.id,
                    spotifyId = cleanSpotifyId,
                    isrc = isrc,
                ) ?: run {
                    val meta = track.toPlaceholderMetadata()
                    meta?.let { database.insert(it) { entity -> entity.copy(isLocal = false) } }
                    database.getSongByMetadata(
                        songId = track.id,
                        spotifyId = cleanSpotifyId,
                        isrc = isrc,
                    ) ?: meta?.let { database.getSongById(it.id) } ?: database.getSongById(track.id)
                } ?: return@withTransaction null

            currentSongEntity.song.localToggleLike(LikeSource.SPOTIFY, syncSpotifyLikes).also(database::update)
        } ?: return

        val spotifyId = cleanSpotifyId ?: if (LikeSourceResolver.isSpotifyId(song.id, song.isLocal)) song.id else null
        syncUtils.likeSong(song, LikeSource.SPOTIFY, spotifyId)
    }

    fun setAlbumSaved(context: Context, albumId: String, saved: Boolean) {
        val rawId = albumId.removePrefix("spotify:album:")
        if (rawId.isNotBlank()) setSaved(context, rawId, "spotify:album:$rawId", saved)
    }

    fun setArtistFollowed(context: Context, artistId: String, followed: Boolean) {
        val rawId = artistId.removePrefix("spotify:artist:")
        if (rawId.isNotBlank()) setSaved(context, rawId, "spotify:artist:$rawId", followed)
    }

    fun syncLikeForSong(
        context: Context,
        database: MusicDatabase,
        song: SongEntity,
        isLiked: Boolean,
        explicitSpotifyId: String? = null,
    ) {
        if (song.isLocal) return
        val app = context.applicationContext
        scope.launch {
            try {
                if (!(app.dataStore.data.first()[SpotifySyncLikesKey] ?: false)) {
                    Timber.tag(TAG).d("Spotify like sync disabled in settings — skipped song ${song.id}")
                    return@launch
                }
                if (!SpotifyTokenManager.ensureToken(app)) {
                    Timber.tag(TAG).w("no token — skipped syncing like for song ${song.id}")
                    return@launch
                }
                val resolved = resolveSpotifyId(database, song, explicitSpotifyId)
                if (resolved != null && resolved.spotifyId.isNotBlank()) {
                    val uri = "spotify:track:${resolved.spotifyId}"
                    if (executeSetSaved(app, uri, isLiked)) {
                        database.withTransaction {
                            resolved.matchToPersist?.let { database.insert(it) }
                            val current = database.getSongById(song.id)?.song
                            if (current != null && current.likedSpotify != isLiked) {
                                database.update(
                                    current.copy(
                                        likedSpotify = isLiked,
                                        liked = current.likedYtm || isLiked,
                                    ),
                                )
                            }
                        }
                    }
                } else {
                    Timber.tag(TAG).w(
                        "resolveSpotifyId returned null for song id=%s title=%s liked=%s",
                        song.id,
                        song.title,
                        isLiked,
                    )
                }
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                Timber.tag(TAG).w(e, "Error resolving spotifyId for song ${song.id}")
            }
        }
    }

    fun syncLikeForSongs(
        context: Context,
        database: MusicDatabase,
        songs: Collection<SongEntity>,
    ) {
        val app = context.applicationContext
        scope.launch {
            try {
                if (!(app.dataStore.data.first()[SpotifySyncLikesKey] ?: false)) {
                    Timber.tag(TAG).d("Spotify like sync disabled in settings — skipped batch sync")
                    return@launch
                }

                val songsWithLikes = songs.filterNot(SongEntity::isLocal).distinctBy { it.id }
                if (songsWithLikes.isEmpty()) return@launch

                val ytSongIds = songsWithLikes.filterNot { it.id.startsWith("spotify:track:") }.map { it.id }
                val matches = if (ytSongIds.isNotEmpty()) {
                    database.getSpotifyMatchesByYouTubeIds(ytSongIds).associateBy { it.youtubeId }
                } else {
                    emptyMap()
                }

                val resolvedTracks = songsWithLikes.mapNotNull { song ->
                    val cleanSongId = LikeSourceResolver.extractCleanSpotifyId(song.id)
                    val spotifyId = if (cleanSongId != null && LikeSourceResolver.isValidSpotifyId(cleanSongId)) {
                        cleanSongId
                    } else {
                        val match = matches[song.id]
                        if (match != null) {
                            val cleanMatchId = LikeSourceResolver.extractCleanSpotifyId(match.spotifyId)
                            if (cleanMatchId != null && LikeSourceResolver.isValidSpotifyId(cleanMatchId)) {
                                cleanMatchId
                            } else {
                                Timber.tag(TAG).w(
                                    "Invalid stored SpotifyMatchEntity spotifyId=%s for song=%s — skipping in batch sync",
                                    match.spotifyId,
                                    song.id,
                                )
                                return@mapNotNull null
                            }
                        } else {
                            null
                        }
                    }
                    if (spotifyId != null) {
                        "spotify:track:$spotifyId" to song.likedSpotify
                    } else {
                        Timber.tag(TAG).w(
                            "syncLikeForSongs dropped unresolved song id=%s title=%s",
                            song.id,
                            song.title,
                        )
                        null
                    }
                }

                if (resolvedTracks.isEmpty()) {
                    Timber.tag(TAG).w("syncLikeForSongs resolvedTracks is empty (input=%d)", songsWithLikes.size)
                    return@launch
                }
                if (!SpotifyTokenManager.ensureToken(app)) {
                    Timber.tag(TAG).w("no token — skipped batch syncing ${resolvedTracks.size} tracks")
                    return@launch
                }

                sendBatchMutations(app, resolvedTracks.filter { it.second }.map { it.first }, add = true)
                sendBatchMutations(app, resolvedTracks.filterNot { it.second }.map { it.first }, add = false)
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                Timber.tag(TAG).w(e, "Error resolving spotifyIds in batch like sync")
            }
        }
    }

    private suspend fun sendBatchMutations(app: Context, uris: List<String>, add: Boolean) {
        if (uris.isEmpty()) return
        val actionName = if (add) "add" else "remove"
        uris.chunked(50).forEach { chunk ->
            val op: suspend () -> Result<Unit> = {
                if (add) Spotify.addToLibrary(chunk) else Spotify.removeFromLibrary(chunk)
            }
            var result = op()
            if (result.isFailure && (result.exceptionOrNull() as? Spotify.SpotifyException)?.statusCode == 401 && SpotifyTokenManager.refreshToken(app)) {
                result = op()
            }
            result.fold(
                onSuccess = { Timber.tag(TAG).d("synced batch $actionName ${chunk.size} items") },
                onFailure = { Timber.tag(TAG).w(it, "failed batch $actionName ${chunk.size} items") },
            )
        }
    }

    private suspend fun resolveSpotifyId(
        database: MusicDatabase,
        song: SongEntity,
        explicitSpotifyId: String? = null,
    ): ResolvedSpotifyMatch? {
        if (!explicitSpotifyId.isNullOrBlank()) {
            val rawId = LikeSourceResolver.extractCleanSpotifyId(explicitSpotifyId)
            if (rawId != null && LikeSourceResolver.isValidSpotifyId(rawId)) {
                val matchToPersist = if (song.id != rawId && !song.id.startsWith("spotify:")) {
                    val artistsText = database.getSongById(song.id)?.artists?.joinToString(" ") { it.name }.orEmpty()
                    val existingMatch = database.getSpotifyMatch(rawId)
                    SpotifyMatchEntity(
                        spotifyId = rawId,
                        youtubeId = song.id,
                        title = song.title,
                        artist = artistsText.ifBlank { song.albumName.orEmpty() },
                        matchScore = existingMatch?.matchScore ?: 1.0,
                    )
                } else null
                return ResolvedSpotifyMatch(rawId, matchToPersist)
            }
        }
        val cleanSongId = LikeSourceResolver.extractCleanSpotifyId(song.id)
        if (cleanSongId != null && LikeSourceResolver.isValidSpotifyId(cleanSongId)) {
            return ResolvedSpotifyMatch(cleanSongId)
        }
        val match = database.getSpotifyMatchesByYouTubeIds(listOf(song.id)).firstOrNull()
        if (match != null) {
            val cleanMatchId = LikeSourceResolver.extractCleanSpotifyId(match.spotifyId)
            if (cleanMatchId != null && LikeSourceResolver.isValidSpotifyId(cleanMatchId)) {
                return ResolvedSpotifyMatch(cleanMatchId)
            }
            Timber.tag(TAG).w(
                "Invalid stored SpotifyMatchEntity spotifyId=%s for song=%s — continuing to fallback",
                match.spotifyId,
                song.id,
            )
        }

        val artistsList = database.getSongById(song.id)?.artists?.map { it.name }.orEmpty()
        val artistsText = artistsList.joinToString(" ")
        val query = "${song.title} $artistsText".trim()
        if (query.isBlank()) return null
        if (!SpotifyTokenManager.ensureToken(App.instance)) {
            Timber.tag(TAG).w("no token — fallback search skipped for song=%s", song.id)
            return null
        }

        val searchResult = Spotify.search(query, types = listOf("track"), limit = 5)
        val candidates = searchResult.getOrNull()?.tracks?.items.orEmpty()
        if (candidates.isEmpty()) {
            val error = searchResult.exceptionOrNull()
            if (error != null) {
                Timber.tag(TAG).w(error, "Fallback Spotify.search failed for song=%s query=%s", song.id, query)
            } else {
                Timber.tag(TAG).w("Fallback Spotify.search returned no match for song=%s query=%s", song.id, query)
            }
            return null
        }
        val foundTrack = candidates.firstOrNull { candidate ->
            isReliableTrackMatch(
                expectedTitle = song.title,
                expectedArtists = artistsList,
                candidateTitle = candidate.name,
                candidateArtists = candidate.artists.map { it.name },
            )
        }
        if (foundTrack == null) {
            Timber.tag(TAG).w(
                "Fallback Spotify.search returned %d candidate(s) with no reliable match for song=%s query=%s",
                candidates.size,
                song.id,
                query,
            )
            return null
        }
        val spotifyId = LikeSourceResolver.extractCleanSpotifyId(foundTrack.id)
        if (spotifyId != null && LikeSourceResolver.isValidSpotifyId(spotifyId)) {
            val existingMatch = database.getSpotifyMatch(spotifyId)
            return ResolvedSpotifyMatch(
                spotifyId = spotifyId,
                matchToPersist = SpotifyMatchEntity(
                    spotifyId = spotifyId,
                    youtubeId = song.id,
                    title = foundTrack.name,
                    artist = foundTrack.artists.joinToString(" ") { it.name },
                    matchScore = existingMatch?.matchScore ?: 1.0,
                ),
            )
        }
        Timber.tag(TAG).w(
            "Fallback Spotify.search returned invalid track id=%s for song=%s query=%s",
            foundTrack.id,
            song.id,
            query,
        )
        return null
    }

    private fun isReliableTrackMatch(
        expectedTitle: String,
        expectedArtists: List<String>,
        candidateTitle: String,
        candidateArtists: List<String>,
    ): Boolean {
        if (!SpotifyPageTargets.isCleanTitleMatch(expectedTitle, candidateTitle)) return false
        val normExpectedArtists = expectedArtists
            .map(SpotifyPageTargets::normalizeArtistName)
            .filter { it.isNotBlank() }
        if (normExpectedArtists.isEmpty()) return true
        val normCandidateArtists = candidateArtists
            .map(SpotifyPageTargets::normalizeArtistName)
            .filter { it.isNotBlank() }
        if (normCandidateArtists.isEmpty()) return false
        return normExpectedArtists.any { expected ->
            normCandidateArtists.any { candidate ->
                expected == candidate || (minOf(expected.length, candidate.length) >= 3 && (expected.contains(candidate) || candidate.contains(expected)))
            }
        }
    }

    private suspend fun executeSetSaved(context: Context, uri: String, saved: Boolean): Boolean {
        val app = context.applicationContext
        if (!(app.dataStore.data.first()[SpotifySyncLikesKey] ?: false)) {
            Timber.tag(TAG).d("Spotify like sync disabled in settings — skipped syncing $uri saved=$saved")
            return false
        }
        if (!SpotifyTokenManager.ensureToken(app)) {
            Timber.tag(TAG).w("no token — skipped syncing $uri saved=$saved")
            return false
        }
        val op: suspend () -> Result<Unit> = {
            if (saved) Spotify.addToLibrary(listOf(uri)) else Spotify.removeFromLibrary(listOf(uri))
        }
        var result = op()
        if (result.isFailure && (result.exceptionOrNull() as? Spotify.SpotifyException)?.statusCode == 401 && SpotifyTokenManager.refreshToken(app)) {
            result = op()
        }
        return result.isSuccess.also { success ->
            if (success) Timber.tag(TAG).d("synced $uri saved=$saved")
            else Timber.tag(TAG).w("failed syncing $uri saved=$saved: ${result.exceptionOrNull()}")
        }
    }

    private fun setSaved(context: Context, id: String, uri: String, saved: Boolean) {
        if (id.isBlank()) return
        val app = context.applicationContext
        scope.launch {
            try {
                executeSetSaved(app, uri, saved)
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                Timber.tag(TAG).w(e, "exception syncing $uri saved=$saved")
            }
        }
    }
}
