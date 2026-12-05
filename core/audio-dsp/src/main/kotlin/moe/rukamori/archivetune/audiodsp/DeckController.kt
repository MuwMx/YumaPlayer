/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.audiodsp

interface DeckController {
    val activeDeck: AudioDeck
    val transitionDeck: AudioDeck?
    fun prepareNext(target: CrossfadeTarget): Boolean
    fun primeIncoming(cueMs: Long)
    fun stopIncoming()
    fun startCrossfade(plan: AutomixPlan)
    fun completeHandoff()
    fun cancel()
}
