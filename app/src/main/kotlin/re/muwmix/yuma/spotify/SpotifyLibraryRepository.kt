/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.spotify

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import re.muwmix.yuma.spotify.library.CachedPlaylistTracks
import re.muwmix.yuma.spotify.library.SpotifyCacheStore
import re.muwmix.yuma.spotify.library.SpotifyLikedRepository
import re.muwmix.yuma.spotify.library.SpotifyPlaylistsRepository
import re.muwmix.yuma.spotify.library.SpotifySessionRepository
import re.muwmix.yuma.spotify.models.SpotifyPaging
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.spotify.models.SpotifyTrack
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotifyLibraryRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val profileCache: SpotifyProfileCache,
    ) {
        private val cacheStore = SpotifyCacheStore(context)
        private val sessionRepository = SpotifySessionRepository(context, profileCache)
        private val playlistsRepository = SpotifyPlaylistsRepository(sessionRepository, cacheStore)
        private val likedRepository = SpotifyLikedRepository(sessionRepository, cacheStore)

        val playlists: StateFlow<List<SpotifyPlaylist>> = playlistsRepository.playlists
        val isRefreshing: StateFlow<Boolean> = playlistsRepository.isRefreshing
        val errorMessage: StateFlow<String?> = playlistsRepository.errorMessage
        val likedSongsTotal: StateFlow<Int> = likedRepository.likedSongsTotal
        val likedSongs: StateFlow<List<SpotifyTrack>> = likedRepository.likedSongs
        val likedSongsHeadTrackId: StateFlow<String?> = likedRepository.likedSongsHeadTrackId

        suspend fun likedSongsCachedAtMs(): Long = likedRepository.likedSongsCachedAtMs()

        suspend fun likedSongsPage(
            limit: Int = 50,
            offset: Int = 0,
        ): SpotifyPaging<SpotifyTrack> = likedRepository.likedSongsPage(limit, offset)

        suspend fun refreshLikedSongsTotal() = likedRepository.refreshLikedSongsTotal()

        suspend fun restoreCachedPlaylists() = playlistsRepository.restoreCachedPlaylists()

        suspend fun restoreCachedLikedSongs() = likedRepository.restoreCachedLikedSongs()

        suspend fun restoreSession(): SpotifyAccountSession = sessionRepository.restoreSession()

        suspend fun loginWithEmailCode(
            email: String,
            onCodeChallenge: suspend (codeLength: Int) -> String,
        ): SpotifyAccountSession {
            playlistsRepository.clear()
            likedRepository.clear()
            return sessionRepository.loginWithEmailCode(email, onCodeChallenge)
        }

        suspend fun loginWithPassword(
            usernameOrEmail: String,
            password: String,
            onCodeChallenge: suspend (codeLength: Int) -> String,
        ): SpotifyAccountSession {
            playlistsRepository.clear()
            likedRepository.clear()
            return sessionRepository.loginWithPassword(usernameOrEmail, password, onCodeChallenge)
        }

        suspend fun loginWithGoogle(
            authCode: String?,
            idToken: String?,
            onCodeChallenge: suspend (codeLength: Int) -> String,
        ): SpotifyAccountSession {
            playlistsRepository.clear()
            likedRepository.clear()
            return sessionRepository.loginWithGoogle(authCode, idToken, onCodeChallenge)
        }

        suspend fun logout() {
            sessionRepository.logout()
            playlistsRepository.clear()
            likedRepository.clear()
        }

        suspend fun refreshPlaylists(): List<SpotifyPlaylist> = playlistsRepository.refreshPlaylists()

        suspend fun playlistsWithoutCounts(): List<SpotifyPlaylist> = playlistsRepository.playlistsWithoutCounts()

        suspend fun playlist(playlistId: String): SpotifyPlaylist = playlistsRepository.playlist(playlistId)

        fun cachedPlaylistMetadata(playlistId: String): SpotifyPlaylist? =
            playlistsRepository.cachedPlaylistMetadata(playlistId)

        suspend fun loadCachedPlaylistTracks(playlistId: String): CachedPlaylistTracks? =
            playlistsRepository.loadCachedPlaylistTracks(playlistId)

        suspend fun saveCachedPlaylistTracks(
            playlistId: String,
            revisionId: String?,
            tracks: List<SpotifyTrack>,
            playlist: SpotifyPlaylist? = null,
        ) = playlistsRepository.saveCachedPlaylistTracks(playlistId, revisionId, tracks, playlist)

        suspend fun playlistTrackCount(playlistId: String): Int? = playlistsRepository.playlistTrackCount(playlistId)

        suspend fun playlistTracks(playlistId: String): List<SpotifyTrack> = playlistsRepository.playlistTracks(playlistId)

        suspend fun refreshLikedSongs() = likedRepository.refreshLikedSongs()
    }

data class SpotifyAccountSession(
    val isAuthenticated: Boolean = false,
    val accountName: String = "",
    val accountAvatarUrl: String? = null,
    val requiresRelogin: Boolean = false,
)
