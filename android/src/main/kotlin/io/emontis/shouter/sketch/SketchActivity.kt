package io.emontis.shouter.sketch

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.RoundedCorner
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.emontis.shouter.R
import io.emontis.shouter.Step
import io.emontis.shouter.Store
import io.emontis.shouter.Stroke
import io.emontis.shouter.hideSystemBars
import io.emontis.shouter.setUpFullScreen
import io.emontis.shouter.ui.Icons

/**
 * The full screen to draw on, in the chosen colors, so a sketch is made exactly where it will show.
 * It is the one place a finger on the screen does something, hence the dashed edge: this is not
 * the screen to hold out to someone. Done hands the sketch back to the editor; Back or X drop it,
 * and the editor offers to undo that.
 */
class SketchActivity : ComponentActivity() {
    /**
     * Opens the screen on a sketch, or blank, and returns what was drawn. The app's data carries the sketch both ways, not the
     * intents: those can be too small for many strokes, and the data also outlasts a restart of the screen while drawing.
     */
    class Draw : ActivityResultContract<Step.Sketch?, Drawn>() {
        override fun createIntent(context: Context, input: Step.Sketch?): Intent {
            Store.setSketch(input)
            return Intent(context, SketchActivity::class.java)
        }

        override fun parseResult(resultCode: Int, intent: Intent?): Drawn {
            val sketch = Store.data.value.sketch
            Store.setSketch(null)
            return Drawn(sketch, done = resultCode == Activity.RESULT_OK)
        }
    }

    /** What was on the screen when it closed, and whether Done closed it, not Back or X */
    class Drawn(val sketch: Step.Sketch?, val done: Boolean)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val data = Store.data.value
        setUpFullScreen(data.background, data.settings.fullBrightness)
        setContent {
            SketchScreen(
                initial = data.sketch,
                foreground = data.foreground,
                background = data.background,
                onChange = Store::setSketch,
                onDone = {
                    setResult(Activity.RESULT_OK)
                    finish()
                },
                onCancel = ::finish,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }
}

/** The drawing screen; [onChange] gets the sketch after every change to it */
@Composable
private fun SketchScreen(initial: Step.Sketch?, foreground: Int, background: Int, onChange: (Step.Sketch) -> Unit, onDone: () -> Unit, onCancel: () -> Unit) {
    val fg = Color(foreground)
    var screen by remember { mutableStateOf(IntSize.Zero) }
    // The strokes lie in a frame of height 1 and this width: the initial sketch's, or the screen the first stroke is drawn on.
    // When the screen changes its shape, as a tablet's does when turned, the frame stays and is fitted into it.
    var aspect by remember { mutableFloatStateOf(initial?.aspect ?: 1f) }
    val strokes = remember { initial?.strokes.orEmpty().toMutableStateList() }
    // The stroke under the finger, in px; the version makes the canvas follow its points
    val live = remember { mutableListOf<Float>() }
    var version by remember { mutableIntStateOf(0) }
    var drawing by remember { mutableStateOf(false) }
    // What Clear took away, so Undo can bring it back
    var cleared by remember { mutableStateOf<List<Stroke>?>(null) }

    /** Where the frame lies on a screen of this size: all over it as long as nothing is drawn */
    fun frame(width: Float, height: Float) = if (strokes.isEmpty()) Placement(height, 0f, 0f) else Strokes.fit(aspect, width, height)

    fun changed() = onChange(Strokes.framed(Step.Sketch(aspect, strokes.toList()), screen.width.toFloat(), screen.height.toFloat()))

    val view = LocalView.current
    val corner = remember {
        val insets = view.rootWindowInsets
        val positions = listOf(RoundedCorner.POSITION_TOP_LEFT, RoundedCorner.POSITION_TOP_RIGHT, RoundedCorner.POSITION_BOTTOM_RIGHT, RoundedCorner.POSITION_BOTTOM_LEFT)
        positions.maxOf { insets?.getRoundedCorner(it)?.radius ?: 0 }.toFloat()
    }

    Box(Modifier.fillMaxSize().background(Color(background))) {
        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged { screen = it }
                // A line may start at the very edge, where a swipe would otherwise be the system's Back gesture
                .systemGestureExclusion()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        // The first finger draws; any other that comes down meanwhile is a rest, not a line
                        val down = awaitFirstDown()
                        down.consume()
                        live.clear()
                        live.add(down.position.x); live.add(down.position.y)
                        drawing = true
                        version++
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.positionChanged()) {
                                live.add(change.position.x); live.add(change.position.y)
                                change.consume()
                                version++
                            }
                            // Not changedToUp(), which does not see a finger lifted while it moves (consumed above) or a touch the system takes away
                            if (!change.pressed) break
                        }
                        val stroke = Strokes.stroke(live.toFloatArray(), frame(size.width.toFloat(), size.height.toFloat()))
                        if (strokes.isEmpty()) aspect = size.width.toFloat() / size.height
                        strokes.add(stroke)
                        cleared = null
                        live.clear()
                        drawing = false
                        version++
                        changed()
                    }
                },
        ) {
            version
            val frame = frame(size.width, size.height)
            drawIntoCanvas { canvas ->
                SketchRenderer.draw(canvas.nativeCanvas, strokes, frame, foreground)
                if (live.isNotEmpty()) {
                    val pen = Strokes.WIDTH * frame.scale
                    canvas.nativeCanvas.drawPath(SketchRenderer.path(live, Placement(1f, 0f, 0f), pen), SketchRenderer.paint(foreground, pen))
                }
            }
            // The dashed edge follows the screen's own corners, a little inside them
            val inset = 4.dp.toPx()
            drawRoundRect(
                color = fg.copy(alpha = 0.35f),
                topLeft = Offset(inset, inset),
                size = Size(size.width - 2 * inset, size.height - 2 * inset),
                cornerRadius = CornerRadius((corner - inset).coerceAtLeast(0f)),
                style = StrokeStyle(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()))),
            )
        }

        if (strokes.isEmpty() && !drawing) {
            Text(
                stringResource(R.string.sketch_hint),
                Modifier.align(Alignment.Center),
                color = fg.copy(alpha = 0.35f),
                fontSize = 18.sp,
            )
        }

        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp)) {
            Row(Modifier.align(Alignment.TopStart)) {
                Tool(Icons.Close, stringResource(R.string.cancel), fg, onClick = onCancel)
                Tool(Icons.Undo, stringResource(R.string.undo), fg, enabled = strokes.isNotEmpty() || cleared != null) {
                    if (strokes.isEmpty()) cleared?.let { strokes.addAll(it); cleared = null } else strokes.removeAt(strokes.lastIndex)
                    changed()
                }
                Tool(Icons.Delete, stringResource(R.string.clear), fg, enabled = strokes.isNotEmpty()) {
                    cleared = strokes.toList()
                    strokes.clear()
                    changed()
                }
            }
            Tool(Icons.Check, stringResource(R.string.done), fg, enabled = strokes.isNotEmpty(), modifier = Modifier.align(Alignment.TopEnd), onClick = onDone)
        }
    }
}

/** A button of the drawing screen: an icon in the text color, faint when it can do nothing */
@Composable
private fun Tool(icon: ImageVector, label: String, color: Color, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = color.copy(alpha = if (enabled) 0.7f else 0.25f))
    }
}
