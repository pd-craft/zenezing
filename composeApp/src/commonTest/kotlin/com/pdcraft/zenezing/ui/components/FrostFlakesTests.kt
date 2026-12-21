package com.pdcraft.zenezing.ui.components

import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.ui.theme.themePresetFor
import kotlin.math.ceil
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Test inputs: the track's width and the layout seed. The look's own values are read from the Christmas preset.
private const val TRACK_WIDTH_PX = 900f
private const val LAYOUT_SEED = 7
private const val DISTANCE_TOLERANCE_PX = 0.01f
private const val DENSITY_TOLERANCE = 0.15f
private const val TENTHS = 10
// Seeds averaged over: each slider seeds its layout by its label.
private const val SEEDS = 64

@Suppress("FunctionName")
class FrostFlakesTests {
    private val preset = themePresetFor(ThemeMode.Christmas)
    private val look = preset.frost!!
    private val heightPx = preset.sizes.sliderBarHeight.value
    private val startPx = look.nameClearance.value
    private val endPx = TRACK_WIDTH_PX
    private val px =
        FrostPx(
            flakeMin = look.flakeMin.value,
            flakeMax = look.flakeMax.value,
            speckRadiusMin = look.speckRadiusMin.value,
            speckRadiusMax = look.speckRadiusMax.value,
            flakeSpacing = look.flakeSpacing.value,
        )
    private val field = FrostField(startPx, endPx, heightPx)
    private val layout = frostFlakeLayout(field, look, px, LAYOUT_SEED)

    @Test
    fun FrostFlakes_StayOnTheTrack() {
        assertTrue(layout.flakeX.isNotEmpty(), "no flakes: the test would pass on nothing")
        for (i in layout.flakeX.indices) {
            val radius = layout.flakeSizePx[i] / 2f
            assertTrue(
                layout.flakeX[i] - radius >= startPx && layout.flakeX[i] + radius <= endPx,
                "flake $i at ${layout.flakeX[i]} of size ${layout.flakeSizePx[i]} leaves [$startPx, $endPx]",
            )
        }
        for (i in layout.speckX.indices) {
            assertTrue(layout.speckX[i] in startPx..endPx, "speck $i at ${layout.speckX[i]} leaves [$startPx, $endPx]")
        }
    }

    @Test
    fun FrostFlakes_GradedTowardTheEnd() {
        val freeEndPx = startPx + look.emptyShare * (endPx - startPx)
        val middleX = (freeEndPx + endPx) / 2f
        val nearSizes = layout.flakeX.indices.filter { layout.flakeX[it] < middleX }.map { layout.flakeSizePx[it] }
        val farSizes = layout.flakeX.indices.filter { layout.flakeX[it] >= middleX }.map { layout.flakeSizePx[it] }
        assertTrue(nearSizes.isNotEmpty() && farSizes.isNotEmpty(), "both halves of the field need flakes")
        assertTrue(farSizes.average() > nearSizes.average(), "far ${farSizes.average()} must exceed near ${nearSizes.average()}")
        for (size in layout.flakeSizePx) {
            assertTrue(size in px.flakeMin..px.flakeMax, "size $size outside [${px.flakeMin}, ${px.flakeMax}]")
        }
    }

    @Test
    fun FrostFlakes_LeftShareStaysFree() {
        val freeEndPx = startPx + look.emptyShare * (endPx - startPx)
        for (i in layout.flakeX.indices) {
            assertTrue(layout.flakeX[i] >= freeEndPx, "flake $i at ${layout.flakeX[i]} is inside the free share before $freeEndPx")
        }
    }

    @Test
    fun FrostFlakes_NoTwoFlakesTouch() {
        for (i in layout.flakeX.indices) {
            for (j in i + 1 until layout.flakeX.size) {
                val dx = layout.flakeX[i] - layout.flakeX[j]
                val dy = layout.flakeY[i] - layout.flakeY[j]
                val distance = sqrt(dx * dx + dy * dy)
                val least = (layout.flakeSizePx[i] + layout.flakeSizePx[j]) / 2f + px.flakeSpacing
                assertTrue(distance >= least - DISTANCE_TOLERANCE_PX, "flakes $i and $j are $distance apart, least $least")
            }
        }
    }

    @Test
    fun FrostFlakes_SameSeedSameLayout() {
        val again = frostFlakeLayout(field, look, px, LAYOUT_SEED)
        assertTrue(layout.flakeX.contentEquals(again.flakeX) && layout.flakeSizePx.contentEquals(again.flakeSizePx))
        assertTrue(layout.speckX.contentEquals(again.speckX) && layout.speckY.contentEquals(again.speckY))
        val other = frostFlakeLayout(field, look, px, LAYOUT_SEED + 1)
        assertFalse(layout.flakeX.contentEquals(other.flakeX), "another seed must move the flakes")
    }

    @Test
    fun FrostSpecks_CountIsTheLookValue() {
        assertEquals(look.specks, layout.speckX.size)
    }

    // Every tenth of the track past the free share holds about the mean flakes per length: no thinning or crowding along the track.
    @Test
    fun FrostFlakes_EvenlySpreadAlong() {
        val tenthPx = (endPx - startPx) / TENTHS
        val counts = IntArray(TENTHS)
        for (seed in 0 until SEEDS) {
            for (x in frostFlakeLayout(field, look, px, seed).flakeX) {
                counts[((x - startPx) / tenthPx).toInt().coerceIn(0, TENTHS - 1)]++
            }
        }
        val firstCovered = ceil(look.emptyShare * TENTHS).toInt()
        val covered = firstCovered until TENTHS
        val mean = covered.sumOf { counts[it] }.toFloat() / covered.count()
        for (tenth in covered) {
            assertTrue(
                counts[tenth].toFloat() in mean * (1f - DENSITY_TOLERANCE)..mean * (1f + DENSITY_TOLERANCE),
                "tenth $tenth: ${counts[tenth]} flakes over $SEEDS bars, mean $mean",
            )
        }
    }

    // Each slider seeds its layout by its label, so a neighbour shows other flakes.
    @Test
    fun FrostFlakes_OtherLabelOtherPattern() {
        val pitch = frostFlakeLayout(field, look, px, "Pitch".hashCode())
        val volume = frostFlakeLayout(field, look, px, "Volume".hashCode())
        assertFalse(pitch.flakeX.contentEquals(volume.flakeX), "two sliders share one flake pattern")
    }
}
