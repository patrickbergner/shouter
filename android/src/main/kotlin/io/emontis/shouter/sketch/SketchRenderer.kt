package io.emontis.shouter.sketch

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import io.emontis.shouter.Step
import io.emontis.shouter.Stroke

/** Draws sketches, the same way everywhere: the full screen, the editor, the list, the exports */
object SketchRenderer {
    /** How much of a corner its rounding cuts off, as a share of the pen's width: little enough for it to stay a corner */
    private const val CUT = 0.2f

    /** The paint of a stroke [widthPx] wide: round ends and joins, as a pen leaves them */
    fun paint(color: Int, widthPx: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = widthPx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /**
     * The center line in px of a stroke [widthPx] wide, [points] being x and y pairs placed by
     * [placement]: straight from point to point, but rounded where it bends, so that a curve is one
     * and a corner stays one, as the finger drew them. A single point is a dot.
     */
    fun path(points: List<Float>, placement: Placement, widthPx: Float): Path {
        val path = Path()
        val count = points.size / 2
        if (count == 0) return path
        fun x(i: Int) = placement.left + points[2 * i] * placement.scale
        fun y(i: Int) = placement.top + points[2 * i + 1] * placement.scale
        path.moveTo(x(0), y(0))
        if (count == 1) {
            path.lineTo(x(0), y(0))
            return path
        }
        // The share of the line from the point before that its own rounding has covered already
        var covered = 0f
        for (i in 1 until count - 1) {
            val (before, after) = Strokes.rounding(x(i - 1), y(i - 1), x(i), y(i), x(i + 1), y(i + 1), CUT * widthPx)
            if (covered + before < 1f) path.lineTo(x(i) + (x(i - 1) - x(i)) * before, y(i) + (y(i - 1) - y(i)) * before)
            path.quadTo(x(i), y(i), x(i) + (x(i + 1) - x(i)) * after, y(i) + (y(i + 1) - y(i)) * after)
            covered = after
        }
        path.lineTo(x(count - 1), y(count - 1))
        return path
    }

    fun draw(canvas: Canvas, strokes: List<Stroke>, placement: Placement, color: Int) {
        for (stroke in strokes) {
            val width = stroke.width * placement.scale
            canvas.drawPath(path(stroke.points, placement, width), paint(color, width))
        }
    }

    /** [sketch] fitted into [width] × [height] px, centered, in [color] */
    fun draw(canvas: Canvas, sketch: Step.Sketch, width: Float, height: Float, color: Int) =
        draw(canvas, sketch.strokes, Strokes.fit(sketch.aspect, width, height), color)
}
