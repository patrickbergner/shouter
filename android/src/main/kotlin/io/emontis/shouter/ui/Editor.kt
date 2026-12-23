package io.emontis.shouter.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.emontis.shouter.Contrast
import io.emontis.shouter.Language
import io.emontis.shouter.Languages
import io.emontis.shouter.R
import io.emontis.shouter.Settings
import io.emontis.shouter.Step
import io.emontis.shouter.sketch.SketchActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A sketch cell made before it is drawn: shown empty until the drawing screen fills it */
private val BlankSketch = Step.Sketch(16f / 9f, emptyList())

private val TextKeyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)

/** A longer text scrolls inside its field; without a limit, a pasted one could grow taller than Compose can lay out */
private val TextLines = TextFieldLineLimits.MultiLine(maxHeightInLines = 10)

/** The step or sequence, its language, what to do with it, and the colors */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor(
    editor: EditorState,
    /** The label of the entry being edited, null outside a session */
    editingLabel: String?,
    /** Whether the editor's item is a pinned entry already */
    pinned: Boolean,
    foreground: Int,
    background: Int,
    settings: Settings,
    onColors: (foreground: Int, background: Int) -> Unit,
    onShow: () -> Unit,
    onPin: () -> Unit,
    onExport: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    /** A drawing was closed without keeping it; restore keeps it after all */
    onDiscard: (restore: () -> Unit) -> Unit,
) {
    val hasContent = editor.item(null) != null

    // The drawing screen draws for one cell at a time; its index outlives the activity, the screen does too
    var sketching by rememberSaveable { mutableIntStateOf(-1) }
    val drawing = rememberLauncherForActivityResult(SketchActivity.Draw()) { drawn ->
        val cell = editor.cells.getOrNull(sketching)
        val sketch = drawn.sketch
        if (cell != null && sketch != null && sketch.strokes.isNotEmpty() && sketch != cell.sketch) {
            if (drawn.done) cell.sketch = sketch else onDiscard { cell.sketch = sketch }
        }
    }
    fun openSketch(index: Int) {
        sketching = index
        drawing.launch(editor.cells[index].sketch?.takeIf { it.strokes.isNotEmpty() })
    }

    // Lighter than a card's default, so the tonal buttons inside stand out from it in light mode too
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (editingLabel != null) {
                Text(
                    stringResource(R.string.editing_entry, editingLabel),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            ConnectedChoice(
                options = listOf(false to stringResource(R.string.mode_single), true to stringResource(R.string.mode_sequence)),
                selected = editor.sequence,
                onSelect = editor::changeSequence,
            )

            if (editor.sequence) {
                editor.cells.forEachIndexed { index, cell ->
                    // The key keeps the cursor with its text when the steps move
                    key(cell.id) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val sketch = cell.sketch
                            if (sketch != null) {
                                SketchField(sketch, foreground, background, Modifier.weight(1f).height(72.dp), onEdit = { openSketch(index) })
                            } else {
                                OutlinedTextField(
                                    state = cell.state,
                                    modifier = Modifier
                                        .weight(1f)
                                        .onFocusChanged { if (it.isFocused) editor.current = index },
                                    label = { Text(stringResource(R.string.step_label, index + 1)) },
                                    outputTransformation = ShowBreakPoints,
                                    keyboardOptions = TextKeyboard,
                                    lineLimits = TextLines,
                                )
                            }
                            Column {
                                IconButton(onClick = { editor.moveCell(index, -1) }, enabled = index > 0, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Up, stringResource(R.string.move_up))
                                }
                                IconButton(onClick = { editor.moveCell(index, 1) }, enabled = index < editor.cells.lastIndex, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Down, stringResource(R.string.move_down))
                                }
                            }
                            IconButton(onClick = { editor.removeCell(index) }) { Icon(Icons.Delete, stringResource(R.string.remove_step)) }
                        }
                    }
                }
                FlowRow {
                    TextButton(onClick = { editor.addCell() }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                        IconLabel(Icons.Add, stringResource(R.string.add_step))
                    }
                    TextButton(onClick = { editor.addCell(BlankSketch); openSketch(editor.cells.lastIndex) }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                        IconLabel(Icons.Edit, stringResource(R.string.add_sketch))
                    }
                }
            } else {
                val cell = editor.cells.first()
                val sketch = cell.sketch
                if (sketch != null) {
                    SketchField(sketch, foreground, background, Modifier.fillMaxWidth().aspectRatio(sketch.aspect.coerceIn(1f, 2.5f)), onEdit = { openSketch(0) })
                } else {
                    OutlinedTextField(
                        state = cell.state,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp)
                            .onFocusChanged { if (it.isFocused) editor.current = 0 },
                        placeholder = { Text(stringResource(R.string.text_hint)) },
                        outputTransformation = ShowBreakPoints,
                        keyboardOptions = TextKeyboard,
                        lineLimits = TextLines,
                        textStyle = MaterialTheme.typography.titleLarge,
                    )
                }
            }

            // What applies to the current cell: a text is hyphenated, a sketch is drawn; buttons that do not fit move to the next line
            val current = editor.currentCell
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                if (current.sketch == null) {
                    LanguageChip(editor, settings)
                    TextButton(onClick = { editor.insertBreakPoint() }) { Text(stringResource(R.string.break_point)) }
                    if (!editor.sequence) {
                        TextButton(onClick = { openSketch(0) }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                            IconLabel(Icons.Edit, stringResource(R.string.sketch_instead))
                        }
                    }
                } else {
                    TextButton(onClick = { openSketch(editor.cells.indexOf(current)) }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                        IconLabel(Icons.Edit, stringResource(R.string.edit_sketch))
                    }
                    if (!editor.sequence) {
                        TextButton(onClick = { current.sketch = null }) { Text(stringResource(R.string.text_instead)) }
                    }
                }
            }

            // Showing is the main action; the others are tonal, one step less prominent
            ActionRow(spacing = 8.dp) {
                Button(onClick = onShow, enabled = hasContent, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                    IconLabel(Icons.Play, stringResource(R.string.show))
                }
                if (editingLabel != null) {
                    FilledTonalButton(onClick = onSave, enabled = hasContent) { Text(stringResource(R.string.save)) }
                    TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                } else {
                    FilledTonalButton(onClick = onPin, enabled = hasContent && !pinned, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                        IconLabel(Icons.Pin, stringResource(if (pinned) R.string.pinned_already else R.string.pin))
                    }
                }
                FilledTonalButton(onClick = onExport, enabled = hasContent, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                    IconLabel(Icons.Share, stringResource(R.string.export))
                }
            }

            SwatchRow(stringResource(R.string.text_color), foreground) { onColors(it, background) }
            SwatchRow(stringResource(R.string.background_color), background) { onColors(foreground, it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onColors(background, foreground) }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                    IconLabel(Icons.Swap, stringResource(R.string.swap_colors))
                }
                if (Contrast.ratio(foreground, background) < Contrast.MINIMUM) {
                    Text(stringResource(R.string.low_contrast), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/**
 * Buttons across the full width in equally wide lines. All on one line if the row is at least [oneLineFrom] wide and each
 * fits at an equal share; otherwise the first, the main action, takes a line of its own and the others share the lines
 * below, as many to a line as fit. The minimum keeps a phone held upright on that layout in every language, so the
 * main action is always the big one there.
 */
@Composable
private fun ActionRow(spacing: Dp, oneLineFrom: Dp = 480.dp, content: @Composable () -> Unit) {
    Layout(content) { measurables, constraints ->
        val width = constraints.maxWidth
        val gap = spacing.roundToPx()
        val needed = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        fun fits(line: List<Int>) = line.maxOf { needed[it] } * line.size + gap * (line.size - 1) <= width

        val all = measurables.indices.toList()
        val lines = if (all.isEmpty() || (width >= oneLineFrom.roundToPx() && fits(all))) {
            listOf(all)
        } else {
            val rest = mutableListOf<MutableList<Int>>()
            for (index in all.drop(1)) {
                val last = rest.lastOrNull()
                if (last != null && fits(last + index)) last += index else rest += mutableListOf(index)
            }
            listOf(listOf(0)) + rest
        }

        val placed = lines.filter { it.isNotEmpty() }.map { line ->
            val itemWidth = (width - gap * (line.size - 1)) / line.size
            line.map { measurables[it].measure(Constraints.fixedWidth(itemWidth).copy(maxHeight = constraints.maxHeight)) }
        }
        val heights = placed.map { line -> line.maxOf { it.height } }
        val height = heights.sum() + gap * (placed.size - 1).coerceAtLeast(0)
        layout(width, height) {
            var y = 0
            placed.forEachIndexed { row, line ->
                line.forEachIndexed { column, placeable ->
                    val x = column * (placeable.width + gap)
                    placeable.placeRelative(x, y + (heights[row] - placeable.height) / 2)
                }
                y += heights[row] + gap
            }
        }
    }
}

/** A button's icon and label, in Material's icon size and spacing for buttons */
@Composable
private fun IconLabel(icon: ImageVector, label: String) {
    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(label)
}

/** A sketch cell: the sketch in the chosen colors, which a tap opens for drawing */
@Composable
private fun SketchField(sketch: Step.Sketch, foreground: Int, background: Int, modifier: Modifier, onEdit: () -> Unit) {
    val label = stringResource(R.string.edit_sketch)
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(background))
            .clickable(onClickLabel = label, onClick = onEdit),
        contentAlignment = Alignment.Center,
    ) {
        if (sketch.strokes.isEmpty()) {
            Text(stringResource(R.string.sketch_empty), color = Color(foreground).copy(alpha = 0.5f), style = MaterialTheme.typography.bodyMedium)
        } else {
            SketchView(sketch, foreground, Modifier.fillMaxSize())
        }
    }
}

