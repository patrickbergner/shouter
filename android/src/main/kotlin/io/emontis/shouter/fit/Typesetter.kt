package io.emontis.shouter.fit

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.os.LocaleList
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.withTranslation
import java.util.Locale

/**
 * A text laid out at its best size for a box: what the full screen and the exports draw.
 * The layout is the one measured, so what was fitted is exactly what shows.
 */
class Typeset(val layout: StaticLayout, val fit: Fit, val box: Box) {
    /** Draws the text centered in [box] with [color], the canvas being the full box */
    fun draw(canvas: Canvas, color: Int) {
        layout.paint.color = color
        canvas.withTranslation(box.paddingX, box.paddingY + (box.innerHeight - layout.height) / 2f) {
            layout.draw(this)
        }
    }
}

/** The area text is set in, in px: the full screen, less the margins at its edges */
data class Box(val width: Int, val height: Int, val paddingX: Float, val paddingY: Float) {
    val innerWidth: Int get() = (width - 2 * paddingX).toInt().coerceAtLeast(1)
    val innerHeight: Float get() = (height - 2 * paddingY).coerceAtLeast(1f)
}

object Typesetter {
    private val typeface: Typeface = Typeface.create(Typeface.DEFAULT, 700, false)

    /**
     * [text] at the largest size that fits [box], hyphenated for [locale] when [hyphenation] is on and
     * worth it (see Fitter). Builds a few dozen layouts, so it belongs off the main thread.
     *
     * The platform hyphenates words of up to 45 letters only (seen on Android 16); in a longer one it
     * ignores its patterns and soft hyphens alike and offers only breaks anywhere, which Fitter rejects:
     * such a word shows whole on one line, smaller, unless the author writes a real hyphen into it.
     */
    fun typeset(text: String, box: Box, locale: Locale, hyphenation: Boolean, minSizePx: Float): Typeset {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = this@Typesetter.typeface
            // The hyphenation patterns follow the paint's locale
            textLocales = LocaleList(locale)
        }
        val width = box.innerWidth
        // Without hyphenation the platform ignores soft hyphens too. The author's own break points
        // stay usable with hyphenation on in a locale without patterns (zxx, "no linguistic content"),
        // where the soft hyphens are the only places a word can break.
        val authorBreaks = text.contains(Fitter.SOFT_HYPHEN)
        val noPatterns = LocaleList(Locale.forLanguageTag("zxx"))
        fun layout(sizePx: Float, hyphenate: Boolean): StaticLayout {
            val p = TextPaint(paint).apply {
                textSize = sizePx
                if (!hyphenate && authorBreaks) textLocales = noPatterns
            }
            return StaticLayout.Builder.obtain(text, 0, text.length, p, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
                .setHyphenationFrequency(if (hyphenate || authorBreaks) Layout.HYPHENATION_FREQUENCY_FULL else Layout.HYPHENATION_FREQUENCY_NONE)
                .setIncludePad(false)
                .build()
        }
        val fit = Fitter.fit(text, box.innerHeight, minSizePx, box.innerHeight, hyphenation) { size, hyphenate ->
            StaticLines(layout(size, hyphenate))
        }
        return Typeset(layout(fit.sizePx, fit.hyphenate), fit, box)
    }
}

/**
 * What Fitter reads of a StaticLayout. Layout's own query for the hyphen at a line's end is hidden
 * from apps, so the line is measured both ways, with and without a hyphen inserted at its end, and
 * whichever matches the width the layout gave the line tells. A hyphen is a third of an em wide,
 * far above the differences of measuring.
 */
class StaticLines(private val layout: StaticLayout) : Lines {
    override val height: Float get() = layout.height.toFloat()
    override val lineCount: Int get() = layout.lineCount
    override fun lineEnd(line: Int): Int = layout.getLineEnd(line)

    override fun hyphenated(line: Int): Boolean {
        val text = layout.text
        val start = layout.getLineStart(line)
        val end = layout.getLineVisibleEnd(line)
        if (end <= start) return false
        val paint = TextPaint(layout.paint)
        paint.endHyphenEdit = Paint.END_HYPHEN_EDIT_NO_EDIT
        val plain = paint.measureText(text, start, end)
        paint.endHyphenEdit = Paint.END_HYPHEN_EDIT_INSERT_HYPHEN
        val withHyphen = paint.measureText(text, start, end)
        val actual = layout.getLineWidth(line)
        return kotlin.math.abs(actual - withHyphen) < kotlin.math.abs(actual - plain)
    }
}
