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
    private const val LOGO_TARGET_SIZE_DP = 170f
    private const val LOGO_SCREEN_RATIO = 0.42f
    private const val LOGO_PATH =
        "M534.6,244.4C536,244.7 537.5,245 538.9,245.3C542.6,246.2 546.4,247.1 550.1,247.9C556.8,249.5 563.5,251 570.1,252.5C570.9,252.7 571.6,252.8 572.3,253C580.8,254.9 589.4,256.7 598,258C605.5,259.2 612.9,260.9 620.3,262.6C624.7,263.6 629,264.6 633.3,265.6C634.7,265.9 634.7,265.9 636,266.2C644.5,268.1 653.1,270 661.6,271.9C663.2,272.2 664.7,272.5 666.3,272.9C673.7,274.5 681.1,276 688.5,277.4C705.1,280.4 721.6,284.3 738.1,288C743.9,289.3 749.7,290.6 755.5,291.8C757.6,292.3 759.8,292.8 762,293.3C762.9,293.4 763.8,293.6 764.8,293.8C771.4,295.3 777,298.3 782,303C783.6,306.4 784.3,309.2 784.3,313C784.3,313.9 784.3,314.9 784.3,315.9C784.3,317.5 784.3,317.5 784.3,319.1C784.3,320.8 784.3,320.8 784.3,322.5C784.3,326.2 784.3,329.9 784.3,333.7C784.3,336.2 784.3,338.8 784.3,341.4C784.3,346.8 784.3,352.2 784.3,357.6C784.2,363.8 784.3,370.1 784.3,376.3C784.3,382.3 784.3,388.4 784.3,394.4C784.3,396.9 784.3,399.5 784.3,402C784.3,405.6 784.3,409.2 784.3,412.7C784.3,413.8 784.3,414.9 784.3,415.9C784.2,421 784,425.2 782,430C781.3,430 780.7,430 780,430C779.7,431 779.3,432 779,433C776.7,434.4 776.7,434.4 773.8,435.6C772.8,436.1 771.8,436.5 770.9,436.9C760.7,440.8 750.7,439 740.3,436.6C736.1,435.6 731.8,434.8 727.5,434.2C719.1,432.9 710.8,431.1 702.5,429.2C699.6,428.5 696.7,427.9 693.8,427.2C686.6,425.6 679.4,424 672.2,422.4C666.1,421 660,419.6 653.9,418.3C651.1,417.6 648.3,417 645.4,416.3C636.3,414.3 627.3,412.5 618.1,411C612.5,410.1 607,409 601.4,407.7C600.5,407.5 599.6,407.3 598.7,407.1C595.9,406.4 593.1,405.8 590.3,405.1C586.6,404.3 582.9,403.4 579.2,402.6C578.4,402.4 577.5,402.2 576.7,402C569.7,400.4 562.8,398.8 555.8,397.3C554.8,397.1 553.7,396.9 552.6,396.7C550.1,396.1 547.5,395.6 545,395C545.1,433.6 545.2,472.2 545.3,510.8C545.3,515.4 545.4,520 545.4,524.5C545.4,525.4 545.4,526.3 545.4,527.3C545.4,542 545.5,556.7 545.5,571.3C545.5,586.4 545.6,601.5 545.6,616.6C545.7,625.9 545.7,635.2 545.7,644.5C545.7,650.9 545.8,657.3 545.8,663.7C545.8,667.3 545.8,671 545.8,674.7C545.8,689.3 546,703.8 546.8,718.3C547.2,726.3 547.2,734.3 547.2,742.2C547.2,744 547.2,745.7 547.2,747.5C547.2,751.2 547.2,754.8 547.2,758.5C547.2,762.2 547.2,765.9 547.2,769.5C547.3,801 546.7,832.5 543.1,863.9C543,864.7 543,865.4 542.9,866.2C541.4,879.2 539.7,892.2 537,905C536.8,905.7 536.7,906.5 536.5,907.2C534.5,916.5 531.7,928.7 524,935C480.1,949.6 393.5,894.3 355.2,875.3C352.9,874.1 350.5,872.9 348.2,871.7C344.6,869.9 341,868.2 337.5,866.4C323.9,859.6 310.5,852.6 297.2,845.2C295.3,844.2 293.3,843.1 291.4,842C197.4,790.5 197.4,790.5 186.9,766.6C187.1,759 192.7,753.7 197.9,748.8C238.3,712.5 291,687.5 339,663C339.8,662.6 340.6,662.2 341.4,661.8C366.3,649.1 391.4,636.9 417.1,625.8C420.1,624.5 423.1,623.2 426.1,621.9C443.3,614.5 460.9,607.1 479,602C479,601.3 479,600.5 479,599.8C479,556.3 478.9,512.8 478.9,469.3C478.9,464.1 478.9,458.9 478.9,453.6C478.9,452.1 478.9,452.1 478.9,450.5C478.9,433.7 478.9,416.8 478.8,400C478.8,382.7 478.8,365.5 478.8,348.2C478.8,337.5 478.8,326.9 478.8,316.2C478.8,308.9 478.8,301.6 478.8,294.3C478.8,290.1 478.8,285.9 478.8,281.6C478.8,277.8 478.8,273.9 478.8,270.1C478.8,268.7 478.8,267.3 478.8,265.9C478.7,264 478.7,262.1 478.8,260.2C478.8,259.1 478.8,258.1 478.8,257C479.1,252.5 479.9,249.1 483.2,246C499.9,235.5 516.5,240.2 534.6,244.4Z"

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

        val size = min(LOGO_TARGET_SIZE_DP, min(widthDp, heightDp) * LOGO_SCREEN_RATIO)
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