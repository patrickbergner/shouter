package io.emontis.shouter

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** WCAG 2 contrast between two opaque ARGB colors, pure so the unit tests run it */
object Contrast {
    /** Below this, large text is hard to read (WCAG's minimum for large text) */
    const val MINIMUM = 3.0

    fun ratio(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    fun luminance(argb: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
