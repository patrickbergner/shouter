package io.emontis.shouter.fit

import android.content.Context
import android.view.WindowInsets
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.min

/** The box text is set in on the full screen, the same for the screen itself and the exports */
object Geometry {
    /** The margin at every edge, as a share of the screen's shorter side */
    private const val MARGIN = 0.04f

    /** The smallest size worth showing, in dp; below it a long word breaks anywhere */
    const val MIN_SIZE_DP = 14f

    /**
     * The full screen in landscape at [width]×[height] px. In landscape the display cutout sits at a
     * short side's middle, where centered text is widest, so the side margins cover the deepest cutout
     * on either side, whichever way the phone is turned.
     */
    fun box(width: Int, height: Int, cutout: Int): Box {
        val margin = min(width, height) * MARGIN
        return Box(width, height, max(margin, cutout.toFloat()), margin)
    }

    /** The full screen's box as predicted outside it, as for an export: the whole display, turned to landscape */
    fun predicted(context: Context): Box {
        val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        return box(max(bounds.width(), bounds.height()), min(bounds.width(), bounds.height()), cutout(context))
    }

    /** The deepest display cutout at any edge, in px */
    fun cutout(context: Context): Int {
        val metrics = context.getSystemService(WindowManager::class.java).maximumWindowMetrics
        val insets = metrics.windowInsets.getInsets(WindowInsets.Type.displayCutout())
        return maxOf(insets.left, insets.top, insets.right, insets.bottom)
    }
}
