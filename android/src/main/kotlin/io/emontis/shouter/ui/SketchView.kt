package io.emontis.shouter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import io.emontis.shouter.Step
import io.emontis.shouter.sketch.SketchRenderer

/** Draws [sketch] fitted into the canvas, whatever its size: the full screen, the editor, a thumbnail */
@Composable
fun SketchView(sketch: Step.Sketch, color: Int, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawIntoCanvas { SketchRenderer.draw(it.nativeCanvas, sketch, size.width, size.height, color) }
    }
}
