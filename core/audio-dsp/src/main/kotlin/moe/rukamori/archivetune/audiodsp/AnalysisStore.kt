/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.audiodsp

import kotlinx.coroutines.flow.Flow

interface AnalysisStore {
    fun getCached(trackId: String): TrackAnalysisResult?
    val analysisEvents: Flow<Pair<String, TrackAnalysisResult>>
}
