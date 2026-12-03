package io.emontis.shouter

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.emontis.shouter.fit.Box
import io.emontis.shouter.fit.Fitter
import io.emontis.shouter.fit.StaticLines
import io.emontis.shouter.fit.Typesetter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/** The platform's line breaker and its hyphenation data, which only a device or an emulator has */
@RunWith(AndroidJUnit4::class)
class TypesetterTest {
    // A phone's screen in landscape
    private val box = Box(2400, 1080, 43f, 43f)

    private fun lines(text: String, locale: Locale, hyphenation: Boolean = true) =
        Typesetter.typeset(text, box, locale, hyphenation, 40f).let { it to (0 until it.layout.lineCount).map { i -> text.substring(it.layout.getLineStart(i), it.layout.getLineEnd(i)) } }

    @Test
    fun everyResultPassesItsOwnRules() {
        for ((text, locale) in listOf(
            "Ich kann gerade nicht sprechen. Bitte schreib mir." to Locale.GERMANY,
            "Donaudampfschifffahrtsgesellschaftskapitän" to Locale.GERMANY,
            "I cannot speak right now, please write it down" to Locale.US,
            "Incomprehensibilities" to Locale.US,
            "Hallo" to Locale.GERMANY,
        )) {
            val (typeset, shown) = lines(text, locale)
            assertTrue("$text: $shown", Fitter.acceptable(text, StaticLines(typeset.layout), box.innerHeight, allowForced = false))
            assertTrue("$text is taller than the box", typeset.layout.height <= box.innerHeight)
        }
    }

    @Test
    fun aLongGermanCompoundIsHyphenated() {
        val text = "Donaudampfschifffahrtsgesellschaftskapitän"
        val (typeset, shown) = lines(text, Locale.GERMANY)
        assertTrue("not hyphenated: $shown", typeset.fit.hyphenate)
        val (whole, _) = lines(text, Locale.GERMANY, hyphenation = false)
        assertTrue("no gain: ${typeset.fit.sizePx} against ${whole.fit.sizePx}", typeset.fit.sizePx >= whole.fit.sizePx * Fitter.HYPHENATION_GAIN)
    }

    @Test
    fun aShortSentenceKeepsItsWordsWhole() {
        val (typeset, shown) = lines("Ja, bitte", Locale.GERMANY)
        assertFalse("hyphenated: $shown", typeset.fit.hyphenate)
    }

    @Test
    fun aSoftHyphenIsABreakPoint() {
        // Without hyphenation of its own, the word can only be split at the author's soft hyphen
        val text = "Schifffahrts­gesellschaftskapitän"
        val (typeset, shown) = lines(text, Locale.GERMANY, hyphenation = false)
        assertTrue("not split at the soft hyphen: $shown", typeset.layout.lineCount == 2 && shown[0].endsWith("­"))
    }
}
