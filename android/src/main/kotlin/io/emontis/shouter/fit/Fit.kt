package io.emontis.shouter.fit

// Finding the largest font size at which a text fits a box, with only breaks a reader accepts.
// Pure Kotlin: the line breaking itself comes from a Breaker, on Android the platform's StaticLayout
// (Typesetter.kt), in the unit tests a fake.

/** A text broken into lines at one font size, as far as Fitter needs to know it */
interface Lines {
    /** From the top of the first line to the bottom of the last, in px */
    val height: Float
    val lineCount: Int

    /** The offset after the line's last character, its trailing whitespace and newline included */
    fun lineEnd(line: Int): Int

    /**
     * Whether a reader accepts the end of this line though no space is there: between Chinese characters, Thai words or
     * emoji for example. Asked only of lines that end neither at a space nor after a hyphen, dash or slash.
     */
    fun breakable(line: Int): Boolean

    /** Whether the line breaker inserted a hyphen at the end of this line; asked only of lines that end inside a word */
    fun hyphenated(line: Int): Boolean
}

/** Breaks the one text it was made for into lines of the box's width at a font size */
fun interface Breaker {
    fun lines(sizePx: Float, hyphenate: Boolean): Lines
}

/** The size Fitter chose and whether it uses hyphenation there */
data class Fit(val sizePx: Float, val hyphenate: Boolean)

object Fitter {
    /** Hyphenation is used only when it makes the text at least this much bigger than whole words do */
    const val HYPHENATION_GAIN = 1.15f

    /** A text too long for the minimum size may go down to this share of it, where it can just be made out */
    private const val LONG_TEXT = 1 / 3f

    /** The search stops when the largest fitting and the smallest failing size are this close, in px */
    private const val PRECISION_PX = 0.5f

    const val SOFT_HYPHEN = '­'

    // A line may end right after these without a space: the author's own hyphens, dashes and slashes
    private val BREAK_AFTER = setOf('-', '‐', '–', '—', '/', '​')

    /**
     * The largest size from [minSizePx] to [maxSizePx] at which [text] fits [maxHeightPx]:
     * - first with whole words only, and with [hyphenation] once more with the line breaker's
     *   hyphens, taken only when it gains [HYPHENATION_GAIN]
     * - when neither fits even at [minSizePx] (a word wider than the screen at that size), with
     *   breaks anywhere, so something readable still shows
     * - when not even that fits (a very long text), smaller than [minSizePx] rather than cut off, down to [LONG_TEXT]
     */
    fun fit(text: CharSequence, maxHeightPx: Float, minSizePx: Float, maxSizePx: Float, hyphenation: Boolean, breaker: Breaker): Fit {
        val whole = largest(minSizePx, maxSizePx) { acceptable(text, breaker.lines(it, false), maxHeightPx, allowForced = false) }
        if (hyphenation) {
            // Hyphens are only worth it from the gain on, so the search starts there
            val from = if (whole == null) minSizePx else (whole * HYPHENATION_GAIN).coerceAtMost(maxSizePx)
            val hyphenated = if (whole != null && from <= whole) null
                else largest(from, maxSizePx) { acceptable(text, breaker.lines(it, true), maxHeightPx, allowForced = false) }
            if (hyphenated != null) return Fit(hyphenated, true)
        }
        if (whole != null) return Fit(whole, false)
        val fitsForced = { size: Float -> acceptable(text, breaker.lines(size, false), maxHeightPx, allowForced = true) }
        return Fit(largest(minSizePx, maxSizePx, fitsForced) ?: largest(minSizePx * LONG_TEXT, minSizePx, fitsForced) ?: minSizePx, false)
    }

    /**
     * Whether [lines] of [text] fit [maxHeightPx] with breaks of good quality:
     * - a line ends inside a word only where a hyphen was inserted (or, with [allowForced], anywhere); scripts written
     *   without spaces have their own places for it, see [Lines.breakable]
     * - no two lines in a row end with an inserted hyphen
     * - at most one line in three ends with one, and one at all in a text of up to five lines
     * A break at a soft hyphen the author typed is always fine and counts toward neither limit.
     */
    fun acceptable(text: CharSequence, lines: Lines, maxHeightPx: Float, allowForced: Boolean): Boolean {
        if (lines.height > maxHeightPx) return false
        var hyphens = 0
        var previousHyphenated = false
        for (line in 0 until lines.lineCount - 1) {
            val end = lines.lineEnd(line)
            var hyphenated = false
            if (end in 1 until text.length) {
                val before = text[end - 1]
                val after = text[end]
                val inWord = !before.isWhitespace() && !after.isWhitespace() && before !in BREAK_AFTER
                if (before == SOFT_HYPHEN || !inWord || (after !in BREAK_AFTER && lines.breakable(line))) {
                    // the author's own break point, one between words, or one the script allows without a space
                } else if (lines.hyphenated(line)) {
                    if (previousHyphenated) return false
                    hyphenated = true
                    hyphens++
                } else if (!allowForced) {
                    return false
                }
            }
            previousHyphenated = hyphenated
        }
        return hyphens <= maxOf(1, lines.lineCount / 3)
    }

    /** The largest size in [low]..[high] that [fits], by bisection; null when not even [low] does */
    private fun largest(low: Float, high: Float, fits: (Float) -> Boolean): Float? {
        if (low > high || !fits(low)) return null
        if (fits(high)) return high
        var good = low
        var bad = high
        while (bad - good > PRECISION_PX) {
            val middle = (good + bad) / 2
            if (fits(middle)) good = middle else bad = middle
        }
        return good
    }
}
