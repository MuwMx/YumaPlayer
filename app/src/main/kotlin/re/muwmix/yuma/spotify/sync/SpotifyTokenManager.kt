/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Spotui / ArchiveTune (2026) | Original work by © Spotui & Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.sync

import android.content.Context
import moe.rukamori.archivetune.spotify.auth.SpotifyAuthManager

object SpotifyTokenManager {
    suspend fun ensureToken(context: Context): Boolean =
        SpotifyAuthManager.get(context).ensureAuthenticated()

    suspend fun refreshToken(context: Context): Boolean =
        SpotifyAuthManager.get(context).refreshAccessToken().isSuccess
}
