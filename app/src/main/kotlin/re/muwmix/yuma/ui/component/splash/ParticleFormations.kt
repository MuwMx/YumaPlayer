/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.splash

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal object ParticleFormations {
    private const val FORMATION_HEIGHT_RATIO = 0.35f
    private const val CROSS_THICKNESS = 0.15f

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