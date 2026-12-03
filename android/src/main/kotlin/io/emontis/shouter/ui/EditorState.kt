package io.emontis.shouter.ui

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import io.emontis.shouter.Draft
import io.emontis.shouter.Entry
import io.emontis.shouter.Item
import io.emontis.shouter.Language
import io.emontis.shouter.Step
import io.emontis.shouter.fit.Fitter
import kotlinx.serialization.json.Json

/**
 * An entry being edited: Save writes the editor's content to it, and both Save and Cancel bring
 * the editor back to [previous], what it held before. It lives with the activity's saved state,
 * not in the app's data: a restart from scratch starts no session.
 */
data class Editing(val entryId: String, val previous: Draft) {
    companion object {
        val Saver: Saver<Editing?, Any> = listSaver(
            save = { it?.let { listOf(it.entryId, Json.encodeToString(Draft.serializer(), it.previous)) } ?: emptyList() },
            restore = { if (it.isEmpty()) null else Editing(it[0], Json.decodeFromString(Draft.serializer(), it[1])) },
        )
    }
}

/** The editor's content while it is edited: one step, or the steps of a sequence */
class EditorState(draft: Draft, editingState: MutableState<Editing?>) {
    /**
     * One step being edited: a sketch, or else the text field's content. Reading [text] in a
     * snapshot observes it, as the draft's saving does. The text stays while a sketch sits over it,
     * so taking the sketch away brings it back.
     */
    class Cell(val id: Long, text: String, sketch: Step.Sketch?) {
        val state = TextFieldState(text)
        var sketch by mutableStateOf(sketch)
        val text: String get() = state.text.toString()

        /** The step as the draft keeps it, text untrimmed */
        fun toStep(): Step = sketch ?: Step.Text(text)

        /** The step as it is shown or saved; null when there is nothing: a blank text, an empty sketch */
        fun step(): Step? = sketch?.takeIf { it.strokes.isNotEmpty() } ?: text.trim().takeIf { it.isNotEmpty() }?.let { Step.Text(it) }
    }

    private var nextId = 0L
    var sequence by mutableStateOf(false)
    val cells = mutableStateListOf<Cell>()
    var language by mutableStateOf(Language.AUTO)

    /** The session while an entry is edited, null otherwise */
    var editing by editingState
        private set

    /** The cell last focused: the one a break point goes into */
    var current by mutableIntStateOf(0)

    /** What AUTO resolves to for the editor's item, shown on the language chip */
    var resolved by mutableStateOf<Language?>(null)

    init {
        load(draft)
    }

    fun load(draft: Draft) {
        sequence = draft.sequence
        cells.clear()
        cells.addAll(draft.steps.ifEmpty { listOf(Step.Text("")) }.map { cell(it) })
        language = draft.language
        current = 0
    }

    fun load(item: Item) = load(Draft(sequence = item.isSequence, steps = item.steps, language = item.language))

    fun toDraft() = Draft(sequence, cells.map { it.toStep() }, language)

    /** Loads [entry] to edit it; what the editor held before any session comes back when the session ends */
    fun startEditing(entry: Entry) {
        editing = Editing(entry.id, editing?.previous ?: toDraft())
        load(entry.item)
    }

    /** Ends the session, saved or not, and brings back what the editor held before it */
    fun stopEditing() {
        editing?.let { load(it.previous) }
        editing = null
    }

    /** What showing or saving takes: the steps that are something; null when none is */
    fun item(keyboardLanguage: String?): Item? {
        val steps = (if (sequence) cells else listOf(cells.first())).mapNotNull { it.step() }
        return if (steps.isEmpty()) null else Item(steps, language, keyboardLanguage)
    }

    /** The cell a break point or a sketch goes into, and whose buttons show under the fields */
    val currentCell: Cell get() = cells[if (sequence) current.coerceIn(cells.indices) else 0]

    /**
     * To a single step the texts join one per line; a lone sketch stays as it is. To a sequence the
     * step becomes the first one.
     */
    fun changeSequence(on: Boolean) {
        if (on == sequence) return
        if (!on) {
            val joined = cells.filter { it.sketch == null }.map { it.text.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
            val sketch = cells.firstOrNull { it.sketch?.strokes?.isNotEmpty() == true }?.sketch
            cells.clear()
            cells.add(if (joined.isEmpty() && sketch != null) cell(sketch) else cell(Step.Text(joined)))
        }
        sequence = on
        current = 0
    }

    /** A blank text cell, or one with [sketch], at the end */
    fun addCell(sketch: Step.Sketch? = null) {
        cells.add(Cell(nextId++, "", sketch))
        current = cells.lastIndex
    }

    fun removeCell(index: Int) {
        if (cells.size <= 1) {
            cells[0].state.clearText()
            cells[0].sketch = null
        } else {
            cells.removeAt(index)
        }
        current = current.coerceAtMost(cells.lastIndex)
    }

    fun moveCell(index: Int, by: Int) {
        val to = index + by
        if (to !in cells.indices) return
        cells.add(to, cells.removeAt(index))
        current = to
    }

    /** Gives cell [index] a sketch, or with null its text back */
    fun setSketch(index: Int, sketch: Step.Sketch?) {
        cells.getOrNull(index)?.sketch = sketch
    }

    /** Puts a soft hyphen at the cursor of the current text: an allowed break, with a hyphen shown there */
    fun insertBreakPoint() {
        val cell = currentCell.takeIf { it.sketch == null } ?: return
        cell.state.edit {
            val start = selection.min
            replace(start, selection.max, Fitter.SOFT_HYPHEN.toString())
            selection = TextRange(start + 1)
        }
    }

    private fun cell(step: Step) = when (step) {
        is Step.Text -> Cell(nextId++, step.text, null)
        is Step.Sketch -> Cell(nextId++, "", step)
    }
}

/** Soft hyphens are invisible; in the editor they show as a hyphenation point, one character for one */
val ShowBreakPoints = OutputTransformation {
    for (i in 0 until length) {
        if (charAt(i) == Fitter.SOFT_HYPHEN) replace(i, i + 1, "\u2027")
    }
}
