package io.emontis.shouter.ui

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import io.emontis.shouter.Draft
import io.emontis.shouter.Editing
import io.emontis.shouter.Entry
import io.emontis.shouter.Item
import io.emontis.shouter.Language
import io.emontis.shouter.Step
import io.emontis.shouter.fit.Fitter
import io.emontis.shouter.plain

/** The editor's content while it is edited: one step, or the steps of a sequence */
class EditorState(draft: Draft, editing: Editing?) {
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

        /** The step as it is shown or saved; null when there is nothing to see: a text that is blank or has only break points, an empty sketch */
        fun step(): Step? = sketch?.takeIf { it.strokes.isNotEmpty() } ?: text.trim().takeIf { it.plain().isNotBlank() }?.let { Step.Text(it) }
    }

    private var nextId = 0L
    var sequence by mutableStateOf(false)

    /** The cells, one per step. Outside a sequence only the first is in use; see [changeSequence] for any others. */
    val cells = mutableStateListOf<Cell>()
    var language by mutableStateOf(Language.AUTO)

    /** The session while an entry is edited, null otherwise */
    var editing by mutableStateOf(editing)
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
        cells.addAll(draft.steps.ifEmpty { listOf(Step.Text("")) }.mapIndexed { index, step -> cell(step, draft.covered[index]) })
        language = draft.language
        current = 0
    }

    fun load(item: Item) = load(Draft(sequence = item.isSequence, steps = item.steps, language = item.language))

    fun toDraft() = Draft(
        sequence, cells.map { it.toStep() }, language,
        covered = cells.withIndex().filter { (_, cell) -> cell.sketch != null && cell.text.isNotEmpty() }.associate { (index, cell) -> index to cell.text },
    )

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

    /** Goes back to a session that another entry's took over from, with [draft], its changes that were not saved */
    fun resumeEditing(session: Editing, draft: Draft) {
        editing = session
        load(draft)
    }

    /** What showing or saving takes: the steps that are something; null when none is */
    fun item(keyboardLanguage: String?): Item? {
        val steps = (if (sequence) cells else listOf(cells.first())).mapNotNull { it.step() }
        return if (steps.isEmpty()) null else Item(steps, language, keyboardLanguage)
    }

    /** The cell a break point or a sketch goes into, and whose buttons show under the fields */
    val currentCell: Cell get() = cells[if (sequence) current.coerceIn(cells.indices) else 0]

    /**
     * To a single step the texts join one per line; without any, the first sketch is taken. The sequence itself stays behind
     * that step, out of sight, so nothing of it is lost: changing back brings it back, unless the step was changed meanwhile.
     * Then the step becomes the first one of a new sequence, followed by the sketches there was no place for in it.
     */
    fun changeSequence(on: Boolean) {
        if (on == sequence) return
        if (on) {
            val behind = cells.drop(1)
            val joined = joined(behind)
            if (behind.isNotEmpty() && cells[0].toStep() == joined) {
                cells.removeAt(0)
            } else {
                cells.removeRange(1, cells.size)
                cells.addAll(behind.filter { it.step() is Step.Sketch && it.sketch != joined })
            }
        } else if (cells.size > 1) {
            cells.add(0, cell(joined(cells)))
        } else if (cells[0].step() == null) {
            // A sketch not drawn yet: alone it would be an empty picture in place of the text field
            cells[0].sketch = null
        }
        sequence = on
        current = 0
    }

    /** The one step that [changeSequence] makes of a sequence */
    private fun joined(cells: List<Cell>): Step {
        val steps = cells.mapNotNull { it.step() }
        val texts = steps.filterIsInstance<Step.Text>()
        return if (texts.isEmpty()) steps.firstOrNull() ?: Step.Text("") else Step.Text(texts.joinToString("\n") { it.text })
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
            if (index < current) current--
        }
        current = current.coerceAtMost(cells.lastIndex)
    }

    /** Swaps cell [index] with the one [by] places on, -1 or 1; the current cell stays the one with the cursor */
    fun moveCell(index: Int, by: Int) {
        val to = index + by
        if (to !in cells.indices) return
        cells.add(to, cells.removeAt(index))
        current = when (current) {
            index -> to
            to -> index
            else -> current
        }
    }

    /** Puts a soft hyphen at the cursor of the current text, or behind what is selected: an allowed break, with a hyphen shown there */
    fun insertBreakPoint() {
        val cell = currentCell.takeIf { it.sketch == null } ?: return
        cell.state.edit {
            val at = selection.max
            replace(at, at, Fitter.SOFT_HYPHEN.toString())
            selection = TextRange(at + 1)
        }
    }

    /** A cell for [step], with the text that a sketch sits over */
    private fun cell(step: Step, covered: String? = null) = when (step) {
        is Step.Text -> Cell(nextId++, step.text, null)
        is Step.Sketch -> Cell(nextId++, covered.orEmpty(), step)
    }
}

/** Soft hyphens are invisible; in the editor they show as a hyphenation point, one character for one */
val ShowBreakPoints = OutputTransformation {
    for (i in 0 until length) {
        if (charAt(i) == Fitter.SOFT_HYPHEN) replace(i, i + 1, "\u2027")
    }
}
