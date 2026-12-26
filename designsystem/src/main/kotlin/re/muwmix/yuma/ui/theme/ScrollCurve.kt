/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import kotlin.math.abs

@Immutable
data class ScrollCurveSpec(
    val enabled: Boolean = true,
    val edgeFraction: Float = 0.13f,
    val maxRotationX: Float = 18f,
    val minScale: Float = 0.94f,
    val minAlpha: Float = 0.80f,
    val cameraDistance: Float = 12f,
)

val LocalScrollCurveSpec = compositionLocalOf { ScrollCurveSpec() }

@Stable
class ScrollCurveViewport {
    internal var coordinates: LayoutCoordinates? = null
    internal var scrollTick by mutableIntStateOf(0)

    internal val nestedScrollConnection: NestedScrollConnection =
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (consumed.y != 0f) {
                    scrollTick++
                }
                return Offset.Zero
            }
        }
}

@Composable
fun rememberScrollCurveViewport(): ScrollCurveViewport = remember { ScrollCurveViewport() }

val LocalScrollCurveViewport = compositionLocalOf<ScrollCurveViewport?> { null }

fun Modifier.scrollCurveViewport(viewport: ScrollCurveViewport): Modifier =
    this
        .then(ScrollCurveViewportElement(viewport))
        .nestedScroll(viewport.nestedScrollConnection)

fun Modifier.scrollCurveItem(): Modifier = this.then(ScrollCurveItemElement)

private class ScrollCurveViewportElement(
    private val viewport: ScrollCurveViewport,
) : ModifierNodeElement<ScrollCurveViewportNode>() {
    override fun create(): ScrollCurveViewportNode = ScrollCurveViewportNode(viewport)

    override fun update(node: ScrollCurveViewportNode) {
        if (node.viewport !== viewport) {
            node.viewport.coordinates = null
            node.viewport = viewport
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "scrollCurveViewport"
        properties["viewport"] = viewport
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ScrollCurveViewportElement) return false
        return viewport === other.viewport
    }

    override fun hashCode(): Int = viewport.hashCode()
}

private class ScrollCurveViewportNode(
    var viewport: ScrollCurveViewport,
) : Modifier.Node(), LayoutAwareModifierNode {
    override fun onPlaced(coordinates: LayoutCoordinates) {
        viewport.coordinates = coordinates
    }

    override fun onDetach() {
        viewport.coordinates = null
    }
}

private data object ScrollCurveItemElement : ModifierNodeElement<ScrollCurveItemNode>() {
    override fun create(): ScrollCurveItemNode = ScrollCurveItemNode()

    override fun update(node: ScrollCurveItemNode) = Unit

    override fun InspectorInfo.inspectableProperties() {
        name = "scrollCurveItem"
    }
}

private class ScrollCurveItemNode :
    Modifier.Node(),
    LayoutModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var itemCoordinates: LayoutCoordinates? = null
    private var placementTick by mutableIntStateOf(0)

    override fun onPlaced(coordinates: LayoutCoordinates) {
        itemCoordinates = coordinates
        placementTick++
    }

    override fun onDetach() {
        itemCoordinates = null
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                if (!isAttached) return@placeWithLayer
                val spec = currentValueOf(LocalScrollCurveSpec)
                if (!spec.enabled || currentValueOf(LocalDisableAnimations)) return@placeWithLayer
                val viewport = currentValueOf(LocalScrollCurveViewport) ?: return@placeWithLayer

                // Read ticks in the layer phase so scroll and placement updates invalidate draw/layer only.
                if (viewport.scrollTick < 0 || placementTick < 0) return@placeWithLayer

                val coords = itemCoordinates
                val viewportCoords = viewport.coordinates
                if (coords == null || !coords.isAttached || viewportCoords == null || !viewportCoords.isAttached) {
                    return@placeWithLayer
                }
                // A dialog is a window of its own: its items have no position in the viewport of the screen.
                if (coords.findRootCoordinates() !== viewportCoords.findRootCoordinates()) return@placeWithLayer

                val viewportHeight = viewportCoords.size.height.toFloat()
                if (viewportHeight <= 0f || spec.edgeFraction <= 0f) return@placeWithLayer

                val edgePx = viewportHeight * spec.edgeFraction
                val localTop = viewportCoords.localPositionOf(coords, Offset.Zero).y
                val itemCenterY = localTop + coords.size.height * 0.5f

                val signedProgress =
                    when {
                        itemCenterY < edgePx -> {
                            val raw = ((edgePx - itemCenterY) / edgePx).coerceIn(0f, 1f)
                            raw * raw
                        }
                        itemCenterY > viewportHeight - edgePx -> {
                            val raw = ((itemCenterY - (viewportHeight - edgePx)) / edgePx).coerceIn(0f, 1f)
                            -(raw * raw)
                        }
                        else -> 0f
                    }

                val absProgress = abs(signedProgress)
                if (absProgress > 0.0005f) {
                    transformOrigin = TransformOrigin.Center
                    cameraDistance = spec.cameraDistance
                    rotationX = signedProgress * spec.maxRotationX
                    val scale = 1f - absProgress * (1f - spec.minScale)
                    scaleX = scale
                    scaleY = scale
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = 1f - absProgress * (1f - spec.minAlpha)
                }
            }
        }
    }
}
