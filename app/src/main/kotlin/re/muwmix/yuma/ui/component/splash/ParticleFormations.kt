/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.splash

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import androidx.core.graphics.PathParser
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal object ParticleFormations {
    private const val FORMATION_HEIGHT_RATIO = 0.35f
    private const val CROSS_THICKNESS = 0.15f
    private const val BOLT_ASPECT = 0.5483f
    private const val LOGO_PATH =
        "M353.991 673.128C341.491 673.128 151.791 605.128 113.491 586.128C75.1908 567.128 10.9905 545.499 0.490656 521.6C-10.0092 497.7 151.491 425.628 151.491 425.628C169.491 416.628 288.491 360.128 292.59 357L292.575 336.628L362.735 300.078C362.735 300.078 366.491 673.128 353.991 673.128Z M296.79 0C296.79 0 577.49 52.8 595.59 57V187.128C595.59 187.128 369.09 149.499 366.191 150.699L362.843 292.226L292.575 329.588L296.79 0Z"

    private val cachedLogoPath: Path? by lazy {
        try {
            PathParser.createPathFromPathData(LOGO_PATH)
        } catch (_: Exception) {
            null
        }
    }

    private fun buildCrossPolygon(): FloatArray {
        val half = CROSS_THICKNESS * 0.5f
        val raw = floatArrayOf(
            0.5f - half, 0f,
            0.5f + half, 0f,
            0.5f + half, 0.5f - half,
            1f, 0.5f - half,
            1f, 0.5f + half,
            0.5f + half, 0.5f + half,
            0.5f + half, 1f,
            0.5f - half, 1f,
            0.5f - half, 0.5f + half,
            0f, 0.5f + half,
            0f, 0.5f - half,
            0.5f - half, 0.5f - half,
        )
        val s = (1.0 / sqrt(2.0)).toFloat()
        val sSq = s * s
        val out = FloatArray(raw.size)
        for (i in raw.indices step 2) {
            val dx = raw[i] - 0.5f
            val dy = raw[i + 1] - 0.5f
            out[i] = 0.5f + (dx - dy) * sSq
            out[i + 1] = 0.5f + (dx + dy) * sSq
        }
        return out
    }

    private fun resamplePolygon(pts: FloatArray, count: Int): FloatArray {
        val vertexCount = pts.size / 2
        val segLengths = FloatArray(vertexCount)
        var total = 0f
        for (i in 0 until vertexCount) {
            val next = (i + 1) % vertexCount
            val len = hypot(pts[next * 2] - pts[i * 2], pts[next * 2 + 1] - pts[i * 2 + 1])
            segLengths[i] = len
            total += len
        }

        val out = FloatArray(count * 2)
        val step = total / count
        var seg = 0
        var acc = 0f

        for (i in 0 until count) {
            val dist = i * step
            while (acc + segLengths[seg] < dist && seg < vertexCount - 1) {
                acc += segLengths[seg]
                seg++
            }
            val t = if (segLengths[seg] > 0f) (dist - acc) / segLengths[seg] else 0f
            val next = (seg + 1) % vertexCount
            val x1 = pts[seg * 2]
            val y1 = pts[seg * 2 + 1]
            out[i * 2] = x1 + (pts[next * 2] - x1) * t
            out[i * 2 + 1] = y1 + (pts[next * 2 + 1] - y1) * t
        }
        return out
    }

    fun shiftLayoutY(layout: ShapeLayout, dy: Float) {
        layout.centerY += dy
        for (i in layout.slots.indices) {
            layout.slots[i].y += dy
        }
    }

    fun buildCrossLayout(count: Int, w: Float, h: Float): ShapeLayout {
        val size = min(h * FORMATION_HEIGHT_RATIO, w * 0.52f)
        val ox = (w - size) * 0.5f
        val oy = (h - size) * 0.5f
        val resampled = resamplePolygon(buildCrossPolygon(), count)
        val slots = ArrayList<Slot>(count)
        for (order in 0 until count) {
            slots.add(
                Slot(
                    x = ox + resampled[order * 2] * size,
                    y = oy + resampled[order * 2 + 1] * size,
                    comp = 0,
                    order = order,
                ),
            )
        }
        return ShapeLayout(
            slots = slots,
            centerX = ox + size * 0.5f,
            centerY = oy + size * 0.5f,
            height = size,
        )
    }

    fun buildBoltLayout(count: Int, widthDp: Float, heightDp: Float): ShapeLayout {
        val size = min(heightDp * FORMATION_HEIGHT_RATIO, (widthDp * 0.62f) / BOLT_ASPECT)
        val boltW = size * BOLT_ASPECT
        val ox = (widthDp - boltW) * 0.5f
        val oy = (heightDp - size) * 0.5f
        val raw = floatArrayOf(
            0.72f * boltW, 0.00f * size,
            0.24f * boltW, 0.52f * size,
            0.54f * boltW, 0.52f * size,
            0.28f * boltW, 1.00f * size,
            0.76f * boltW, 0.48f * size,
            0.46f * boltW, 0.48f * size,
        )
        val resampled = resamplePolygon(raw, count)
        val slots = ArrayList<Slot>(count)
        for (order in 0 until count) {
            slots.add(
                Slot(
                    x = ox + resampled[order * 2],
                    y = oy + resampled[order * 2 + 1],
                    comp = 0,
                    order = order,
                ),
            )
        }
        return ShapeLayout(
            slots = slots,
            centerX = ox + boltW * 0.5f,
            centerY = oy + size * 0.5f,
            height = size,
        )
    }

    fun buildLogoLayout(count: Int, widthDp: Float, heightDp: Float): ShapeLayout {
        val sourcePath = cachedLogoPath
        if (sourcePath == null || count <= 0 || widthDp <= 0f || heightDp <= 0f) {
            return buildCrossLayout(count, widthDp, heightDp)
        }
        val path = Path(sourcePath)
        val bounds = RectF()
        path.computeBounds(bounds, true)
        if (bounds.width() <= 0f || bounds.height() <= 0f) {
            return buildCrossLayout(count, widthDp, heightDp)
        }

        val size = min(heightDp * FORMATION_HEIGHT_RATIO, widthDp * 0.52f)
        val cx = widthDp * 0.5f
        val cy = heightDp * 0.5f
        val scale = size / max(bounds.width(), bounds.height())
        val matrix = Matrix().apply {
            postTranslate(-bounds.centerX(), -bounds.centerY())
            postScale(scale, scale)
            postTranslate(cx, cy)
        }
        path.transform(matrix)

        val contourLengths = ArrayList<Float>()
        val measure = PathMeasure(path, false)
        var totalLength = 0f
        do {
            val len = measure.length
            if (len > 0f) {
                contourLengths.add(len)
                totalLength += len
            }
        } while (measure.nextContour())

        if (contourLengths.isEmpty() || totalLength <= 0f) {
            return buildCrossLayout(count, widthDp, heightDp)
        }

        val counts = IntArray(contourLengths.size)
        var sumCounts = 0
        var longestIndex = 0
        for (i in contourLengths.indices) {
            if (contourLengths[i] > contourLengths[longestIndex]) longestIndex = i
            val c = (contourLengths[i] / totalLength * count).toInt().coerceAtLeast(3)
            counts[i] = c
            sumCounts += c
        }
        counts[longestIndex] = max(1, counts[longestIndex] + (count - sumCounts))

        val pos = FloatArray(2)
        val samplingMeasure = PathMeasure(path, false)
        val slots = ArrayList<Slot>(count)
        var contourIdx = 0
        do {
            val len = samplingMeasure.length
            if (len <= 0f) continue
            if (contourIdx >= counts.size) break
            val contourCount = counts[contourIdx]
            if (contourCount > 0) {
                val step = len / contourCount
                for (order in 0 until contourCount) {
                    samplingMeasure.getPosTan(order * step, pos, null)
                    slots.add(
                        Slot(
                            x = pos[0],
                            y = pos[1],
                            comp = contourIdx,
                            order = order,
                        ),
                    )
                }
            }
            contourIdx++
        } while (samplingMeasure.nextContour())

        if (slots.isEmpty()) {
            return buildCrossLayout(count, widthDp, heightDp)
        }
        return ShapeLayout(
            slots = slots,
            centerX = cx,
            centerY = cy,
            height = bounds.height() * scale,
        )
    }

    fun buildStaticLayout(shape: ParticleShape, count: Int, widthDp: Float, heightDp: Float): ShapeLayout =
        when (shape) {
            ParticleShape.CROSS -> buildCrossLayout(count, widthDp, heightDp)
            ParticleShape.BOLT -> buildBoltLayout(count, widthDp, heightDp)
            ParticleShape.LOGO -> buildLogoLayout(count, widthDp, heightDp)
            else -> buildCrossLayout(count, widthDp, heightDp)
        }

    private class PairDist(val p: Int, val s: Int, val d: Float)

    fun matchSlots(particles: List<Particle>, slots: List<Slot>): IntArray {
        val pairs = ArrayList<PairDist>(particles.size * slots.size)
        for (p in particles.indices) {
            val px = particles[p].x
            val py = particles[p].y
            for (s in slots.indices) {
                pairs.add(PairDist(p, s, hypot(px - slots[s].x, py - slots[s].y)))
            }
        }
        pairs.sortBy { it.d }

        val assigned = IntArray(particles.size) { -1 }
        val usedSlots = BooleanArray(slots.size)
        val target = min(particles.size, slots.size)
        var matched = 0

        for (i in pairs.indices) {
            if (matched == target) break
            val pair = pairs[i]
            if (assigned[pair.p] == -1 && !usedSlots[pair.s]) {
                assigned[pair.p] = pair.s
                usedSlots[pair.s] = true
                matched++
            }
        }
        return assigned
    }

    fun selectNearestMembers(
        particles: List<Particle>,
        memberLimit: Int,
        cx: Float,
        cy: Float,
        outMembers: MutableList<Particle>,
    ): List<Particle> {
        outMembers.clear()
        if (particles.isEmpty()) return outMembers

        val targetCount = min(memberLimit, particles.size)
        val rankedIndices = Array(particles.size) { it }
        rankedIndices.sortWith { a, b ->
            val da = (particles[a].x - cx) * (particles[a].x - cx) + (particles[a].y - cy) * (particles[a].y - cy)
            val db = (particles[b].x - cx) * (particles[b].x - cx) + (particles[b].y - cy) * (particles[b].y - cy)
            da.compareTo(db)
        }

        val chosen = BooleanArray(particles.size)
        for (i in 0 until targetCount) {
            chosen[rankedIndices[i]] = true
        }
        for (i in particles.indices) {
            val p = particles[i]
            p.isMember = chosen[i]
            p.burstEnergy = 0f
            if (p.isMember) outMembers.add(p)
        }
        return outMembers
    }

    fun assignRingOrder(
        members: List<Particle>,
        cx: Float,
        cy: Float,
        startAngle: Float,
    ) {
        val sorted = ArrayList<Pair<Particle, Float>>(members.size)
        for (i in members.indices) {
            val p = members[i]
            val a = (atan2(p.y - cy, p.x - cx) - startAngle + TWO_PI * 2f) % TWO_PI
            sorted.add(p to a)
        }
        sorted.sortBy { it.second }
        for (idx in sorted.indices) {
            sorted[idx].first.ring = idx
        }
    }

    fun fillRingSlots(
        out: FloatArray,
        count: Int,
        cx: Float,
        cy: Float,
        radius: Float,
        angle: Float,
    ): FloatArray {
        val buf = if (out.size == count * 2) out else FloatArray(count * 2)
        for (i in 0 until count) {
            val a = (i.toFloat() / count.toFloat()) * TWO_PI + angle
            buf[i * 2] = cx + cos(a) * radius
            buf[i * 2 + 1] = cy + sin(a) * radius
        }
        return buf
    }
}