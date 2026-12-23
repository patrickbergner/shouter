package io.emontis.shouter.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SvgTest {
    @Test
    fun `numbers are short and colors drop their alpha`() {
        assertEquals("12.5", Svg.number(12.5f))
        assertEquals("3", Svg.number(3.001f))
        assertEquals("0", Svg.number(-0.001f))
        assertEquals("#FFD600", Svg.color(0xFFFFD600.toInt()))
    }

    @Test
    fun `a document has a background only when asked, and an escaped title`() {
        val solid = Svg.document(200, 100, "a < b & c", 0xFF000000.toInt(), Svg.filled(listOf("M0 0L1 1Z"), 0xFFFFFFFF.toInt()))
        assertTrue(solid.contains("viewBox=\"0 0 200 100\""))
        assertTrue(solid.contains("<rect width=\"100%\" height=\"100%\" fill=\"#000000\"/>"))
        assertTrue(solid.contains("<title>a &lt; b &amp; c</title>"))
        assertTrue(solid.contains("<g fill=\"#FFFFFF\">\n<path d=\"M0 0L1 1Z\"/>"))

        val transparent = Svg.document(200, 100, null, null, Svg.stroked(listOf("M0 0L1 1" to 2.5f), 0xFF2962FF.toInt()))
        assertFalse(transparent.contains("<rect"))
        assertFalse(transparent.contains("<title"))
        assertTrue(transparent.contains("stroke=\"#2962FF\" stroke-linecap=\"round\""))
        assertTrue(transparent.contains("<path d=\"M0 0L1 1\" stroke-width=\"2.5\"/>"))
    }

    @Test
    fun `a title loses the control characters XML does not allow`() {
        assertEquals("a b\nc", Svg.escape("a\u000B b\nc\u0000"))
    }
}
