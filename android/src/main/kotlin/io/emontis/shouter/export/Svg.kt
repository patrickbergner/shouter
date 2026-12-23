package io.emontis.shouter.export

import java.util.Locale

/** Writes SVG documents out of path data; nothing in here knows Android */
object Svg {
    /** A document [width] × [height] px large, with [background] filled behind [content] unless null: transparent then */
    fun document(width: Int, height: Int, title: String?, background: Int?, content: String): String = buildString {
        append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 $width $height\" width=\"$width\" height=\"$height\">\n")
        if (!title.isNullOrBlank()) append("<title>").append(escape(title)).append("</title>\n")
        if (background != null) append("<rect width=\"100%\" height=\"100%\" fill=\"").append(color(background)).append("\"/>\n")
        append(content)
        append("</svg>\n")
    }

    /** Outlines filled with [color]: text */
    fun filled(paths: List<String>, color: Int): String = buildString {
        append("<g fill=\"").append(color(color)).append("\">\n")
        for (d in paths) append("<path d=\"").append(d).append("\"/>\n")
        append("</g>\n")
    }

    /** Center lines stroked in [color], each with its width in px: a sketch */
    fun stroked(paths: List<Pair<String, Float>>, color: Int): String = buildString {
        append("<g fill=\"none\" stroke=\"").append(color(color)).append("\" stroke-linecap=\"round\" stroke-linejoin=\"round\">\n")
        for ((d, width) in paths) append("<path d=\"").append(d).append("\" stroke-width=\"").append(number(width)).append("\"/>\n")
        append("</g>\n")
    }

    /** An ARGB color as #RRGGBB; SVG has no alpha in it, and the app's colors are opaque */
    fun color(argb: Int): String = String.format(Locale.ROOT, "#%06X", argb and 0xFFFFFF)

    /** Two decimals at most, without trailing zeros: a tenth of a pixel is below what anyone sees */
    fun number(value: Float): String {
        val s = String.format(Locale.ROOT, "%.2f", value)
        return if (s.contains('.')) s.trimEnd('0').trimEnd('.').ifEmpty { "0" }.let { if (it == "-0") "0" else it } else s
    }

    /** Text as XML holds it, without the control characters a pasted text can contain: XML has no way to write those */
    fun escape(text: String): String = text
        .filter { it >= ' ' || it == '\n' || it == '\t' || it == '\r' }
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
