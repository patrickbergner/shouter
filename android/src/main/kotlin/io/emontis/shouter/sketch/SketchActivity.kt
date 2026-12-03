package io.emontis.shouter.sketch

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.RoundedCorner
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResult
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.changedToUp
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
import io.emontis.shouter.AppJson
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
 * the screen to hold out to someone. Done hands the sketch back to the editor; Back or X drop it.
 */
class SketchActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_SKETCH = "sketch"

        /** Opens the screen on [sketch], or blank */
        fun intent(context: Context, sketch: Step.Sketch?): Intent = Intent(context, SketchActivity::class.java).apply {
            if (sketch != null) putExtra(EXTRA_SKETCH, AppJson.encodeToString(Step.Sketch.serializer(), sketch))
        }

        /** The sketch a result of this screen carries; null when it was cancelled */
        fun result(result: ActivityResult): Step.Sketch? {
            if (result.resultCode != Activity.RESULT_OK) return null
            return result.data?.getStringExtra(EXTRA_SKETCH)?.let { runCatching { AppJson.decodeFromString(Step.Sketch.serializer(), it) }.getOrNull() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initial = intent.getStringExtra(EXTRA_SKETCH)?.let { runCatching { AppJson.decodeFromString(Step.Sketch.serializer(), it) }.getOrNull() }
        val data = Store.data.value
        setUpFullScreen(data.background, data.settings.fullBrightness)
        setContent {
            SketchScreen(
                initial = initial,
                foreground = data.foreground,
                background = data.background,
                onDone = { sketch ->
                    setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_SKETCH, AppJson.encodeToString(Step.Sketch.serializer(), sketch)))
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

@Composable
private fun SketchScreen(initial: Step.Sketch?, foreground: Int, background: Int, onDone: (Step.Sketch) -> Unit, onCancel: () -> Unit) {
    val fg = Color(foreground)
    var screen by remember { mutableStateOf(IntSize.Zero) }
    // Strokes in the frame of this screen, height 1; the initial sketch is fitted into it once the size is known
    val strokes = remember { mutableStateListOf<Stroke>() }
    var loaded by remember { mutableStateOf(initial == null) }
    // The stroke under the finger, in px; the version makes the canvas follow its points
    val live = remember { mutableListOf<Float>() }
    var version by remember { mutableIntStateOf(0) }
    var drawing by remember { mutableStateOf(false) }
    // What Clear took away, so Undo can bring it back
    var cleared by remember { mutableStateOf<List<Stroke>?>(null) }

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
                .onSizeChanged { size ->
                    screen = size
                    if (!loaded && initial != null && size != IntSize.Zero) {
                        val placement = Strokes.fit(initial.aspect, size.width.toFloat(), size.height.toFloat())
                        strokes.addAll(initial.strokes.map { stroke ->
                            Stroke(stroke.width * placement.scale / size.height, stroke.points.mapIndexed { i, v ->
                                if (i % 2 == 0) (placement.left + v * placement.scale) / size.height else (placement.top + v * placement.scale) / size.height
                            })
                        })
                        loaded = true
                    }
                }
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
                            if (change.changedToUp()) break
                        }
                        strokes.add(Strokes.stroke(live.toFloatArray(), size.height.toFloat()))
                        cleared = null
                        live.clear()
                        drawing = false
                        version++
                    }
                },
        ) {
            version
            drawIntoCanvas { canvas ->
                SketchRenderer.draw(canvas.nativeCanvas, strokes, Placement(size.height, 0f, 0f), foreground)
                if (live.isNotEmpty()) {
                    canvas.nativeCanvas.drawPath(SketchRenderer.path(live, Placement(1f, 0f, 0f)), SketchRenderer.paint(foreground, Strokes.WIDTH * size.height))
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
                }
                Tool(Icons.Delete, stringResource(R.string.clear), fg, enabled = strokes.isNotEmpty()) {
                    cleared = strokes.toList()
                    strokes.clear()
                }
            }
            Tool(Icons.Check, stringResource(R.string.done), fg, enabled = strokes.isNotEmpty(), modifier = Modifier.align(Alignment.TopEnd)) {
                onDone(Step.Sketch(screen.width.toFloat() / screen.height, strokes.toList()))
            }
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
