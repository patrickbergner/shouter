package io.emontis.shouter.fit

import android.graphics.Paint
import android.graphics.Path
import android.text.TextPaint

/**
 * A typeset text as glyph outlines: what an SVG of it is made of, so it looks the same wherever it
 * is opened, with no font needed there. Line by line, at the places [Typeset.draw] draws them.
 */
object Outlines {
    /**
     * One path per line of [typeset], in px of its box. A line that ends in a hyphen the layout
     * inserted gets that hyphen too, through the same paint flag the layout measured it with.
     * Color glyphs, emoji for one, have no outline and leave a gap.
     */
    fun lines(typeset: Typeset): List<Path> {
        val layout = typeset.layout
        val box = typeset.box
        val text = layout.text.toString()
        val lines = StaticLines(layout)
        val paint = TextPaint(layout.paint)
        val top = box.paddingY + (box.innerHeight - layout.height) / 2f
        return (0 until layout.lineCount).mapNotNull { line ->
            val start = layout.getLineStart(line)
            val end = layout.getLineVisibleEnd(line)
            if (end <= start) return@mapNotNull null
            paint.endHyphenEdit = if (lines.hyphenated(line)) Paint.END_HYPHEN_EDIT_INSERT_HYPHEN else Paint.END_HYPHEN_EDIT_NO_EDIT
            val path = Path()
            paint.getTextPath(text, start, end, box.paddingX + layout.getLineLeft(line), top + layout.getLineBaseline(line), path)
            path
        }
    }
}
