/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.utils

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.aicontentfilter.MarkedAiArtist
import moe.rukamori.archivetune.aicontentfilter.normalizeChannelKey

internal fun isArtistInMarkedList(
    markedArtists: List<MarkedAiArtist>,
    artistId: String?,
    artistName: String,
): Boolean {
    val cleanId = artistId?.trim()?.takeIf { it.isNotEmpty() }
    val normalizedName = normalizeChannelKey(artistName) ?: artistName.trim().lowercase()
    return markedArtists.any { existing ->
        val idMatches = cleanId != null && existing.artistId == cleanId
        val existingName = normalizeChannelKey(existing.artistName) ?: existing.artistName.trim().lowercase()
        val nameMatches = normalizedName.isNotEmpty() && existingName == normalizedName
        idMatches || nameMatches
    }
}

internal fun showDislikeUndoSnackbar(
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState?,
    message: String,
    undoLabel: String,
    onUndo: () -> Unit,
) {
    if (snackbarHostState == null) return
    scope.launch {
        snackbarHostState.currentSnackbarData?.dismiss()
        val result =
            snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
        if (result == SnackbarResult.ActionPerformed) {
            onUndo()
        }
    }
}
