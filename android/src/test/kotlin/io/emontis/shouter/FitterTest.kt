package io.emontis.shouter

import io.emontis.shouter.fit.Breaker
import io.emontis.shouter.fit.Fitter
import io.emontis.shouter.fit.Lines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FitterTest {
    /** Lines given by their end offsets, with the hyphenated ones marked, and those that end where a script without spaces allows it */
    private class FakeLines(
        override val height: Float, private val ends: List<Int>, private val hyphens: Set<Int> = emptySet(), private val breakable: Set<Int> = emptySet(),
    ) : Lines {
        override val lineCount get() = ends.size
        override fun lineEnd(line: Int) = ends[line]
        override fun breakable(line: Int) = line in breakable
        override fun hyphenated(line: Int) = line in hyphens
    }

    /**
     * A monospaced greedy breaker: every character is [size] wide, lines are 1.2 × size high, the box
     * is [width] wide. Breaks at spaces; with hyphenation also at the given offsets inside words, and
     * a word wider than the box breaks anywhere.
     */
    private fun monospace(text: String, width: Float, hyphenPoints: Set<Int> = emptySet()) = Breaker { size, hyphenate ->
        val perLine = (width / size).toInt().coerceAtLeast(1)
        val ends = mutableListOf<Int>()
        val hyphens = mutableSetOf<Int>()
        var start = 0
        while (start < text.length) {
            if (text.length - start <= perLine) { ends.add(text.length); break }
            val limit = start + perLine
            val space = text.lastIndexOf(' ', limit).takeIf { it > start }
            val hyphen = if (hyphenate) hyphenPoints.filter { it in (start + 1)..limit }.maxOrNull() else null
            val end = when {
                space != null && (hyphen == null || space + 1 >= hyphen) -> space + 1
                hyphen != null -> { hyphens.add(ends.size); hyphen }
                else -> limit
            }
            ends.add(end)
            start = end
        }
        FakeLines(ends.size * size * 1.2f, ends, hyphens)
    }

    @Test
    fun `a forced break inside a word is rejected`() {
        val text = "Unbelievable"
        val lines = FakeLines(10f, listOf(6, 12))
        assertFalse(Fitter.acceptable(text, lines, 100f, allowForced = false))
        assertTrue(Fitter.acceptable(text, lines, 100f, allowForced = true))
    }

    @Test
    fun `breaks at spaces, hyphens and soft hyphens are fine`() {
        assertTrue(Fitter.acceptable("Hello world", FakeLines(10f, listOf(6, 11)), 100f, allowForced = false))
        assertTrue(Fitter.acceptable("Nord-Süd", FakeLines(10f, listOf(5, 8)), 100f, allowForced = false))
        assertTrue(Fitter.acceptable("Haus­tür", FakeLines(10f, listOf(5, 8), hyphens = setOf(0)), 100f, allowForced = false))
    }

    @Test
    fun `a script without spaces breaks where its rules allow it, but no line begins with a dash`() {
        assertFalse(Fitter.acceptable("请帮我叫救护车", FakeLines(10f, listOf(4, 7)), 100f, allowForced = false))
        assertTrue(Fitter.acceptable("请帮我叫救护车", FakeLines(10f, listOf(4, 7), breakable = setOf(0)), 100f, allowForced = false))
        assertFalse(Fitter.acceptable("救护车—请", FakeLines(10f, listOf(3, 5), breakable = setOf(0)), 100f, allowForced = false))
    }

    @Test
    fun `too high is rejected`() {
        assertFalse(Fitter.acceptable("Hello", FakeLines(101f, listOf(5)), 100f, allowForced = true))
    }

    @Test
    fun `two hyphenated lines in a row are rejected`() {
        val text = "aaaabbbbcccc"
        assertFalse(Fitter.acceptable(text, FakeLines(10f, listOf(4, 8, 12), hyphens = setOf(0, 1)), 100f, allowForced = false))
    }

    @Test
    fun `at most one hyphen per three lines`() {
        val text = "aaaa bbbb cccc dddd eeee ffff"
        // six lines, three hyphens with none in a row: too many
        val many = FakeLines(10f, listOf(2, 5, 7, 10, 12, 29), hyphens = setOf(0, 2, 4))
        assertFalse(Fitter.acceptable(text, many, 100f, allowForced = false))
        val two = FakeLines(10f, listOf(2, 5, 7, 10, 15, 29), hyphens = setOf(0, 2))
        assertTrue(Fitter.acceptable(text, two, 100f, allowForced = false))
    }

    @Test
    fun `a short text fills the height`() {
        val fit = Fitter.fit("Hi", 120f, 10f, 120f, hyphenation = true, monospace("Hi", 1000f))
        assertEquals(100f, fit.sizePx, 0.6f) // 1.2 × size = 120
        assertFalse(fit.hyphenate)
    }

    @Test
    fun `the result fits and a size bigger does not`() {
        val text = "Please write it down for me"
        val breaker = monospace(text, 600f)
        val fit = Fitter.fit(text, 300f, 10f, 300f, hyphenation = false, breaker)
        assertTrue(Fitter.acceptable(text, breaker.lines(fit.sizePx, false), 300f, allowForced = false))
        assertFalse(Fitter.acceptable(text, breaker.lines(fit.sizePx + 1f, false), 300f, allowForced = false))
    }

    @Test
    fun `hyphenation is used only when it gains enough`() {
        // One long word: whole, it fits only as small as the box is wide; with a hyphen in the middle it gets twice as big
        val word = "Donaudampfschiff"
        val big = Fitter.fit(word, 1000f, 1f, 1000f, hyphenation = true, monospace(word, 160f, setOf(8)))
        assertTrue(big.hyphenate)
        assertEquals(20f, big.sizePx, 0.6f)

        // Two lines high at most: a hyphen would allow only about 11 % more than whole words, so they stay whole
        val text = "abcdefghij klm"
        // (at real sizes, tens of px: the search's 0.5 px precision would blur a gain measured at 6 px)
        val small = Fitter.fit(text, 156f, 10f, 156f, hyphenation = true, monospace(text, 600f, setOf(5)))
        assertFalse(small.hyphenate)
        assertEquals(60f, small.sizePx, 0.6f)
    }

    @Test
    fun `a word too long for the screen breaks anywhere rather than vanish`() {
        val word = "x".repeat(200)
        val fit = Fitter.fit(word, 50f, 10f, 50f, hyphenation = true, monospace(word, 1000f))
        assertTrue(fit.sizePx >= 10f)
        assertFalse(fit.hyphenate)
    }

    @Test
    fun `a text too long for the smallest size gets smaller still rather than cut off`() {
        val text = "word ".repeat(2000).trim()
        val breaker = monospace(text, 1000f)
        val fit = Fitter.fit(text, 500f, 14f, 500f, hyphenation = true, breaker)
        assertTrue("${fit.sizePx}", fit.sizePx < 14f)
        assertTrue(breaker.lines(fit.sizePx, false).height <= 500f)
    }
}
