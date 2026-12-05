package com.yuma.domain.repository

import com.yuma.domain.model.*
import kotlinx.coroutines.flow.Flow

/**
 * Repository interfaces - platform-agnostic contracts for data access.
 * Implementations live in yuma-data module (platform-specific).
 */

interface TrackRepository {
    suspend fun getTrack(id: String): Result<Track>
    suspend fun getTracks(ids: List<String>): Result<List<Track>>
    suspend fun searchTracks(query: String, limit: Int = 20, offset: Int = 0): Result<List<Track>>
    suspend fun getDownloadedTracks(): Result<List<Track>>
    suspend fun getRecentTracks(limit: Int = 50): Result<List<Track>>
    suspend fun saveTrack(track: Track): Result<Unit>
    suspend fun saveTracks(tracks: List<Track>): Result<Unit>
    suspend fun deleteTrack(id: String): Result<Unit>
    suspend fun updateTrackLocalPath(id: String, path: String): Result<Unit>
    fun observeDownloadedTracks(): Flow<List<Track>>
    fun observeTrack(id: String): Flow<Track?>
}

interface AlbumRepository {
    suspend fun getAlbum(id: String): Result<Album>
    suspend fun getAlbums(ids: List<String>): Result<List<Album>>
    suspend fun searchAlbums(query: String, limit: Int = 20): Result<List<Album>>
    suspend fun getArtistAlbums(artistId: String): Result<List<Album>>
    suspend fun saveAlbum(album: Album): Result<Unit>
    suspend fun saveAlbums(albums: List<Album>): Result<Unit>
    fun observeAlbums(): Flow<List<Album>>
}

interface ArtistRepository {
    suspend fun getArtist(id: String): Result<Artist>
    suspend fun getArtists(ids: List<String>): Result<List<Artist>>
    suspend fun searchArtists(query: String, limit: Int = 20): Result<List<Artist>>
    suspend fun getArtistTopTracks(artistId: String, limit: Int = 20): Result<List<Track>>
    suspend fun getSimilarArtists(artistId: String, limit: Int = 10): Result<List<Artist>>
    suspend fun saveArtist(artist: Artist): Result<Unit>
    fun observeArtists(): Flow<List<Artist>>
}

interface PlaylistRepository {
    suspend fun getPlaylist(id: String): Result<Playlist>
    suspend fun getPlaylists(ids: List<String>): Result<List<Playlist>>
    suspend fun getUserPlaylists(): Result<List<Playlist>>
    suspend fun searchPlaylists(query: String, limit: Int = 20): Result<List<Playlist>>
    suspend fun createPlaylist(title: String, description: String? = null, isPublic: Boolean = true): Result<Playlist>
    suspend fun updatePlaylist(playlist: Playlist): Result<Unit>
    suspend fun deletePlaylist(id: String): Result<Unit>
    suspend fun addTracksToPlaylist(playlistId: String, trackIds: List<String>): Result<Unit>
    suspend fun removeTracksFromPlaylist(playlistId: String, trackIds: List<String>): Result<Unit>
    suspend fun reorderPlaylistTracks(playlistId: String, fromIndex: Int, toIndex: Int): Result<Unit>
    fun observePlaylists(): Flow<List<Playlist>>
    fun observePlaylist(id: String): Flow<Playlist?>
}

interface DownloadRepository {
    suspend fun getDownloadQueue(): Result<List<DownloadTask>>
    suspend fun addDownload(task: DownloadTask): Result<Unit>
    suspend fun pauseDownload(id: String): Result<Unit>
    suspend fun resumeDownload(id: String): Result<Unit>
    suspend fun cancelDownload(id: String): Result<Unit>
    suspend fun retryDownload(id: String): Result<Unit>
    suspend fun clearCompleted(): Result<Int>
    suspend fun clearFailed(): Result<Int>
    fun observeDownloads(): Flow<List<DownloadTask>>
    fun observeDownload(id: String): Flow<DownloadTask?>
}

