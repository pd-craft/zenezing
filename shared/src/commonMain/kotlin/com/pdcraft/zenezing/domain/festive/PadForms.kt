package com.pdcraft.zenezing.domain.festive

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** A pad's Christmas form, one per pitch class in this order from C to B (owner 2026-12-20). */
enum class PadForm { Snowman, Bow, Gingerbread, Candle, Star, Tree, Pinecone, Snowflake, Reindeer, Bell, Heart, House }

/**
 * Pad outlines as radii: every outline is star-shaped seen from the pad centre, so it is stored once as [RADII] radii at the fixed
 * angles 2π·i / [RADII] (y down), in parts of the pad's half width (x) and half height (y). A morph blends two outlines radius by
 * radius. Each form's outline is cast once from its art's path ([padFormArt]), which every ray from the centre crosses once; the square
 * is built from convex parts (polygons, circles): a ray's radius chains the parts' ray intervals from the centre outward. Each form is
 * centred in the pad by its outline's bounding box (owner 2026-12-17, P13). Cold path except [morph].
 */
object PadForms {
    /** Outline samples per form (design: about 72), drawn as short curves through their midpoints (owner 2026-12-17, P18). */
    const val RADII = 72

    /** A Christmas form spans this part of the pad's width and height (owner 2026-12-17); the square fills the pad. */
    const val FORM_SIZE = 0.7f

    // A ray that starts inside a part may touch the next one within this distance and still chain into it.
    private const val CHAIN_SLACK = 1e-6f

    // An edge this close to parallel with the ray counts as parallel.
    private const val PARALLEL = 1e-9f

    // Centring rounds: each samples the form again around the last bounding box's centre, which moves the samples a little.
    private const val CENTRING_ROUNDS = 3

    // The art's viewBox is 0..100 on both axes: its centre and half side map to the unit cell's.
    private const val VIEW_HALF = 50f

    // Lines per cubic curve of the art when it is flattened.
    private const val CURVE_STEPS = 16

    // A path command letter or a number.
    private val PATH_TOKEN = Regex("""[A-Za-z]|[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?""")

    // The unit rays.
    private val RAY_X = FloatArray(RADII) { unitRayX(it, RADII) }
    private val RAY_Y = FloatArray(RADII) { unitRayY(it, RADII) }

    private val UNIT_FORMS: Map<PadForm, FloatArray> = PadForm.entries.associateWith { unitRadii(it, RADII) }

    /** [pitchClass]'s form (0 = C … 11 = B). */
    fun formOf(pitchClass: Int): PadForm = PadForm.entries[pitchClass.mod(PadForm.entries.size)]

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

    /** [form]'s outline at [count] angles 2π·i / count, centred by its own samples, its larger side filling the unit cell. */
    internal fun unitRadii(form: PadForm, count: Int): FloatArray {
        val polygon = polygonOf(padFormArt(form).path)
        var cx = 0f
        var cy = 0f
        var radii = castRadii(polygon, cx, cy, count)
        repeat(CENTRING_ROUNDS) { _ ->
            val sampled = radii
            val xs = FloatArray(count) { unitRayX(it, count) * sampled[it] }
            val ys = FloatArray(count) { unitRayY(it, count) * sampled[it] }
            cx += (xs.min() + xs.max()) / 2f
            cy += (ys.min() + ys.max()) / 2f
            radii = castRadii(polygon, cx, cy, count)
        }
        val half = (0 until count).maxOf { max(abs(unitRayX(it, count) * radii[it]), abs(unitRayY(it, count) * radii[it])) }
        return FloatArray(count) { radii[it] / half }
    }

    private fun unitRayX(i: Int, count: Int): Float = cos(2.0 * PI * i / count).toFloat()

    private fun unitRayY(i: Int, count: Int): Float = sin(2.0 * PI * i / count).toFloat()

    private fun radiiOf(parts: List<Part>, count: Int): FloatArray =
        FloatArray(count) { i ->
            val intervals = parts.map { it.interval(unitRayX(i, count), unitRayY(i, count)) }
                .filterIsInstance<RayHit.Inside>().sortedBy { it.near }
            var r = 0f
            for ((near, far) in intervals) if (near <= r + CHAIN_SLACK && far > r) r = far
            r
        }

