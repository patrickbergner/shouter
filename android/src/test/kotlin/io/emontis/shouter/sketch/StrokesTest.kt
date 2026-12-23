package io.emontis.shouter.sketch

import io.emontis.shouter.Step
import io.emontis.shouter.Stroke
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class StrokesTest {
    @Test
    fun `simplifying keeps the ends and the corners and drops what lies on the way`() {
        // A right angle with points along both legs, one of them slightly off the line
        val points = floatArrayOf(0f, 0f, 1f, 0.01f, 2f, 0f, 3f, 0f, 4f, 0f, 4f, 1f, 4f, 2f, 4f, 3f)
        val kept = Strokes.simplify(points, 0.1f)
        assertArrayEquals(floatArrayOf(0f, 0f, 4f, 0f, 4f, 3f), kept, 0f)
    }

    @Test
    fun `a point that sticks out stays`() {
        val points = floatArrayOf(0f, 0f, 1f, 0f, 2f, 1f, 3f, 0f, 4f, 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 2f, 1f, 4f, 0f), Strokes.simplify(points, 0.5f), 0f)
    }

    @Test
    fun `a line drawn out and back keeps its turn`() {
        val points = floatArrayOf(0f, 0f, 1f, 0f, 2f, 0f, 3f, 0f, 4f, 0f, 3f, 0f, 2f, 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 4f, 0f, 2f, 0f), Strokes.simplify(points, 0.5f), 0f)
    }

    @Test
    fun `one or two points stay as they are`() {
        assertArrayEquals(floatArrayOf(5f, 5f), Strokes.simplify(floatArrayOf(5f, 5f), 1f), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f), Strokes.simplify(floatArrayOf(0f, 0f, 1f, 1f), 1f), 0f)
    }

    @Test
    fun `a stroke is in units of the screen height, on the grid`() {
        val stroke = Strokes.stroke(floatArrayOf(0f, 0f, 500f, 1000f, 1000f, 2000f, 1000f, 0f), Placement(1000f, 0f, 0f))
        assertEquals(Strokes.WIDTH, stroke.width, 0f)
        assertEquals(listOf(0f, 0f, 1f, 2f, 1f, 0f), stroke.points)
        assertEquals(0.3333f, Strokes.quantize(1f / 3f), 0f)
    }

    @Test
    fun `a stroke is relative to where the frame lies on the screen`() {
        assertEquals(listOf(0f, 0f, 1f, -1f), Strokes.stroke(floatArrayOf(100f, 300f, 300f, 100f), Placement(200f, 100f, 300f)).points)
    }

    @Test
    fun `a corner between long lines is rounded a little, a gentle bend halfway to its neighbors`() {
        // A right angle, its legs 100 and 200 long: the curve passes the corner at the distance asked for
        val (a, b) = Strokes.rounding(0f, 0f, 100f, 0f, 100f, 200f, 2f)
        assertEquals(100 * a, 200 * b, 0.001f)
        assertEquals(2f, 100 * a * sqrt(2f) / 4, 0.001f)
        // A circle of 200 px as simplifying leaves it: a point every 14 degrees
        val circle = List(3) { 200 * cos(it * PI.toFloat() / 13) to 200 * sin(it * PI.toFloat() / 13) }
        assertEquals(0.5f to 0.5f, Strokes.rounding(circle[0].first, circle[0].second, circle[1].first, circle[1].second, circle[2].first, circle[2].second, 2f))
        // Straight on, and a point on top of the next one
        assertEquals(0.5f to 0.5f, Strokes.rounding(0f, 0f, 1f, 0f, 2f, 0f, 2f))
        assertEquals(0f to 0f, Strokes.rounding(1f, 1f, 1f, 1f, 2f, 0f, 2f))
    }

    @Test
    fun `a sketch keeps its frame until a line leaves it, then the screen it was drawn on becomes the frame`() {
        // A landscape frame in the middle of a portrait screen, 1000 × 2000 px: 1000 × 500 px large, 750 px from the top
        val inside = Step.Sketch(2f, listOf(Stroke(0.01f, listOf(0f, -0.0001f, 2.0001f, 1f))))
        assertSame(inside, Strokes.framed(inside, 1000f, 2000f))
        val beyond = Step.Sketch(2f, listOf(Stroke(0.01f, listOf(0f, 0f, 2f, 2f))))
        val framed = Strokes.framed(beyond, 1000f, 2000f)
        assertEquals(0.5f, framed.aspect, 0f)
        assertEquals(listOf(Stroke(0.0025f, listOf(0f, 0.375f, 0.5f, 0.875f))), framed.strokes)
    }

    @Test
    fun `a frame fits a wider screen by height and a narrower one by width, centered`() {
        val wider = Strokes.fit(2f, 3000f, 1000f)
        assertEquals(Placement(1000f, 500f, 0f), wider)
        val narrower = Strokes.fit(2f, 1000f, 1000f)
        assertEquals(Placement(500f, 0f, 250f), narrower)
    }
}
