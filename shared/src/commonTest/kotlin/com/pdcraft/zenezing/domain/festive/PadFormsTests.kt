package com.pdcraft.zenezing.domain.festive

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("FunctionName")
class PadFormsTests {
    private val outlines: Map<String, FloatArray> =
        PadForm.entries.associate { it.name to PadForms.radii(it) } +
            mapOf("square" to PadForms.roundedSquare(SQUARE_CORNER))

    @Test
    fun EveryOutline_HasOneRadiusPerAngle_AllInsideTheCell() {
        for ((name, radii) in outlines) {
            assertEquals(PadForms.RADII, radii.size, name)
            for (i in 0 until PadForms.RADII) {
                assertTrue(radii[i] > 0f, "$name radius $i is ${radii[i]}")
                assertTrue(abs(PadForms.rayX(i) * radii[i]) <= 1f + EDGE, "$name x at $i: ${PadForms.rayX(i) * radii[i]}")
                assertTrue(abs(PadForms.rayY(i) * radii[i]) <= 1f + EDGE, "$name y at $i: ${PadForms.rayY(i) * radii[i]}")
            }
        }
    }

    // Each form spans about FORM_SIZE of the pad's width and height (owner: about 70 %); the square fills the pad.
    @Test
    fun TheForms_SpanAboutSeventyPercent_TheSquareFillsThePad() {
        for (form in PadForm.entries) {
            val radii = PadForms.radii(form)
            val width = extent(radii, PadForms::rayX)
            val height = extent(radii, PadForms::rayY)
            assertTrue(maxOf(width, height) <= PadForms.FORM_SIZE + SPAN_TOLERANCE, "$form $width × $height")
            assertEquals(PadForms.FORM_SIZE, maxOf(width, height), SPAN_TOLERANCE, "$form $width × $height")
            assertTrue(minOf(width, height) >= MIN_SPAN, "$form $width × $height")
        }
        assertEquals(0.7f, PadForms.FORM_SIZE)
        assertEquals(1f, extent(outlines.getValue("square"), PadForms::rayX), EDGE, "square width")
        assertEquals(1f, extent(outlines.getValue("square"), PadForms::rayY), EDGE, "square height")
    }

    // Each form sits in the middle of its pad: its bounding box's centre is the pad's centre (owner 2026-12-17, P13: they sat high).
    @Test
    fun EachForm_IsCentredInThePad_ByItsBoundingBox() {
        for (form in PadForm.entries) {
            val radii = PadForms.radii(form)
            val xs = (0 until PadForms.RADII).map { PadForms.rayX(it) * radii[it] }
            val ys = (0 until PadForms.RADII).map { PadForms.rayY(it) * radii[it] }
            assertEquals(0f, (xs.min() + xs.max()) / 2f, CENTRE_TOLERANCE, "$form x")
            assertEquals(0f, (ys.min() + ys.max()) / 2f, CENTRE_TOLERANCE, "$form y")
        }
    }

    @Test
    fun TheRoundedSquare_ReachesTheEdgesAndCutsItsCorners() {
        val square = PadForms.roundedSquare(SQUARE_CORNER)
        assertEquals(1f, square[0], EDGE)
        assertEquals(1f, square[PadForms.RADII / 4], EDGE)
        // The diagonal: the corner circle's centre (1 − c)·√2 plus its radius c.
        val k = 1f - SQUARE_CORNER
        assertEquals(k * SQRT2 + SQUARE_CORNER, square[PadForms.RADII / 8], EDGE)
    }

    @Test
    fun Morph_AtZeroAndOne_GivesTheShapes_InBetweenBlendsEachRadius() {
        val from = PadForms.roundedSquare(SQUARE_CORNER)
        val to = PadForms.radii(PadForm.Star)
        val out = FloatArray(PadForms.RADII)
        PadForms.morph(from, to, 0f, out)
        assertContentEquals(from, out)
        PadForms.morph(from, to, 1f, out)
        assertNear(to, out)
        PadForms.morph(from, to, 0.25f, out)
        for (i in 0 until PadForms.RADII) assertEquals(from[i] + (to[i] - from[i]) * 0.25f, out[i], 1e-6f)
        // In place: the output may be an input.
        val inPlace = from.copyOf()
        PadForms.morph(inPlace, to, 1f, inPlace)
        assertNear(to, inPlace)
    }

    @Test
    fun FormsByPitchClass_OnePerPitchClass_AsTheOwnerPicked() {
        val expected =
            listOf(
                PadForm.Snowman, PadForm.Bow, PadForm.Gingerbread, PadForm.Candle, PadForm.Star, PadForm.Tree, PadForm.Pinecone,
                PadForm.Snowflake, PadForm.Reindeer, PadForm.Bell, PadForm.Heart, PadForm.House,
            )
        assertEquals(expected, (0 until 12).map(PadForms::formOf))
        assertEquals(PadForm.Snowman, PadForms.formOf(12))
        assertEquals(PadForm.House, PadForms.formOf(-1))
    }

    // The art is star-shaped: casting at a tenth of a degree finds one crossing per ray (castRadii checks it).
    @Test
    fun EveryForm_EveryFineRay_CrossesItsOutlineOnce() {
        for (form in PadForm.entries) assertEquals(FINE_RAYS, PadForms.unitRadii(form, FINE_RAYS).size, "$form")
    }

    // No form is a copy of another.
    @Test
    fun TheForms_AreDistinct() {
        val forms = PadForm.entries.map { PadForms.radii(it).toList() }
        assertEquals(forms.size, forms.toSet().size)
    }

    private fun assertNear(expected: FloatArray, actual: FloatArray) {
        for (i in expected.indices) assertEquals(expected[i], actual[i], 1e-6f, "radius $i")
    }

    private fun extent(radii: FloatArray, ray: (Int) -> Float): Float = (0 until PadForms.RADII).maxOf { abs(ray(it) * radii[it]) }

    private companion object {
        const val SQUARE_CORNER = 0.2f
        const val EDGE = 1e-4f
        // The samples miss a form's extreme point by up to a few per cent of the half side.
        const val SPAN_TOLERANCE = 0.06f
        const val SQRT2 = 1.4142135f
        const val FINE_RAYS = 3600
        // The narrowest form side: the candle's width, about 0.39 of the pad.
        const val MIN_SPAN = 0.35f
        // In parts of the pad's half side: 0.005 is a quarter of a per cent of the pad.
        const val CENTRE_TOLERANCE = 0.005f
    }
}
