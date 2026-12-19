package com.pdcraft.zenezing.domain.festive

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** A pad's Christmas form, by its pitch class: C bauble, D gingerbread man, E star, F tree, G snowflake, A bell, B gift. */
enum class PadForm { Bauble, Gingerbread, Star, Tree, Snowflake, Bell, Gift }

/**
 * Pad outlines as radii: every outline is star-shaped seen from the pad centre, so it is stored once as [RADII] radii at the fixed
 * angles 2π·i / [RADII] (y down), in parts of the pad's half width (x) and half height (y). A morph blends two outlines radius by
 * radius. Each outline is built once from convex parts (polygons, circles) or a superellipse: a ray's radius chains the parts' ray
 * intervals from the centre outward, so a part the centre cannot see drops out. Each form is centred in the pad by its outline's bounding
 * box (owner 2026-12-17, P13). Cold path except [morph].
 */
object PadForms {
    /** Outline samples per form (design: about 72), drawn as short curves through their midpoints (owner 2026-12-17, P18). */
    const val RADII = 72

    /** A Christmas form spans this part of the pad's width and height (owner 2026-12-17); the square fills the pad. */
    const val FORM_SIZE = 0.7f

    // Pitch class → form: the accidentals take the form of the natural below (their pads are a darker shade of it).
    private val FORM_OF_PITCH_CLASS =
        listOf(
            PadForm.Bauble, PadForm.Bauble, PadForm.Gingerbread, PadForm.Gingerbread, PadForm.Star, PadForm.Tree, PadForm.Tree,
            PadForm.Snowflake, PadForm.Snowflake, PadForm.Bell, PadForm.Bell, PadForm.Gift,
        )

    // A ray that starts inside a part may touch the next one within this distance and still chain into it.
    private const val CHAIN_SLACK = 1e-6f

    // An edge this close to parallel with the ray counts as parallel.
    private const val PARALLEL = 1e-9f

    // Centring rounds: each samples the form again around the last bounding box's centre, which moves the samples a little.
    private const val CENTRING_ROUNDS = 3

    // The unit rays.
    private val RAY_X = FloatArray(RADII) { unitRayX(it, RADII) }
    private val RAY_Y = FloatArray(RADII) { unitRayY(it, RADII) }

    private val UNIT_FORMS: Map<PadForm, FloatArray> = PadForm.entries.associateWith { unitRadii(it, RADII) }

    /** [pitchClass]'s form (0 = C … 11 = B). */
    fun formOf(pitchClass: Int): PadForm = FORM_OF_PITCH_CLASS[pitchClass.mod(FORM_OF_PITCH_CLASS.size)]

    /** [form]'s outline at [FORM_SIZE] of the pad: a new array the caller keeps. */
    fun radii(form: PadForm): FloatArray = UNIT_FORMS.getValue(form).let { unit -> FloatArray(RADII) { unit[it] * FORM_SIZE } }

    /** The square filling the pad with corners of [cornerFraction] of its half side: a new array. */
    fun roundedSquare(cornerFraction: Float): FloatArray {
        val c = cornerFraction.coerceIn(0f, 1f)
        val k = 1f - c
        return radiiOf(
            listOf(rect(-1f, -k, 1f, k), rect(-k, -1f, k, 1f), Circle(-k, -k, c), Circle(k, -k, c), Circle(-k, k, c), Circle(k, k, c)),
            RADII,
        )
    }

    /** Writes the outline [t] of the way from [from] to [to] into [out] (it may be either input): radius by radius, so size blends too. */
    fun morph(from: FloatArray, to: FloatArray, t: Float, out: FloatArray) {
        for (i in 0 until RADII) out[i] = from[i] + (to[i] - from[i]) * t
    }

    /** The x part of the unit ray at angle index [i]. */
    fun rayX(i: Int): Float = RAY_X[i]

    /** The y part (down) of the unit ray at angle index [i]. */
    fun rayY(i: Int): Float = RAY_Y[i]