/** The item's language; on Auto it names what detection settles on once typing pauses. Moot without hyphenation, as in the settings. */
@Composable
private fun LanguageChip(editor: EditorState, settings: Settings) {
    val context = LocalContext.current
    val item = editor.item(null)
    LaunchedEffect(item, settings) {
        // Waits for typing to pause; a new key restarts the wait
        delay(250)
        val keyboard = Languages.keyboard(context)
        editor.resolved = withContext(Dispatchers.Default) {
            item?.takeIf { it.texts.isNotEmpty() }?.let { Languages.resolve(context, it.copy(keyboardLanguage = keyboard), settings) }
        }
    }
    var open by remember { mutableStateOf(false) }
    val german = stringResource(R.string.language_german)
    val english = stringResource(R.string.language_english)
    fun name(l: Language?) = when (l) { Language.GERMAN -> german; Language.ENGLISH -> english; else -> null }
    val label = if (editor.language == Language.AUTO) {
        name(editor.resolved)?.let { stringResource(R.string.language_auto_detected, it) } ?: stringResource(R.string.language_auto)
    } else name(editor.language)!!
    Box {
        FilterChip(selected = editor.language != Language.AUTO, onClick = { open = true }, label = { Text(label) }, enabled = settings.hyphenation)
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (l in Language.entries) {
                DropdownMenuItem(
                    text = { Text(name(l) ?: stringResource(R.string.language_auto)) },
                    onClick = { editor.language = l; open = false },
                )
            }
        }
    }
}
