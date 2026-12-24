package com.pdcraft.zenezing.ui.instrument

import com.pdcraft.zenezing.domain.touch.GridHitTest
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.domain.touch.PadConfig
import com.pdcraft.zenezing.domain.touch.PadIndex
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PadTiling
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class PadLayoutTests {
    // A portrait phone canvas: the grid is 1080 px square, 210 px down from the canvas top; cells 360 px, pads 336 px (gap 24 px).
    private val portrait = padLayout(width = 1080f, height = 1500f, gap = GAP)

    private fun strengthAt(layout: PadLayout, x: Float, y: Float): Int {
        val pad = layout.padAt(x, y)
        return HitStrength.forTouch(layout.heightAt(pad, y), minVelocity = HitStrength.MIN, maxVelocity = HitStrength.MAX)
    }

    private fun padTop(layout: PadLayout, pad: Int): Float = layout.centreY(pad) - layout.padHeight / 2f

    private fun assertNear(expected: Float, actual: Float, what: String) = assertEquals(expected, actual, NEAR, what)

    @Test
    fun Layout_SquareCellsOnTheSmallerSideCentred() {
        assertEquals(PadConfig.ROWS * PadConfig.COLUMNS, portrait.padCount)
        assertEquals(336f, portrait.padWidth)
        assertEquals(336f, portrait.padHeight)
        for (pad in 0 until portrait.padCount) {
            assertEquals(floatArrayOf(180f, 540f, 900f)[pad % 3], portrait.centreX(pad), "x of pad $pad")
            assertEquals(floatArrayOf(390f, 750f, 1110f)[pad / 3], portrait.centreY(pad), "y of pad $pad")
        }
        val landscape = padLayout(width = 1500f, height = 1080f, gap = GAP)
        assertEquals(390f, landscape.centreX(0))
        assertEquals(180f, landscape.centreY(0))
        assertEquals(1110f, landscape.centreX(8))
        assertEquals(900f, landscape.centreY(8))
    }

    // Major15 on 1500 × 2100: the 1500 px square 300 px down in 5 × 3 cells of 300 × 500 px, tall pads of 280 × 480 px.
    @Test
    fun Layout_Major15TallBars() {
        val bars = padLayout(width = 1500f, height = 2100f, gap = 20f, mode = PadLayoutMode.Major15)
        assertEquals(15, bars.padCount)
        assertEquals(280f, bars.padWidth)
        assertEquals(480f, bars.padHeight)
        for (pad in 0 until 15) {
            assertEquals(floatArrayOf(150f, 450f, 750f, 1050f, 1350f)[pad % 5], bars.centreX(pad), "x of pad $pad")
            assertEquals(floatArrayOf(550f, 1050f, 1550f)[pad / 5], bars.centreY(pad), "y of pad $pad")
        }
        assertEquals(PadIndex(14), bars.padAt(1500f, 2100f))
        // The whole 480 px of a bar is its velocity travel.
        assertEquals(HitStrength.MAX, strengthAt(bars, 750f, 1050f - 240f + 1f))
        assertEquals(HitStrength.MIN, strengthAt(bars, 750f, 1050f + 240f))
    }

    // WickiCompact on 692.8 × 800 (4 cells by 8 circumradii: a regular honeycomb, no stretch): circumradius 100, cells 173.2 px apart,
    // rows 150 px apart; the short rows sit half a cell in. HarmonicCompact is the same honeycomb turned flat-top, its columns left to
    // right.
    @Test
    fun Layout_HexagonCentresAndSizes() {
        val cell = 100f * sqrt(3f)
        val wicki = padLayout(width = 4f * cell, height = 800f, gap = 0f, mode = PadLayoutMode.WickiCompact)
        assertNear(cell, wicki.padWidth, "pointy width")
        assertNear(200f, wicki.padHeight, "pointy height")
        assertNear(cell / 2f, wicki.centreX(0), "pad 0 x")
        assertNear(100f, wicki.centreY(0), "pad 0 y")
        assertNear(0.5f, wicki.hexShoulder, "regular shoulder")
        assertNear(cell, wicki.centreX(4), "pad 4 x")
        assertNear(250f, wicki.centreY(4), "pad 4 y")
        assertNear(700f, wicki.centreY(17), "pad 17 y")
        val harmonic = padLayout(width = 800f, height = 4f * cell, gap = 0f, mode = PadLayoutMode.HarmonicCompact)
        assertNear(200f, harmonic.padWidth, "flat width")
        assertNear(cell, harmonic.padHeight, "flat height")
        assertNear(100f, harmonic.centreX(0), "pad 0 x")
        assertNear(cell / 2f, harmonic.centreY(0), "pad 0 y")
        assertNear(250f, harmonic.centreX(4), "pad 4 x")
        assertNear(cell, harmonic.centreY(4), "pad 4 y")
        // A 20 px gap takes 20 px off the flat-to-flat size and keeps the hexagon regular.
        val gapped = padLayout(width = 4f * cell, height = 800f, gap = 20f, mode = PadLayoutMode.WickiCompact)
        assertNear(cell - 20f, gapped.padWidth, "gapped width")
        assertNear((cell - 20f) * 2f / sqrt(3f), gapped.padHeight, "gapped height")
    }

    // The canvas has no size until its first layout pass, and the first frame is drawn with that layout.
    @Test
    fun Layout_CanvasOfNoSizeGivesPadsOfNoSize() {
        for (mode in PadLayoutMode.entries) {
            val layout = padLayout(width = 0f, height = 0f, gap = GAP, mode = mode)
            assertEquals(0f, layout.padWidth, "$mode width")
            assertEquals(0f, layout.padHeight, "$mode height")
            assertTrue(layout.hexShoulder in 0f..1f, "$mode shoulder ${layout.hexShoulder}")
        }
    }

    // WickiFull on 1080 × 996 (a portrait phone, full width): the 7-cell rows fill the width (cells 154.29 px apart); rows 193.03 px
    // apart fill the height, the outer rows' tips 111.93 px from the edge; the straight sides reach 81.10 px from the centre (0.7246 of
    // the tip). Regular would be 0.5: the hexagons grow taller by longer sides and flatter ends.
    @Test
    fun Layout_HexagonsGrowTallerByTheirSides() {
        val layout = padLayout(width = 1080f, height = 996f, gap = 0f, mode = PadLayoutMode.WickiFull)
        assertNear(154.2857f, layout.padWidth, "width")
        assertNear(2f * 111.9315f, layout.padHeight, "height")
        assertNear(111.9315f, layout.centreY(0), "row 0")
        assertNear(111.9315f + 193.0342f, layout.centreY(7), "row 1")
        assertNear(0.7246f, layout.hexShoulder, "shoulder")
    }

    // Every hexagonal layout on a portrait phone and on a tall canvas: just inside each corner of a drawn hexagon (gap 0) plays that
    // pad, just outside (on the canvas) plays another one, so the outline drawn is the touch's cell.
    @Test
    fun Layout_TheDrawnHexagonIsTheHitCell() {
        for (mode in PadLayoutMode.entries) {
            if (mode.tiling == PadTiling.Rect) continue
            for (canvas in listOf(1080f to 996f, 800f to 1000f)) {
                val layout = padLayout(width = canvas.first, height = canvas.second, gap = 0f, mode = mode)
                val pointy = mode.tiling == PadTiling.HexPointy
                for (pad in 0 until layout.padCount) assertCornersSplit(layout, pad, pointy, "${mode.name} ${canvas.first}")
            }
        }
    }

    private fun assertCornersSplit(layout: PadLayout, pad: Int, pointy: Boolean, what: String) {
        for (corner in hexCorners(layout, pointy)) {
            val x = layout.centreX(pad) + corner.first
            val y = layout.centreY(pad) + corner.second
            val probe = "$what pad $pad corner $corner"
            assertEquals(PadIndex(pad), layout.padAt(x - corner.first * OFF_CORNER, y - corner.second * OFF_CORNER), probe)
            val outX = x + corner.first * OFF_CORNER
            val outY = y + corner.second * OFF_CORNER
            if (onCanvas(layout, outX, outY)) assertTrue(layout.padAt(outX, outY) != PadIndex(pad), probe)
        }
    }

    private fun onCanvas(layout: PadLayout, x: Float, y: Float): Boolean = x in 0f..layout.width && y in 0f..layout.height

    // A hexagon's corners from its centre, clockwise from its tip: the tips half its extent across the lines away, the side corners
    // its shoulder of that.
    private fun hexCorners(layout: PadLayout, pointy: Boolean): List<Pair<Float, Float>> {
        val halfAlong = (if (pointy) layout.padWidth else layout.padHeight) / 2f
        val tip = (if (pointy) layout.padHeight else layout.padWidth) / 2f
        val side = tip * layout.hexShoulder
        val alongAcross = listOf(0f to -tip, halfAlong to -side, halfAlong to side, 0f to tip, -halfAlong to side, -halfAlong to -side)
        return alongAcross.map { if (pointy) it else it.second to it.first }
    }

    // Every layout: pads inside the canvas; rectangular ones flush with the square on one axis, hexagonal ones with the canvas on both;
    // nearest neighbours split at their midpoint; the pad's height runs 0 to 1 top to bottom.
    @Test
    fun Layout_EveryModeBoundsFlushEdgesHitsAndHeight() {
        for (mode in PadLayoutMode.entries) {
            val layout = padLayout(width = 800f, height = 1000f, gap = 0f, mode = mode)
            assertEquals(mode.padCount, layout.padCount, mode.name)
            for (pad in 0 until layout.padCount) {
                assertEquals(PadIndex(pad), layout.padAt(layout.centreX(pad), layout.centreY(pad)), "${mode.name} centre $pad")
                val padTop = padTop(layout, pad)
                assertNear(0f, layout.heightAt(PadIndex(pad), padTop), "${mode.name} top $pad")
                assertNear(0.5f, layout.heightAt(PadIndex(pad), layout.centreY(pad)), "${mode.name} middle $pad")
                assertNear(1f, layout.heightAt(PadIndex(pad), padTop + layout.padHeight), "${mode.name} bottom $pad")
            }
            assertBounds(mode, layout)
            assertNeighboursSplitAtTheirMidpoint(mode, layout)
        }
    }

    // On the 800 × 1000 canvas: the square is 800 px, 100 px down.
    private fun assertBounds(mode: PadLayoutMode, layout: PadLayout) {
        var left = Float.MAX_VALUE
        var right = 0f
        var top = Float.MAX_VALUE
        var bottom = 0f
        for (pad in 0 until layout.padCount) {
            left = minOf(left, layout.centreX(pad) - layout.padWidth / 2f)
            right = maxOf(right, layout.centreX(pad) + layout.padWidth / 2f)
            top = minOf(top, layout.centreY(pad) - layout.padHeight / 2f)
            bottom = maxOf(bottom, layout.centreY(pad) + layout.padHeight / 2f)
        }
        if (mode.tiling == PadTiling.Rect) {
            assertTrue(left >= -NEAR && right <= 800f + NEAR && top >= 100f - NEAR && bottom <= 900f + NEAR, "${mode.name} in the square")
            assertTrue((left < NEAR && right > 800f - NEAR) || (top < 100f + NEAR && bottom > 900f - NEAR), "${mode.name} flush")
        } else {
            assertNear(0f, left, "${mode.name} left")
            assertNear(800f, right, "${mode.name} right")
            assertNear(0f, top, "${mode.name} top")
            assertNear(1000f, bottom, "${mode.name} bottom")
        }
    }

    private fun assertNeighboursSplitAtTheirMidpoint(mode: PadLayoutMode, layout: PadLayout) {
        val step = if (mode == PadLayoutMode.Grid3x3) 800f / 3f else nearestNeighbour(layout, 0)
        for (pad in 0 until layout.padCount) {
            for (other in pad + 1 until layout.padCount) {
                val dx = layout.centreX(other) - layout.centreX(pad)
                val dy = layout.centreY(other) - layout.centreY(pad)
                if (hitDistance(dx, dy) > step + NEAR) continue
                val midX = layout.centreX(pad) + dx / 2f
                val midY = layout.centreY(pad) + dy / 2f
                val offX = dx * OFF_MIDPOINT
                val offY = dy * OFF_MIDPOINT
                assertEquals(PadIndex(pad), layout.padAt(midX - offX, midY - offY), "${mode.name} $pad|$other")
                assertEquals(PadIndex(other), layout.padAt(midX + offX, midY + offY), "${mode.name} $other|$pad")
            }
        }
    }

    private fun hitDistance(dx: Float, dy: Float): Float = sqrt(dx * dx + dy * dy)

    private fun nearestNeighbour(layout: PadLayout, pad: Int): Float {
        var nearest = Float.MAX_VALUE
        for (other in 0 until layout.padCount) {
            if (other == pad) continue
            val dx = layout.centreX(other) - layout.centreX(pad)
            val dy = layout.centreY(other) - layout.centreY(pad)
            nearest = minOf(nearest, hitDistance(dx, dy))
        }
        return nearest
    }

    @Test
    fun Layout_GapLeavesThePadSmallerThanItsCell() {
        assertEquals(360f, padLayout(width = 1080f, height = 1500f, gap = 0f).padWidth)
        val tiny = padLayout(width = 30f, height = 30f, gap = GAP)
        assertEquals(0f, tiny.padWidth, "a gap wider than the cell")
        assertEquals(0f, tiny.padHeight, "a gap wider than the cell")
    }

    // The same on every pad: loudest at its top, softest at its bottom, the line's middle at 52.5 % of its height.
    @Test
    fun HitPath_EveryPadLoudestAtItsTopSoftestAtItsBottom() {
        for (pad in 0 until portrait.padCount) {
            val x = portrait.centreX(pad)
            val top = padTop(portrait, pad)
            assertEquals(PadIndex(pad), portrait.padAt(x, top), "pad $pad top")
            assertEquals(HitStrength.MAX, strengthAt(portrait, x, top + 1f), "pad $pad top")
            assertEquals(64, strengthAt(portrait, x, top + 0.525f * portrait.padHeight), "pad $pad middle")
            assertEquals(HitStrength.MIN, strengthAt(portrait, x, top + portrait.padHeight), "pad $pad bottom")
            // Left and right make no difference.
            assertEquals(strengthAt(portrait, x - 150f, top + 100f), strengthAt(portrait, x + 150f, top + 100f), "pad $pad sides")
        }
    }

    @Test
    fun HitPath_CentrePadNoLongerLoudAtItsCentre() {
        assertEquals(PadIndex(4), portrait.padAt(540f, 750f))
        // Its centre is half-way down: (0.5 − 0.05) / 0.95 of the line, 127 − 59.68 → 67.
        assertEquals(67, strengthAt(portrait, 540f, 750f))
    }

    @Test
    fun HitPath_GapsAndMarginPlayTheNearestPadEdge() {
        // The gap between pad 1 (bottom edge 558) and pad 4 (top edge 582): each half plays its own pad's nearer edge.
        assertEquals(PadIndex(1), portrait.padAt(540f, 565f))
        assertEquals(HitStrength.MIN, strengthAt(portrait, 540f, 565f))
        assertEquals(PadIndex(4), portrait.padAt(540f, 575f))
        assertEquals(HitStrength.MAX, strengthAt(portrait, 540f, 575f))
        // Above and below the grid: the top margin plays the top row's top, the bottom margin the bottom row's bottom.
        assertEquals(PadIndex(1), portrait.padAt(540f, 100f))
        assertEquals(HitStrength.MAX, strengthAt(portrait, 540f, 100f))
        assertEquals(PadIndex(7), portrait.padAt(540f, 1500f))
        assertEquals(HitStrength.MIN, strengthAt(portrait, 540f, 1500f))
    }

    @Test
    fun HitPath_OutsideTheCanvasNoHit() {
        assertEquals(GridHitTest.NO_HIT, portrait.padAt(-1f, 750f))
        assertEquals(GridHitTest.NO_HIT, portrait.padAt(540f, 1501f))
        assertEquals(GridHitTest.NO_HIT, portrait.padAt(1081f, 100f))
    }

    @Test
    fun Marker_GridLine() {
        val layout = padLayout(width = 300f, height = 330f, gap = 10f)
        assertEquals(
            "ZENEZING ui: grid x=0.0 y=120.5 w=300.0 h=330.0 side=90.0 " +
                "centres=50.0:65.0;150.0:65.0;250.0:65.0;50.0:165.0;150.0:165.0;250.0:165.0;50.0:265.0;150.0:265.0;250.0:265.0",
            gridMarker(screenX = 0f, screenY = 120.5f, layout = layout),
        )
    }

    @Test
    fun Layout_LargeTabletSlotCapsPadSideAndCentresGrid() {
        // 1600 x 1200 tablet slot with maxPadSide 360 and gap 32 -> cell 392, grid 1176 x 1176, centred at (212, 12).
        val tablet = padLayout(width = 1600f, height = 1200f, gap = 32f, maxPadSide = 360f)
        assertEquals(360f, tablet.padWidth)
        assertEquals(212f + 196f, tablet.centreX(0))
        assertEquals(12f + 196f, tablet.centreY(0))
        assertEquals(212f + 2.5f * 392f, tablet.centreX(8))
        assertEquals(12f + 2.5f * 392f, tablet.centreY(8))
        // Left margin outside the capped grid still plays the nearest pad's nearest edge.
        assertEquals(PadIndex(0), tablet.padAt(10f, tablet.centreY(0)))
        assertEquals(PadIndex(8), tablet.padAt(1590f, 1190f))
        assertEquals(HitStrength.MIN, strengthAt(tablet, 1590f, 1190f))
    }

    @Test
    fun Marker_OffsetOriginPreservesScreenPosition() {
        val landscape = padLayout(width = 900f, height = 900f, gap = 24f)
        val marker = gridMarker(screenX = 48f, screenY = 64f, layout = landscape)
        assertEquals(true, marker.startsWith("ZENEZING ui: grid x=48.0 y=64.0 w=900.0 h=900.0 side=276.0 centres="))
    }

    private companion object {
        const val GAP = 24f
        const val NEAR = 0.01f

        // How far past a neighbour midpoint, as a fraction of the centre distance, a probe sits.
        const val OFF_MIDPOINT = 0.01f

        // How far inside or outside a hexagon's corner, as a fraction of its distance from the centre, a probe sits.
        const val OFF_CORNER = 0.01f
    }
}
