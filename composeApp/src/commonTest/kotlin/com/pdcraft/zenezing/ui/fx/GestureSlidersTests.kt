package com.pdcraft.zenezing.ui.fx

import com.pdcraft.zenezing.domain.gesture.GestureMath
import com.pdcraft.zenezing.domain.gesture.GestureRelease
import com.pdcraft.zenezing.domain.gesture.GestureTarget
import com.pdcraft.zenezing.domain.gesture.Macro
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@Suppress("FunctionName")
class GestureSlidersTests {
    // A 320 dp track with 32 dp ends (the theme's release snap width): each end takes 32 / 320 = 0.1 of it.
    private val snap = releaseSnap(320f, SNAP_DP)

    @Test
    fun ReleaseSnap_TheSnapWidthOfTheTrack_CappedBeforeMeasuring() {
        assertEquals(0.1f, snap, 1e-6f)
        assertEquals(0.05f, releaseSnap(320f, 16f), 1e-6f)
        assertEquals(0.25f, releaseSnap(0f, SNAP_DP))
        assertEquals(0.25f, releaseSnap(64f, SNAP_DP))
    }

    @Test
    fun ReleaseAt_EndsSnapToOffAndHold_GlideBetween() {
        assertEquals(GestureRelease.Off, releaseAt(0f, snap))
        assertEquals(GestureRelease.Off, releaseAt(0.0999f, snap))
        assertEquals(GestureRelease.Glide(GestureMath.GLIDE_MIN_MS), releaseAt(0.1f, snap))
        assertEquals(GestureRelease.Glide(305), releaseAt(0.5f, snap))
        assertEquals(GestureRelease.Glide(GestureMath.GLIDE_MAX_MS), releaseAt(0.9f, snap))
        assertEquals(GestureRelease.Hold, releaseAt(0.9001f, snap))
        assertEquals(GestureRelease.Hold, releaseAt(1f, snap))
    }

    @Test
    fun ReleasePosition_RoundTripsEveryWholeMs() {
        assertEquals(0f, releasePosition(GestureRelease.Off, snap))
        assertEquals(1f, releasePosition(GestureRelease.Hold, snap))
        for (ms in GestureMath.GLIDE_MIN_MS..GestureMath.GLIDE_MAX_MS) {
            assertEquals(GestureRelease.Glide(ms), releaseAt(releasePosition(GestureRelease.Glide(ms), snap), snap))
        }
    }

    @Test
    fun ReleaseReaderSteps_OneStepLeavesASnappingEnd_AtAnyTrackWidth() {
        for (widthDp in listOf(0f, 64f, 200f, 320f, 380f, 640f, 1200f)) {
            val share = releaseSnap(widthDp, SNAP_DP)
            // How Compose moves a slider for a screen reader: one of the gaps between its stops.
            val step = 1f / (releaseReaderSteps(share) - 1)
            assertIs<GestureRelease.Glide>(releaseAt(0f + step, share), "from Off at $widthDp dp")
            assertIs<GestureRelease.Glide>(releaseAt(1f - step, share), "from Hold at $widthDp dp")
        }
    }

    @Test
    fun Amount_WholePercentForAMacro_WholeSemitonesForPitchBend() {
        val space = GestureTarget.MacroTarget(Macro.Space)
        val bend = GestureTarget.PitchBend(reverse = false)
        assertEquals(43f, amountAt(space, 0.427f))
        assertEquals(5f, amountAt(bend, 0.43f))
        assertEquals(12f, amountAt(bend, 1.2f))
        assertEquals(0.5f, amountPosition(bend, 6f))
        assertEquals(1f, amountPosition(space, 100f))
    }

    @Test
    fun Strength_WholePercentZeroToHundred() {
        assertEquals(43f, strengthAt(0.427f))
        assertEquals(0f, strengthAt(-0.2f))
        assertEquals(100f, strengthAt(1.2f))
        assertEquals(0.5f, strengthPosition(50f))
    }

    private companion object {
        const val SNAP_DP = 32f
    }
}
