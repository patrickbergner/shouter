package io.emontis.shouter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import io.emontis.shouter.fit.Typeset

/**
 * Draws [typeset] scaled to the canvas, which has the full screen's aspect ratio: 1:1 on the full
 * screen itself.
 */
@Composable
fun TypesetText(typeset: Typeset?, color: Int, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val t = typeset ?: return@Canvas
        val factor = size.width / t.box.width
        scale(factor, factor, pivot = Offset.Zero) {
            drawIntoCanvas { t.draw(it.nativeCanvas, color) }
        }
    }
}
