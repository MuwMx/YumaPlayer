/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import moe.rukamori.archivetune.db.entities.Playlist
import moe.rukamori.archivetune.db.entities.SpotifyMatchEntity

@Dao
interface SpotifyDao {
    @Query("SELECT * FROM spotify_match WHERE spotifyId = :spotifyId")
    fun spotifyMatch(spotifyId: String): Flow<SpotifyMatchEntity?>

    /**
     * Scoped match rows for playlist badge observation — restricts the query
     * strictly to the visible Spotify track IDs instead of scanning the whole
     * `spotify_match` table on every emission.
     */
    @Query("SELECT * FROM spotify_match WHERE spotifyId IN (:spotifyIds)")
    fun spotifyMatchesByIdsFlow(spotifyIds: List<String>): Flow<List<SpotifyMatchEntity>>

    @Query("SELECT * FROM spotify_match WHERE spotifyId = :spotifyId")
    fun getSpotifyMatch(spotifyId: String): SpotifyMatchEntity?

    @Query("SELECT * FROM spotify_match WHERE youtubeId = :youtubeId")
    fun spotifyMatchByYouTubeId(youtubeId: String): Flow<SpotifyMatchEntity?>

    @Query("SELECT * FROM spotify_match WHERE youtubeId = :youtubeId")
    fun getSpotifyMatchByYouTubeId(youtubeId: String): SpotifyMatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(spotifyMatch: SpotifyMatchEntity)

    @Query("DELETE FROM spotify_match WHERE spotifyId NOT GLOB '*[^0-9]*'")
    fun deleteLegacyLocalFileMatches(): Int

    @Transaction
    @Query("SELECT *, (SELECT COUNT(*) FROM playlist_song_map WHERE playlistId = playlist.id) AS songCount FROM playlist WHERE spotifyId = :spotifyId")
    fun playlistBySpotifyId(spotifyId: String): Flow<Playlist?>

    @Query("SELECT * FROM spotify_match WHERE spotifyId IN (:spotifyIds)")
    fun rawGetSpotifyMatches(spotifyIds: List<String>): List<SpotifyMatchEntity>

    fun getSpotifyMatches(spotifyIds: List<String>): List<SpotifyMatchEntity> {
        return spotifyIds.chunked(500).flatMap { chunk ->
            rawGetSpotifyMatches(chunk)
        }
    }

    @Query("SELECT * FROM spotify_match WHERE youtubeId IN (:youtubeIds)")
    fun rawGetSpotifyMatchesByYouTubeIds(youtubeIds: List<String>): List<SpotifyMatchEntity>

    fun getSpotifyMatchesByYouTubeIds(youtubeIds: List<String>): List<SpotifyMatchEntity> {
        return youtubeIds.chunked(500).flatMap { chunk ->
            rawGetSpotifyMatchesByYouTubeIds(chunk)
        }
    }
}
