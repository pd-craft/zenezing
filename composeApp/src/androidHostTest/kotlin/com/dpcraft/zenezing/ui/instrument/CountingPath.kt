package com.dpcraft.zenezing.ui.instrument

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathOperation

/** A path that keeps nothing and counts its segments: the host has no platform path. */
@Suppress("TooManyFunctions") // Every member of the Path interface, each a no-op.
internal class CountingPath : Path {
    var segments = 0

    override var fillType: PathFillType = PathFillType.NonZero
    override val isConvex: Boolean get() = false
    override val isEmpty: Boolean get() = segments == 0

    override fun moveTo(x: Float, y: Float) {
        segments++
    }

    override fun relativeMoveTo(dx: Float, dy: Float) = Unit

    override fun lineTo(x: Float, y: Float) {
        segments++
    }

    override fun relativeLineTo(dx: Float, dy: Float) = Unit

    @Deprecated("quadraticTo replaces it", replaceWith = ReplaceWith("quadraticTo(x1, y1, x2, y2)"))
    override fun quadraticBezierTo(x1: Float, y1: Float, x2: Float, y2: Float) {
        segments++
    }

    override fun quadraticTo(x1: Float, y1: Float, x2: Float, y2: Float) {
        segments++
    }

    @Deprecated("relativeQuadraticTo replaces it", replaceWith = ReplaceWith("relativeQuadraticTo(dx1, dy1, dx2, dy2)"))
    override fun relativeQuadraticBezierTo(dx1: Float, dy1: Float, dx2: Float, dy2: Float) = Unit

    override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) = Unit

    override fun relativeCubicTo(dx1: Float, dy1: Float, dx2: Float, dy2: Float, dx3: Float, dy3: Float) = Unit

    override fun arcTo(rect: Rect, startAngleDegrees: Float, sweepAngleDegrees: Float, forceMoveTo: Boolean) = Unit

    @Deprecated("The overload with a direction replaces it", level = DeprecationLevel.HIDDEN)
    override fun addRect(rect: Rect) = Unit

    @Deprecated("The overload with a direction replaces it", level = DeprecationLevel.HIDDEN)
    override fun addOval(oval: Rect) = Unit

    @Deprecated("The overload with a direction replaces it", level = DeprecationLevel.HIDDEN)
    override fun addRoundRect(roundRect: RoundRect) = Unit

    override fun addRect(rect: Rect, direction: Path.Direction) = Unit

    override fun addOval(oval: Rect, direction: Path.Direction) = Unit

    override fun addRoundRect(roundRect: RoundRect, direction: Path.Direction) = Unit

    override fun addArcRad(oval: Rect, startAngleRadians: Float, sweepAngleRadians: Float) = Unit

    override fun addArc(oval: Rect, startAngleDegrees: Float, sweepAngleDegrees: Float) = Unit

    override fun addPath(path: Path, offset: Offset) = Unit

    override fun close() = Unit

    override fun reset() {
        segments = 0
    }

    override fun rewind() {
        segments = 0
    }

    override fun translate(offset: Offset) = Unit

    override fun getBounds(): Rect = Rect.Zero

    override fun op(path1: Path, path2: Path, operation: PathOperation): Boolean = false
}