    /** [form]'s unscaled outline at [count] angles 2π·i / count, centred by its own samples. */
    internal fun unitRadii(form: PadForm, count: Int): FloatArray {
        var centred = partsOf(form)
        var radii = radiiOf(centred, count)
        repeat(CENTRING_ROUNDS) { _ ->
            val sampled = radii
            val xs = FloatArray(count) { unitRayX(it, count) * sampled[it] }
            val ys = FloatArray(count) { unitRayY(it, count) * sampled[it] }
            val dx = -(xs.min() + xs.max()) / 2f
            val dy = -(ys.min() + ys.max()) / 2f
            centred = centred.map { part -> part.shifted(dx, dy) }
            radii = radiiOf(centred, count)
        }
        return radii
    }

    private fun unitRayX(i: Int, count: Int): Float = cos(2.0 * PI * i / count).toFloat()

    private fun unitRayY(i: Int, count: Int): Float = sin(2.0 * PI * i / count).toFloat()

    private fun radiiOf(parts: List<Part>, count: Int): FloatArray =
        FloatArray(count) { i ->
            val intervals = parts.mapNotNull { it.interval(unitRayX(i, count), unitRayY(i, count)) }.sortedBy { it.first }
            var r = 0f
            for ((near, far) in intervals) if (near <= r + CHAIN_SLACK && far > r) r = far
            r
        }

    // The forms of the round 2 pictures, in the unit cell [-1, 1]² (y down).
    @Suppress("MagicNumber") // The art's own proportions, in parts of the half side.
    private fun partsOf(form: PadForm): List<Part> =
        when (form) {
            PadForm.Bauble -> listOf(Circle(0f, 0.1f, 0.9f), rect(-0.22f, -1f, 0.22f, -0.7f))
            PadForm.Gingerbread -> {
                val right =
                    listOf(
                        Polygon(floatArrayOf(0.2f, -0.34f, 0.8f, -0.32f, 0.8f, -0.02f, 0.2f, 0.08f)),
                        Circle(0.8f, -0.17f, 0.165f),
                        Polygon(floatArrayOf(0.02f, 0.3f, 0.42f, 0.26f, 0.68f, 0.78f, 0.3f, 0.9f)),
                        Circle(0.5f, 0.81f, 0.18f),
                    )
                val body = listOf(Circle(0f, -0.64f, 0.32f), rect(-0.36f, -0.36f, 0.36f, 0.42f), Circle(0f, 0.1f, 0.44f))
                body + right + right.map { it.mirrored() }
            }
            PadForm.Star -> starParts()
            PadForm.Tree ->
                listOf(
                    Polygon(floatArrayOf(0f, -1f, 0.6f, -0.3f, -0.6f, -0.3f)),
                    Polygon(floatArrayOf(0f, -0.6f, 0.84f, 0.25f, -0.84f, 0.25f)),
                    Polygon(floatArrayOf(0f, -0.2f, 1f, 0.8f, -1f, 0.8f)),
                    rect(-0.24f, 0.76f, 0.24f, 1f),
                )
            PadForm.Snowflake -> {
                val parts = mutableListOf<Part>(Circle(0f, 0f, 0.36f))
                for (k in 0 until 6) {
                    val a = -PI / 2 + k * PI / 3
                    parts += rect(0f, -0.1f, 0.84f, 0.1f).turned(a)
                    parts += Circle((0.84 * cos(a)).toFloat(), (0.84 * sin(a)).toFloat(), 0.15f)
                    parts += rect(0f, -0.075f, 0.52f, 0.075f).turned(a + PI / 6)
                }
                parts
            }
            PadForm.Bell ->
                listOf(
                    Circle(0f, -0.28f, 0.62f),
                    Polygon(floatArrayOf(-0.62f, -0.28f, 0.62f, -0.28f, 0.96f, 0.6f, -0.96f, 0.6f)),
                    rect(-1f, 0.54f, 1f, 0.8f),
                    Circle(0f, 0.86f, 0.14f),
                    Circle(0f, -0.92f, 0.1f),
                )
            PadForm.Gift ->
                listOf(
                    rect(-0.78f, -0.3f, 0.78f, 0.92f),
                    rect(-0.9f, -0.5f, 0.9f, -0.24f),
                    Circle(-0.24f, -0.68f, 0.26f),
                    Circle(0.24f, -0.68f, 0.26f),
                    Circle(0f, -0.56f, 0.12f),
                )
        }

