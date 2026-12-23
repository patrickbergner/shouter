package io.emontis.shouter.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelFitTest {
    /** Every character 10 px wide */
    private fun measure(text: String) = text.length * 10f

    private fun fit(vararg labels: String, room: Float, equal: Boolean = false) =
        LabelFit.of(labels.map(::measure), labels.map { LabelFit.wrapped(it, ::measure) }, room, equal)

    @Test
    fun `labels are equally wide only while each fits`() {
        assertEquals(LabelFit(listOf(100f, 100f), 1f), fit("Text", "Sequence", room = 200f, equal = true))
        assertEquals(LabelFit(listOf(51f, 111f), 1f), fit("Solid", "Transparent", room = 200f, equal = true))
    }

    @Test
    fun `a label of several words gives way before a single word does`() {
        val fit = fit("Same as app", "Deutsch", "English", room = 230f)
        assertEquals(1f, fit.scale, 0f)
        assertTrue("$fit", fit.widths[1] >= 70f && fit.widths[2] >= 70f && fit.widths[0] >= 70f)
        assertEquals(230f, fit.widths.sum(), 0.01f)
    }

    @Test
    fun `when nothing gives way anymore all labels shrink alike`() {
        val fit = fit("Deutsch", "English", room = 71f)
        assertEquals(LabelFit(listOf(35.5f, 35.5f), 0.5f), fit)
    }

    @Test
    fun `wrapping takes the best of several spaces`() {
        assertEquals(60f, LabelFit.wrapped("Same as app", ::measure), 0f)
        assertEquals(70f, LabelFit.wrapped("English", ::measure), 0f)
    }
}
