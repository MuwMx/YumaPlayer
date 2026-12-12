/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.innertube.models.body

import kotlinx.serialization.Serializable
import re.muwmix.yuma.innertube.models.Context

@Serializable
data class SearchBody(
    val context: Context,
    val query: String?,
    val params: String?,
)
