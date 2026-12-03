package io.emontis.shouter.sketch

import io.emontis.shouter.Stroke
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** Where a sketch's frame lands on a screen: scaled by [scale], its top left corner at ([left], [top]) */
data class Placement(val scale: Float, val left: Float, val top: Float)

/** The geometry of sketches, apart from drawing them: what a stroke keeps of a finger's path, and how a sketch fits a screen */
object Strokes {
    /** A stroke's width as a share of the frame's height */
    const val WIDTH = 0.012f

    /** A point this close to the line between its neighbours, as a share of the height, adds nothing */
    private const val TOLERANCE = 0.0015f

    /** Coordinates are kept to this many steps per frame height: four decimals, short in JSON */
    private const val GRID = 10_000f

    /**
     * A finger's path, x and y pairs in px on a screen [height] px high, as a stroke in a frame of
     * height 1: simplified so that only the points that shape it remain, and rounded to the grid.
     */
    fun stroke(points: FloatArray, height: Float): Stroke {
        val unit = FloatArray(points.size) { points[it] / height }
        val kept = simplify(unit, TOLERANCE)
        return Stroke(WIDTH, List(kept.size) { quantize(kept[it]) })
    }

    /**
     * Ramer–Douglas–Peucker: of a polyline's points, as x and y pairs, those farther than [tolerance]
     * from the line between the points kept on either side; the ends always stay.
     */
    fun simplify(points: FloatArray, tolerance: Float): FloatArray {
        val count = points.size / 2
        if (count <= 2) return points.copyOf(count * 2)
        val keep = BooleanArray(count)
        keep[0] = true
        keep[count - 1] = true
        val ranges = ArrayDeque<IntArray>()
        ranges.addLast(intArrayOf(0, count - 1))
        while (ranges.isNotEmpty()) {
            val (first, last) = ranges.removeLast()
            var farthest = -1
            var farthestDistance = tolerance
            for (i in first + 1 until last) {
                val d = distance(points, i, first, last)
                if (d > farthestDistance) {
                    farthest = i
                    farthestDistance = d
                }
            }
            if (farthest >= 0) {
                keep[farthest] = true
                ranges.addLast(intArrayOf(first, farthest))
                ranges.addLast(intArrayOf(farthest, last))
            }
        }
        val out = FloatArray(keep.count { it } * 2)
        var o = 0
        for (i in 0 until count) {
            if (keep[i]) {
                out[o++] = points[2 * i]
                out[o++] = points[2 * i + 1]
            }
        }
        return out
    }

    /** The distance of point [i] from the line through points [a] and [b], or from [a] when the two coincide */
    private fun distance(p: FloatArray, i: Int, a: Int, b: Int): Float {
        val x = p[2 * i]; val y = p[2 * i + 1]
        val ax = p[2 * a]; val ay = p[2 * a + 1]
        val bx = p[2 * b]; val by = p[2 * b + 1]
        val dx = bx - ax; val dy = by - ay
        val length = hypot(dx, dy)
        if (length == 0f) return hypot(x - ax, y - ay)
        return abs(dx * (ay - y) - (ax - x) * dy) / length
    }

    fun quantize(value: Float): Float = (value * GRID).roundToInt() / GRID

    /** How a frame [aspect] wide and 1 high fits a [width] × [height] px area whole, as big as it can, centered */
    fun fit(aspect: Float, width: Float, height: Float): Placement {
        val scale = min(width / aspect, height)
        return Placement(scale, (width - aspect * scale) / 2f, (height - scale) / 2f)
    }
}
