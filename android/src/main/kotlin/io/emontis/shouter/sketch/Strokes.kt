package io.emontis.shouter.sketch

import io.emontis.shouter.Step
import io.emontis.shouter.Stroke
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Where a sketch's frame lands on a screen: scaled by [scale], its top left corner at ([left], [top]) */
data class Placement(val scale: Float, val left: Float, val top: Float)

/** The geometry of sketches, apart from drawing them: what a stroke keeps of a finger's path, and how a sketch fits a screen */
object Strokes {
    /** A stroke's width as a share of the frame's height */
    const val WIDTH = 0.012f

    /** A point this close to the line between its neighbors, as a share of the height, adds nothing */
    private const val TOLERANCE = 0.0015f

    /** Coordinates are kept to this many steps per frame height: four decimals, short in JSON */
    private const val GRID = 10_000f

    /**
     * A finger's path, x and y pairs in px on a screen, as a stroke in the frame of height 1 that lies
     * there at [frame]: simplified so that only the points that shape it remain, and rounded to the grid.
     */
    fun stroke(points: FloatArray, frame: Placement): Stroke {
        val unit = FloatArray(points.size) { (points[it] - (if (it % 2 == 0) frame.left else frame.top)) / frame.scale }
        val kept = simplify(unit, TOLERANCE)
        return Stroke(WIDTH, List(kept.size) { quantize(kept[it]) })
    }

    /**
     * Where the rounding of a bend at point p begins on its lines to the points a and b, as shares of their lengths. It is
     * halfway at most, as in a curve, whose points are close and bend little; at a corner between long lines it is so
     * close to p that the rounding cuts off no more than [cut] of it.
     */
    fun rounding(ax: Float, ay: Float, px: Float, py: Float, bx: Float, by: Float, cut: Float): Pair<Float, Float> {
        val a = length(ax - px, ay - py)
        val b = length(bx - px, by - py)
        if (a == 0f || b == 0f) return 0f to 0f
        // From 0, straight on, to 2, back the same way. A quadratic curve that begins and ends at distance d from p passes p at d * bend / 4.
        val bend = length((ax - px) / a + (bx - px) / b, (ay - py) / a + (by - py) / b)
        val reach = 4 * cut / bend
        return min(0.5f, reach / a) to min(0.5f, reach / b)
    }

    /**
     * Ramer–Douglas–Peucker: of a polyline's points, as x and y pairs, those farther than [tolerance]
     * from the straight way between the points kept on either side; the ends always stay.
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

    /**
     * The distance of point [i] from the straight way between points [a] and [b]. A point beyond one of them is as far away
     * as it is from that one, so a line drawn out and back keeps the point where it turns.
     */
    private fun distance(p: FloatArray, i: Int, a: Int, b: Int): Float {
        val x = p[2 * i]; val y = p[2 * i + 1]
        val ax = p[2 * a]; val ay = p[2 * a + 1]
        val dx = p[2 * b] - ax; val dy = p[2 * b + 1] - ay
        val square = dx * dx + dy * dy
        val along = if (square == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / square).coerceIn(0f, 1f)
        return length(x - (ax + along * dx), y - (ay + along * dy))
    }

    /** What hypot() returns, but fast: it is asked for every point of every stroke in every frame while drawing */
    private fun length(x: Float, y: Float): Float = sqrt(x * x + y * y)

    fun quantize(value: Float): Float = (value * GRID).roundToInt() / GRID

    /** How a frame [aspect] wide and 1 high fits a [width] × [height] px area whole, as big as it can, centered */
    fun fit(aspect: Float, width: Float, height: Float): Placement {
        val scale = min(width / aspect, height)
        return Placement(scale, (width - aspect * scale) / 2f, (height - scale) / 2f)
    }

    /**
     * [sketch] in a frame that holds all of it. Lines go beyond their frame when they were drawn on a screen of another
     * shape, [width] × [height] px large, that shows the frame in its middle: that screen becomes the frame then.
     */
    fun framed(sketch: Step.Sketch, width: Float, height: Float): Step.Sketch {
        // A line along the very edge is inside, wherever rounding puts it
        val edge = WIDTH / 2
        val inside = sketch.strokes.all { stroke ->
            stroke.points.indices.all { stroke.points[it] in -edge..(if (it % 2 == 0) sketch.aspect else 1f) + edge }
        }
        if (inside) return sketch
        val old = fit(sketch.aspect, width, height)
        return Step.Sketch(width / height, sketch.strokes.map { stroke ->
            Stroke(stroke.width * old.scale / height, stroke.points.mapIndexed { i, v ->
                quantize(((if (i % 2 == 0) old.left else old.top) + v * old.scale) / height)
            })
        })
    }
}
