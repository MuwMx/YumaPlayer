/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import moe.rukamori.archivetune.playlist.source.PlaylistCoverPermissionManager
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidPlaylistCoverPermissionManager
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : PlaylistCoverPermissionManager {
        override fun persistReadGrant(uriString: String) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }

        override fun releaseReadGrant(uriString: String) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
            if (uri.scheme != "content") return
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
    }