    // A fat five-point star stretched to fill the cell: a pentagon core and five tip triangles.
    @Suppress("MagicNumber") // The star's own proportions.
    private fun starParts(): List<Part> {
        val inner = 0.64
        val sx = 0.98 / cos(PI / 10)
        val sy = 1.96 / (1 + cos(PI / 5))
        val oy = sy - 0.98
        fun x(r: Double, deg: Double) = (r * cos(deg * PI / 180) * sx).toFloat()
        fun y(r: Double, deg: Double) = (r * sin(deg * PI / 180) * sy + oy).toFloat()
        val tips = (0 until 5).map { k -> floatArrayOf(x(1.0, -90.0 + 72 * k), y(1.0, -90.0 + 72 * k)) }
        val ins = (0 until 5).map { k -> floatArrayOf(x(inner, -54.0 + 72 * k), y(inner, -54.0 + 72 * k)) }
        val core = Polygon(FloatArray(10) { ins[it / 2][it % 2] })
        return listOf(core) + (0 until 5).map { k -> Polygon(ins[(k + 4) % 5] + tips[k] + ins[k]) }
    }

    private fun rect(x0: Float, y0: Float, x1: Float, y1: Float) = Polygon(floatArrayOf(x0, y0, x1, y0, x1, y1, x0, y1))

    /** A convex part of an outline: the stretch of the unit ray ([dx], [dy]) inside it as (near, far), or null when it misses. */
    private sealed interface Part {
        fun interval(dx: Float, dy: Float): Pair<Float, Float>?

        fun mirrored(): Part

        fun shifted(dx: Float, dy: Float): Part
    }

    private class Circle(val cx: Float, val cy: Float, val r: Float) : Part {
        override fun interval(dx: Float, dy: Float): Pair<Float, Float>? {
            val b = dx * cx + dy * cy
            val disc = b * b - (cx * cx + cy * cy) + r * r
            if (disc < 0f) return null
            val s = sqrt(disc)
            return if (b + s <= 0f) null else Pair(max(0f, b - s), b + s)
        }

        override fun mirrored(): Part = Circle(-cx, cy, r)

        override fun shifted(dx: Float, dy: Float): Part = Circle(cx + dx, cy + dy, r)
    }

    /** A convex polygon, its corners as x, y pairs. */
    private class Polygon(val xy: FloatArray) : Part {
        override fun interval(dx: Float, dy: Float): Pair<Float, Float>? {
            val count = xy.size / 2
            var gx = 0f
            var gy = 0f
            for (i in 0 until count) {
                gx += xy[2 * i] / count
                gy += xy[2 * i + 1] / count
            }
            var near = 0f
            var far = Float.MAX_VALUE
            for (i in 0 until count) {
                val ax = xy[2 * i]
                val ay = xy[2 * i + 1]
                val bx = xy[2 * ((i + 1) % count)]
                val by = xy[2 * ((i + 1) % count) + 1]
                // The edge's normal, turned away from the centroid.
                var nx = by - ay
                var ny = ax - bx
                if (nx * (gx - ax) + ny * (gy - ay) > 0f) {
                    nx = -nx
                    ny = -ny
                }
                val nd = nx * dx + ny * dy
                val na = nx * ax + ny * ay
                if (abs(nd) < PARALLEL) {
                    if (na < 0f) return null
                    continue
                }
                if (nd > 0f) far = minOf(far, na / nd) else near = max(near, na / nd)
            }
            return if (near <= far) Pair(near, far) else null
        }

        override fun mirrored(): Part = Polygon(FloatArray(xy.size) { if (it % 2 == 0) -xy[it] else xy[it] })

        override fun shifted(dx: Float, dy: Float): Part = Polygon(FloatArray(xy.size) { xy[it] + if (it % 2 == 0) dx else dy })

        fun turned(angle: Double): Polygon {
            val c = cos(angle).toFloat()
            val s = sin(angle).toFloat()
            return Polygon(FloatArray(xy.size) { if (it % 2 == 0) xy[it] * c - xy[it + 1] * s else xy[it - 1] * s + xy[it] * c })
        }
    }
}
