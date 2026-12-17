/*
 * YumaPlayer (2026) | Adapted from Metrolist (GPL-3.0)
 * https://github.com/MetrolistGroup/Metrolist
 */

package re.muwmix.yuma.innertube.musicvideo

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

@Serializable
data class CounterpartSegment(
    val sourceStartMs: Long,
    val targetStartMs: Long,
    val durationMs: Long,
)

@Serializable
data class CounterpartPositionMap(
    val segments: List<CounterpartSegment>,
) {
    fun mapPosition(sourcePositionMs: Long): Long {
        if (segments.isEmpty()) return sourcePositionMs.coerceAtLeast(0L)
        val clamped = sourcePositionMs.coerceAtLeast(0L)
        for (segment in segments) {
            val segEnd = segment.sourceStartMs + segment.durationMs
            if (clamped in segment.sourceStartMs..segEnd) {
                return (segment.targetStartMs + (clamped - segment.sourceStartMs)).coerceAtLeast(0L)
            }
        }
        val first = segments.first()
        if (clamped < first.sourceStartMs) {
            val offset = first.sourceStartMs - clamped
            return (first.targetStartMs - offset).coerceAtLeast(0L)
        }
        for (i in 0 until segments.lastIndex) {
            val seg = segments[i]
            val segEnd = seg.sourceStartMs + seg.durationMs
            val next = segments[i + 1]
            if (clamped > segEnd && clamped < next.sourceStartMs) {
                return (seg.targetStartMs + seg.durationMs + (clamped - segEnd)).coerceAtLeast(0L)
            }
        }
        val last = segments.last()
        val delta = clamped - (last.sourceStartMs + last.durationMs)
        return (last.targetStartMs + last.durationMs + delta).coerceAtLeast(0L)
    }

    fun reversed(): CounterpartPositionMap =
        CounterpartPositionMap(
            segments =
                segments
                    .map { seg ->
                        CounterpartSegment(
                            sourceStartMs = seg.targetStartMs,
                            targetStartMs = seg.sourceStartMs,
                            durationMs = seg.durationMs,
                        )
                    }.sortedBy(CounterpartSegment::sourceStartMs),
        )
}

data class MusicVideoCounterpart(
    val sourceVideoId: String,
    val targetVideoId: String,
    val targetMusicVideoType: String? = null,
    val sourceMusicVideoType: String? = null,
    val positionMap: CounterpartPositionMap? = null,
)

fun String?.isDirectVideoMusicType(): Boolean =
    equals("MUSIC_VIDEO_TYPE_OMV", ignoreCase = true) ||
        equals("MUSIC_VIDEO_TYPE_UGC", ignoreCase = true)

fun parseMusicVideoCounterpart(
    response: JsonObject,
    sourceVideoId: String,
): MusicVideoCounterpart? {
    for (wrapper in response.findObjects("playlistPanelVideoWrapperRenderer")) {
        val primaryHolder = wrapper["primaryRenderer"] as? JsonObject ?: continue
        val primaryId = primaryHolder.panelVideoId() ?: continue
        val counterparts = wrapper["counterpart"] as? JsonArray ?: continue
        for (entry in counterparts) {
            val counterpart = entry as? JsonObject ?: continue
            val counterpartHolder = counterpart["counterpartRenderer"] as? JsonObject ?: continue
            val counterpartId = counterpartHolder.panelVideoId() ?: continue
            val forward =
                when (sourceVideoId) {
                    primaryId -> true
                    counterpartId -> false
                    else -> continue
                }
            val targetId = if (forward) counterpartId else primaryId
            if (targetId == sourceVideoId) continue
            val segments = counterpart.parseSegments(forward)
            val primaryType = primaryHolder.findMusicVideoType()
            val counterpartType = counterpartHolder.findMusicVideoType() ?: counterpart.findMusicVideoType()
            return MusicVideoCounterpart(
                sourceVideoId = sourceVideoId,
                targetVideoId = targetId,
                targetMusicVideoType = if (forward) counterpartType else primaryType,
                sourceMusicVideoType = if (forward) primaryType else counterpartType,
                positionMap = segments.takeIf { it.isNotEmpty() }?.let(::CounterpartPositionMap),
            )
        }
    }
    // Check if the track itself is already a playable video (OMV or UGC) with no separate counterpart wrapper
    for (renderer in response.findObjects("playlistPanelVideoRenderer")) {
        val vid = (renderer["videoId"] as? JsonPrimitive)?.contentOrNull ?: continue
        if (vid == sourceVideoId) {
            val type = renderer.findMusicVideoType()
            if (type.isDirectVideoMusicType()) {
                return MusicVideoCounterpart(
                    sourceVideoId = sourceVideoId,
                    targetVideoId = sourceVideoId,
                    targetMusicVideoType = type,
                    sourceMusicVideoType = type,
                    positionMap = null,
                )
            }
            break
        }
    }
    return null
}

private fun JsonObject.panelVideoId(): String? =
    (this["playlistPanelVideoRenderer"] as? JsonObject)
        ?.get("videoId")
        ?.let { it as? JsonPrimitive }
        ?.contentOrNull
        ?.takeIf { it.isNotBlank() }

private fun JsonObject.parseSegments(forward: Boolean): List<CounterpartSegment> =
    (this["segmentMap"] as? JsonObject)
        ?.get("segment")
        ?.let { it as? JsonArray }
        .orEmpty()
        .mapNotNull { element ->
            val segment = element as? JsonObject ?: return@mapNotNull null
            val primary = (segment["primaryVideoStartTimeMilliseconds"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
            val counterpart = (segment["counterpartVideoStartTimeMilliseconds"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
            val duration = (segment["durationMilliseconds"] as? JsonPrimitive)?.longOrNull?.takeIf { it >= 0L } ?: return@mapNotNull null
            CounterpartSegment(
                sourceStartMs = if (forward) primary else counterpart,
                targetStartMs = if (forward) counterpart else primary,
                durationMs = duration,
            )
        }.sortedBy(CounterpartSegment::sourceStartMs)

private fun JsonElement.findObjects(key: String): Sequence<JsonObject> =
    sequence {
        when (this@findObjects) {
            is JsonObject -> {
                (this@findObjects[key] as? JsonObject)?.let { yield(it) }
                this@findObjects.values.forEach { yieldAll(it.findObjects(key)) }
            }

            is JsonArray -> {
                this@findObjects.forEach { yieldAll(it.findObjects(key)) }
            }

            else -> Unit
        }
    }

private fun JsonObject.findMusicVideoType(): String? = findStringValue(this, "musicVideoType")

private fun findStringValue(
    element: JsonElement,
    key: String,
): String? =
    when (element) {
        is JsonObject -> {
            (element[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: element.values.firstNotNullOfOrNull { findStringValue(it, key) }
        }

        is JsonArray -> {
            element.firstNotNullOfOrNull { findStringValue(it, key) }
        }

        else -> null
    }
