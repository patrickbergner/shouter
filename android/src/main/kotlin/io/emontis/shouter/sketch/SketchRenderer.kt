package io.emontis.shouter.sketch

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import io.emontis.shouter.Step
import io.emontis.shouter.Stroke

/** Draws sketches, the same way everywhere: the full screen, the editor, the list, the exports */
object SketchRenderer {
    /** The paint of a stroke [widthPx] wide: round ends and joins, as a pen leaves them */
    fun paint(color: Int, widthPx: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = widthPx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /**
     * A stroke's center line in px, [points] being x and y pairs placed by [placement]: a curve
     * through the midpoints between the points, so the path bends where the finger did instead of
     * breaking there. A single point is a dot.
     */
    fun path(points: List<Float>, placement: Placement): Path {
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
        for (i in 1 until count - 1) {
            path.quadTo(x(i), y(i), (x(i) + x(i + 1)) / 2f, (y(i) + y(i + 1)) / 2f)
        }
        path.lineTo(x(count - 1), y(count - 1))
        return path
    }

    fun draw(canvas: Canvas, strokes: List<Stroke>, placement: Placement, color: Int) {
        for (stroke in strokes) {
            canvas.drawPath(path(stroke.points, placement), paint(color, stroke.width * placement.scale))
        }
    }

    /** [sketch] fitted into [width] × [height] px, centered, in [color] */
    fun draw(canvas: Canvas, sketch: Step.Sketch, width: Float, height: Float, color: Int) =
        draw(canvas, sketch.strokes, Strokes.fit(sketch.aspect, width, height), color)
}
