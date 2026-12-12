/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.audiodsp

import androidx.media3.common.Player

interface AudioDeck {
    val player: Player
    val djFilter: DjFilterAudioProcessor
    fun applyAutomation(progress: Float, plan: AutomixPlan)
    fun clearAutomation()
}
