/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

/**
 * Domain boundary for taking/releasing persistable read permissions on custom
 * playlist cover URIs so `playlist/source/` never references `android.content.Context`
 * or `android.net.Uri`.
 */
interface PlaylistCoverPermissionManager {
    fun persistReadGrant(uriString: String)

    fun releaseReadGrant(uriString: String)
}
