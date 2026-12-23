package io.emontis.shouter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.emontis.shouter.R

/** Strong, clearly different colors and their names: the usual high-contrast pairs are two taps away. Orange, the app's own color
 * (its icon and splash screen), comes first after black and white */
private val Palette: Map<Int, Int> = mapOf(
    0xFFFFFFFF to R.string.color_white,
    0xFF000000 to R.string.color_black,
    0xFFFF6D00 to R.string.color_orange,
    0xFFFFD600 to R.string.color_yellow,
    0xFFD50000 to R.string.color_red,
    0xFFFF4081 to R.string.color_pink,
    0xFFAA00FF to R.string.color_purple,
    0xFF2962FF to R.string.color_blue,
    0xFF00B8D4 to R.string.color_turquoise,
    0xFF00C853 to R.string.color_green,
    0xFF9E9E9E to R.string.color_gray,
    0xFF263238 to R.string.color_dark_gray,
).mapKeys { it.key.toInt() }

/** A row of swatches for one color; a color outside the palette shows as one more swatch, before the custom one */
@Composable
fun SwatchRow(label: String, color: Int, onPick: (Int) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val custom = stringResource(R.string.custom_color)
            for ((c, name) in Palette) Swatch(c, stringResource(name), c == color) { onPick(c) }
            if (color !in Palette) Swatch(color, custom, true) { picking = true }
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable(role = Role.Button) { picking = true }
                    .semantics { contentDescription = custom },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Add, null) }
        }
    }
    if (picking) ColorDialog(color, onDismiss = { picking = false }) { onPick(it); picking = false }
}

@Composable
private fun Swatch(color: Int, name: String, selected: Boolean, onClick: () -> Unit) {
    val ring = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier
            .size(40.dp)
            .semantics {
                contentDescription = name
                this.selected = selected
            }
            .clip(CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .border(if (selected) 3.dp else 1.dp, if (selected) ring else outline, CircleShape)
            .padding(if (selected) 5.dp else 1.dp)
            .background(Color(color), CircleShape),
    )
}

/** A custom color: saturation and brightness in the square, hue in the bar, the result below it */
@Composable
private fun ColorDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    val color = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value))
    val square = @Composable { modifier: Modifier ->
        val pure = Color.hsv(hue, 1f, 1f)
        Canvas(
            modifier
                .height(180.dp)
                .clip(RoundedCornerShape(8.dp))
                .pointerInput(Unit) {
                    fun at(o: Offset) {
                        saturation = (o.x / size.width).coerceIn(0f, 1f)
                        value = 1f - (o.y / size.height).coerceIn(0f, 1f)
                    }
                    detectTapGestures { at(it) }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        saturation = (change.position.x / size.width).coerceIn(0f, 1f)
                        value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                    }
                },
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val center = Offset(saturation * size.width, (1f - value) * size.height)
            drawCircle(Color.White, 10.dp.toPx(), center, style = Stroke(3.dp.toPx()))
            drawCircle(Color.Black, 12.dp.toPx(), center, style = Stroke(1.dp.toPx()))
        }
    }
    val bars = @Composable { modifier: Modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .pointerInput(Unit) { detectTapGestures { hue = (it.x / size.width).coerceIn(0f, 1f) * 360f } }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ -> hue = (change.position.x / size.width).coerceIn(0f, 1f) * 360f }
                    },
            ) {
                drawRect(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }))
                val x = hue / 360f * size.width
                drawCircle(Color.White, size.height / 2 - 2.dp.toPx(), Offset(x, size.height / 2), style = Stroke(3.dp.toPx()))
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(color)),
            )
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.custom_color)) },
        text = {
            BoxWithConstraints {
                // A phone held sideways has no room for the bars below the square
                if (maxHeight < 280.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        square(Modifier.weight(1f))
                        bars(Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        square(Modifier.fillMaxWidth())
                        bars(Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(Color(color).toArgb()) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