interface SettingsRepository {
    suspend fun getString(key: String, default: String): Result<String>
    suspend fun setString(key: String, value: String): Result<Unit>
    suspend fun getBoolean(key: String, default: Boolean): Result<Boolean>
    suspend fun setBoolean(key: String, value: Boolean): Result<Unit>
    suspend fun getInt(key: String, default: Int): Result<Int>
    suspend fun setInt(key: String, value: Int): Result<Unit>
    suspend fun getLong(key: String, default: Long): Result<Long>
    suspend fun setLong(key: String, value: Long): Result<Unit>
    suspend fun remove(key: String): Result<Unit>
    fun observeString(key: String): Flow<String>
    fun observeBoolean(key: String): Flow<Boolean>
    fun observeInt(key: String): Flow<Int>
}

interface SecureStorageRepository {
    suspend fun save(key: String, value: String): Result<Unit>
    suspend fun get(key: String): Result<String?>
    suspend fun delete(key: String): Result<Unit>
    suspend fun contains(key: String): Result<Boolean>
    suspend fun clear(): Result<Unit>
}

interface AuthRepository {
    // Spotify
    suspend fun getSpotifyToken(): Result<SpotifyAuthToken>
    suspend fun saveSpotifyToken(token: SpotifyAuthToken): Result<Unit>
    suspend fun clearSpotifyToken(): Result<Unit>
    suspend fun isSpotifyAuthenticated(): Result<Boolean>

    // TIDAL
    suspend fun getTidalTokens(): Result<TidalAuthTokens>
    suspend fun saveTidalTokens(tokens: TidalAuthTokens): Result<Unit>
    suspend fun clearTidalTokens(): Result<Unit>
    suspend fun isTidalAuthenticated(): Result<Boolean>

    // Qobuz
    suspend fun getQobuzCredentials(): Result<QobuzCredentials>
    suspend fun saveQobuzCredentials(creds: QobuzCredentials): Result<Unit>
    suspend fun clearQobuzCredentials(): Result<Unit>
}

@Serializable
data class SpotifyAuthToken(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAt: Long = 0,
    val spDcCookie: String? = null,
    val clientId: String? = null,
) {
    val isExpired: Boolean
        get() = expiresAt > 0 && System.currentTimeMillis() >= expiresAt
}

@Serializable
data class TidalAuthTokens(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAt: Long = 0,
    val hiresAccessToken: String? = null,
    val hiresRefreshToken: String? = null,
    val hiresExpiresAt: Long = 0,
    val userId: String? = null,
    val countryCode: String = "BR",
    val username: String? = null,
) {
    val isExpired: Boolean
        get() = expiresAt > 0 && System.currentTimeMillis() >= expiresAt
    val isHiresExpired: Boolean
        get() = hiresExpiresAt > 0 && System.currentTimeMillis() >= hiresExpiresAt
}

@Serializable
data class QobuzCredentials(
    val appId: String,
    val appSecret: String,
    val userAuthToken: String? = null,
    val userId: String? = null,
)

@Serializable
data class DownloadTask(
    val id: String,
    val track: Track,
    val status: DownloadStatus = DownloadStatus.PENDING,
    val progress: Float = 0f, // 0.0 to 1.0
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val errorMessage: String? = null,
    val retryCount: Int = 0,
    val maxRetries: Int = 3,
    val createdAt: Long = System.currentTimeMillis(),
    val startedAt: Long = 0,
    val completedAt: Long = 0,
    val quality: AudioQuality = AudioQuality.HI_RES_LOSSLESS,
    val allowDowngrade: Boolean = true,
    val outputFolder: String? = null,
) {
    val isActive: Boolean
        get() = status in setOf(DownloadStatus.PENDING, DownloadStatus.DOWNLOADING, DownloadStatus.PAUSED)

    val isCompleted: Boolean
        get() = status == DownloadStatus.COMPLETED

    val isFailed: Boolean
        get() = status == DownloadStatus.FAILED

    fun copyWithStatus(newStatus: DownloadStatus): DownloadTask = copy(status = newStatus)
    fun copyWithProgress(progress: Float, downloadedBytes: Long): DownloadTask = copy(progress = progress, downloadedBytes = downloadedBytes)
    fun copyWithError(error: String): DownloadTask = copy(status = DownloadStatus.FAILED, errorMessage = error)
}

enum class DownloadStatus {
    PENDING, DOWNLOADING, PAUSED, COMPLETED, FAILED, CANCELLED
}