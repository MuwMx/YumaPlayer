/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.player.player_0

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/**
 * Custom single-pass Layout for the full-screen player.
 *
 * Slot order: toolbar (0), cover (1), controls (2), inlineLyrics (3).
 */
@Composable
fun PlayerLayout(
    modifier: Modifier = Modifier,
    toolbar: @Composable () -> Unit,
    cover: @Composable () -> Unit,
    controls: @Composable () -> Unit,
    inlineLyrics: @Composable () -> Unit = {},
) {
    Layout(
        content = {
            toolbar()
            cover()
            controls()
            inlineLyrics()
        },
        modifier = modifier,
        measurePolicy = MeasurePolicy { measurables, constraints ->
            check(measurables.size == 4) {
                "PlayerLayout expects exactly 4 root children: toolbar, cover, controls, inlineLyrics"
            }

            val toolbarMeasurable      = measurables[0]
            val coverMeasurable        = measurables[1]
            val controlsMeasurable     = measurables[2]
            val inlineLyricsMeasurable = measurables[3]

            val maxW = constraints.maxWidth
            val maxH = constraints.maxHeight

            // ── 1. Measure toolbar (allow widthIn inside child to work) ────────
            val toolbarPlaceable = toolbarMeasurable.measure(
                Constraints(
                    minWidth  = 0,
                    maxWidth  = maxW,
                    minHeight = 0,
                    maxHeight = maxH
                )
            )
            val toolbarH = toolbarPlaceable.height

            // ── 2. Measure controls (allow widthIn inside child to work) ───────
            val controlsPlaceable = controlsMeasurable.measure(
                Constraints(
                    minWidth  = 0,
                    maxWidth  = maxW,
                    minHeight = 0,
                    maxHeight = (maxH - toolbarH).coerceAtLeast(0)
                )
            )
            val controlsH = controlsPlaceable.height

            // ── 3. Space left for the cover ───────────────────────────────────
            val availableCoverH = (maxH - toolbarH - controlsH).coerceAtLeast(0)

            // ── 4. Measure cover — square, constrained to available space ─────
            val coverSide = minOf(maxW, availableCoverH)
            val coverPlaceable = coverMeasurable.measure(
                Constraints.fixed(coverSide, coverSide)
            )
            val coverH = coverPlaceable.height

            // ── 5. Measure inline lyrics overlay without affecting cover/controls
            val inlineLyricsPlaceable = inlineLyricsMeasurable.measure(
                Constraints(
                    minWidth  = 0,
                    maxWidth  = maxW,
                    minHeight = 0,
                    maxHeight = maxH
                )
            )

            // ── 6. Place (all components centered horizontally) ───────────────
            val toolbarX      = (maxW - toolbarPlaceable.width) / 2
            val coverX        = (maxW - coverPlaceable.width) / 2
            val coverY        = toolbarH + (availableCoverH - coverH) / 2
            val controlsX     = (maxW - controlsPlaceable.width) / 2
            val controlsY     = maxH - controlsH
            val inlineLyricsX = (maxW - inlineLyricsPlaceable.width) / 2
            val inlineLyricsBottomMargin = 4.dp.roundToPx()
            val inlineLyricsY = (controlsY - inlineLyricsPlaceable.height - inlineLyricsBottomMargin)
                .coerceAtLeast(coverY)

            layout(maxW, maxH) {
                coverPlaceable.placeRelative(x = coverX, y = coverY)
                inlineLyricsPlaceable.placeRelative(x = inlineLyricsX, y = inlineLyricsY)
                controlsPlaceable.placeRelative(x = controlsX, y = controlsY)
                toolbarPlaceable.placeRelative(x = toolbarX, y = 0)
            }
        }
    )
}