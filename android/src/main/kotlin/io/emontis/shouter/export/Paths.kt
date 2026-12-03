package io.emontis.shouter.export

import android.graphics.Path
import android.graphics.PathIterator

/** A platform [Path] as SVG path data, segment for segment, so curves stay curves */
object Paths {
    /** A conic, which SVG has not, becomes this many straight pieces; fonts hardly ever contain one */
    private const val CONIC_PIECES = 8

    fun data(path: Path): String {
        val d = StringBuilder()
        val iterator = path.pathIterator
        while (iterator.hasNext()) {
            val segment = iterator.next()
            val p = segment.points
            when (segment.verb) {
                PathIterator.VERB_MOVE -> d.append('M').point(p, 0)
                PathIterator.VERB_LINE -> d.append('L').point(p, 2)
                PathIterator.VERB_QUAD -> d.append('Q').point(p, 2).point(p, 4)
                PathIterator.VERB_CUBIC -> d.append('C').point(p, 2).point(p, 4).point(p, 6)
                PathIterator.VERB_CONIC -> conic(d, p, segment.conicWeight)
                PathIterator.VERB_CLOSE -> d.append('Z')
                PathIterator.VERB_DONE -> break
            }
        }
        return d.toString()
    }

    private fun StringBuilder.point(p: FloatArray, at: Int): StringBuilder =
        append(Svg.number(p[at])).append(' ').append(Svg.number(p[at + 1])).append(' ')

    /** The rational quadratic through p0, p1, p2 with weight [w], evaluated at even steps of t */
    private fun conic(d: StringBuilder, p: FloatArray, w: Float) {
        for (i in 1..CONIC_PIECES) {
            val t = i.toFloat() / CONIC_PIECES
            val a = (1 - t) * (1 - t)
            val b = 2 * w * t * (1 - t)
            val c = t * t
            val denominator = a + b + c
            val x = (a * p[0] + b * p[2] + c * p[4]) / denominator
            val y = (a * p[1] + b * p[3] + c * p[5]) / denominator
            d.append('L').append(Svg.number(x)).append(' ').append(Svg.number(y)).append(' ')
        }
    }
}