    // The art's path as a closed polygon (x, y pairs) in the unit cell [-1, 1]² (y down), each cubic flattened to CURVE_STEPS lines.
    private fun polygonOf(path: String): FloatArray {
        val tokens = PATH_TOKEN.findAll(path).map { it.value }.toList()
        val xy = ArrayList<Float>()
        var next = 0
        fun coordinate(): Float = (tokens[next++].toFloat() - VIEW_HALF) / VIEW_HALF
        while (next < tokens.size) {
            when (val command = tokens[next++]) {
                "M", "L" -> {
                    xy += coordinate()
                    xy += coordinate()
                }
                "C" -> {
                    val x0 = xy[xy.size - 2]
                    val y0 = xy[xy.size - 1]
                    val x1 = coordinate()
                    val y1 = coordinate()
                    val x2 = coordinate()
                    val y2 = coordinate()
                    val x3 = coordinate()
                    val y3 = coordinate()
                    for (step in 1..CURVE_STEPS) {
                        val t = step.toFloat() / CURVE_STEPS
                        xy += cubic(x0, x1, x2, x3, t)
                        xy += cubic(y0, y1, y2, y3, t)
                    }
                }
                "Z" -> Unit
                else -> error("unsupported path command $command")
            }
        }
        return xy.toFloatArray()
    }

    @Suppress("MagicNumber") // The cubic Bernstein weights.
    private fun cubic(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val u = 1f - t
        return u * u * u * p0 + 3f * u * u * t * p1 + 3f * u * t * t * p2 + t * t * t * p3
    }

    // Each unit ray's distance from (cx, cy) to the closed [polygon]; a ray must cross it exactly once (the art is star-shaped).
    private fun castRadii(polygon: FloatArray, cx: Float, cy: Float, count: Int): FloatArray =
        FloatArray(count) { i ->
            val dx = cos(2.0 * PI * i / count)
            val dy = sin(2.0 * PI * i / count)
            val corners = polygon.size / 2
            var hits = 0
            var r = 0.0
            for (k in 0 until corners) {
                val ax = (polygon[2 * k] - cx).toDouble()
                val ay = (polygon[2 * k + 1] - cy).toDouble()
                val ex = polygon[2 * ((k + 1) % corners)] - cx - ax
                val ey = polygon[2 * ((k + 1) % corners) + 1] - cy - ay
                val denominator = dx * ey - dy * ex
                if (abs(denominator) < PARALLEL) continue
                // Along the ray (t) and along the edge (u), the edge's end belonging to the next edge.
                val t = (ax * ey - ay * ex) / denominator
                val u = (ax * dy - ay * dx) / denominator
                if (t > 0.0 && u >= 0.0 && u < 1.0) {
                    hits++
                    r = t
                }
            }
            check(hits == 1) { "ray $i of $count crosses the outline $hits times" }
            r.toFloat()
        }

    private fun rect(x0: Float, y0: Float, x1: Float, y1: Float) = Polygon(floatArrayOf(x0, y0, x1, y0, x1, y1, x0, y1))

    /** A ray's hit on a convex part: the stretch inside it, or a miss. */
    private sealed interface RayHit {
        data object Miss : RayHit

        data class Inside(val near: Float, val far: Float) : RayHit
    }

    /** A convex part of an outline: the stretch of the unit ray ([dx], [dy]) inside it as [RayHit.Inside], or [RayHit.Miss]. */
    private sealed interface Part {
        fun interval(dx: Float, dy: Float): RayHit
    }

    private class Circle(val cx: Float, val cy: Float, val r: Float) : Part {
        override fun interval(dx: Float, dy: Float): RayHit {
            val b = dx * cx + dy * cy
            val disc = b * b - (cx * cx + cy * cy) + r * r
            if (disc < 0f) return RayHit.Miss
            val s = sqrt(disc)
            return if (b + s <= 0f) RayHit.Miss else RayHit.Inside(max(0f, b - s), b + s)
        }
    }

    /** A convex polygon, its corners as x, y pairs. */
    private class Polygon(val xy: FloatArray) : Part {
        override fun interval(dx: Float, dy: Float): RayHit {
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
                    if (na < 0f) return RayHit.Miss
                    continue
                }
                if (nd > 0f) far = minOf(far, na / nd) else near = max(near, na / nd)
            }
            return if (near <= far) RayHit.Inside(near, far) else RayHit.Miss
        }
    }
}
