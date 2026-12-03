package io.emontis.shouter.sketch

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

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
    fun `one or two points stay as they are`() {
        assertArrayEquals(floatArrayOf(5f, 5f), Strokes.simplify(floatArrayOf(5f, 5f), 1f), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f), Strokes.simplify(floatArrayOf(0f, 0f, 1f, 1f), 1f), 0f)
    }

    @Test
    fun `a stroke is in units of the screen height, on the grid`() {
        val stroke = Strokes.stroke(floatArrayOf(0f, 0f, 500f, 1000f, 1000f, 2000f, 1000f, 0f), 1000f)
        assertEquals(Strokes.WIDTH, stroke.width, 0f)
        assertEquals(listOf(0f, 0f, 1f, 2f, 1f, 0f), stroke.points)
        assertEquals(0.3333f, Strokes.quantize(1f / 3f), 0f)
    }

    @Test
    fun `a frame fits a wider screen by height and a narrower one by width, centered`() {
        val wider = Strokes.fit(2f, 3000f, 1000f)
        assertEquals(Placement(1000f, 500f, 0f), wider)
        val narrower = Strokes.fit(2f, 1000f, 1000f)
        assertEquals(Placement(500f, 0f, 250f), narrower)
    }
}
