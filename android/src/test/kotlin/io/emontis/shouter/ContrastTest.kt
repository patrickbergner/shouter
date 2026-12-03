package io.emontis.shouter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    @Test
    fun `black on white is 21 to 1`() {
        assertEquals(21.0, Contrast.ratio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
    }

    @Test
    fun `a color against itself is 1 to 1`() {
        assertEquals(1.0, Contrast.ratio(0xFF2962FF.toInt(), 0xFF2962FF.toInt()), 0.0001)
    }

    @Test
    fun `yellow on white is too low, yellow on black is fine`() {
        assertTrue(Contrast.ratio(0xFFFFD600.toInt(), 0xFFFFFFFF.toInt()) < Contrast.MINIMUM)
        assertTrue(Contrast.ratio(0xFFFFD600.toInt(), 0xFF000000.toInt()) > Contrast.MINIMUM)
    }
}
