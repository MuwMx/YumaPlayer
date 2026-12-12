/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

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
