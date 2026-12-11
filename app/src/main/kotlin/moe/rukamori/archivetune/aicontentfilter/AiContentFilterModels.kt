/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.aicontentfilter

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
data class AiContentFilterSettings(
    val enabled: Boolean,
    val includeModerateConfidence: Boolean,
)

@Immutable
data class AiContentFilterStatus(
    val blocklistCount: Int,
    val warnlistCount: Int,
    val lastUpdatedEpochMillis: Long,
)

data class AiContentFilterPolicy(
    val enabled: Boolean,
    val blockedChannelKeys: Set<String>,
    val blockedArtistIds: Set<String> = emptySet(),
) {
    companion object {
        val Disabled =
            AiContentFilterPolicy(
                enabled = false,
                blockedChannelKeys = emptySet(),
                blockedArtistIds = emptySet(),
            )
    }
}

data class AiChannelLists(
    val blocklistIds: Set<String>,
    val blocklistNames: Set<String>,
    val warnlistIds: Set<String>,
    val warnlistNames: Set<String>,
    val blocklistCount: Int = maxOf(blocklistIds.size, blocklistNames.size),
    val warnlistCount: Int = maxOf(warnlistIds.size, warnlistNames.size),
)

@Immutable
@Serializable
data class MarkedAiArtist(
    val key: String,
    val artistId: String?,
    val artistName: String,
)

sealed interface AiContentFilterRefreshResult {
    data class Success(
        val status: AiContentFilterStatus,
    ) : AiContentFilterRefreshResult

    data object Unavailable : AiContentFilterRefreshResult
}
