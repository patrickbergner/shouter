package io.emontis.shouter.ui

import androidx.compose.ui.text.TextRange
import io.emontis.shouter.Draft
import io.emontis.shouter.Entry
import io.emontis.shouter.Item
import io.emontis.shouter.Step
import io.emontis.shouter.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorStateTest {
    private val sketch = Step.Sketch(2f, listOf(Stroke(0.012f, listOf(0.1f, 0.1f, 0.5f, 0.5f))))
    private val blank = Step.Sketch(2f, emptyList())

    private fun editor(vararg steps: Step, sequence: Boolean = steps.size > 1) = EditorState(Draft(sequence, steps.toList()), null)
    private fun editor(vararg texts: String) = editor(*texts.map { Step.Text(it) }.toTypedArray())

    /** The steps in short: texts with ~ for a soft hyphen, sketches as # */
    private fun EditorState.steps() = cells.map { cell -> if (cell.sketch != null) "#" else cell.text.replace('\u00AD', '~') }

    @Test
    fun `the current step stays the one with the cursor when steps move or go`() {
        val moved = editor("a", "b", "c").apply { current = 1; moveCell(1, -1); insertBreakPoint() }
        assertEquals(listOf("b~", "a", "c"), moved.steps())
        val passed = editor("a", "b", "c").apply { current = 1; moveCell(0, 1); insertBreakPoint() }
        assertEquals(listOf("b~", "a", "c"), passed.steps())
        val removed = editor("a", "b", "c").apply { current = 1; removeCell(0); insertBreakPoint() }
        assertEquals(listOf("b~", "c"), removed.steps())
        val last = editor("a", "b").apply { current = 1; removeCell(1); insertBreakPoint() }
        assertEquals(listOf("a~"), last.steps())
    }

    @Test
    fun `a break point goes in at the cursor and leaves a selection alone`() {
        val editor = editor("Haustür")
        editor.cells[0].state.edit { selection = TextRange(0, 4) }
        editor.insertBreakPoint()
        assertEquals(listOf("Haus~tür"), editor.steps())
        assertEquals(TextRange(5), editor.cells[0].state.selection)
    }

    @Test
    fun `break points alone are nothing to show`() {
        assertNull(editor("").apply { insertBreakPoint() }.item(null))
        assertNull(editor(" \u00AD \u00AD").item(null))
    }

    @Test
    fun `a sequence turned into a text and back is the same as before`() {
        val editor = editor(Step.Text("a"), sketch, Step.Text("b\nc"), Step.Text(""))
        editor.changeSequence(false)
        assertEquals(Item(listOf(Step.Text("a\nb\nc"))), editor.item(null))
        // Also when the app restarts in between
        val again = EditorState(editor.toDraft(), null)
        for (e in listOf(editor, again)) {
            e.changeSequence(true)
            assertEquals(listOf("a", "#", "b\nc", ""), e.steps())
        }
    }

    @Test
    fun `a text changed meanwhile starts the sequence, and the sketches follow`() {
        val editor = editor(Step.Text("a"), sketch, Step.Text("b"))
        editor.changeSequence(false)
        editor.cells[0].state.edit { append("!") }
        editor.changeSequence(true)
        assertEquals(listOf("a\nb!", "#"), editor.steps())

        // The one sketch was the single step and was drawn over: it does not come twice
        val drawn = editor(sketch, Step.Text(""))
        drawn.changeSequence(false)
        assertEquals(sketch, drawn.cells[0].sketch)
        drawn.cells[0].sketch = sketch.copy(aspect = 3f)
        drawn.changeSequence(true)
        assertEquals(listOf<Step>(sketch.copy(aspect = 3f)), drawn.cells.map { it.toStep() })
    }

    @Test
    fun `a single text becomes the first step, and an empty sketch alone a text`() {
        assertEquals(listOf("a"), editor("a").apply { changeSequence(true) }.steps())
        assertEquals(listOf(""), editor(blank, sequence = true).apply { changeSequence(false) }.steps())
    }

    @Test
    fun `the text under a sketch comes back, after a restart too`() {
        val editor = editor("typed").apply { cells[0].sketch = sketch }
        assertEquals(Item(listOf(sketch)), editor.item(null))
        val again = EditorState(editor.toDraft(), null)
        assertEquals(sketch, again.cells[0].sketch)
        again.cells[0].sketch = null
        assertEquals(listOf("typed"), again.steps())
    }

    @Test
    fun `a session ends with what the editor held before the first one, and can be gone back to`() {
        val editor = editor("mine")
        editor.startEditing(Entry("1", Item(listOf(Step.Text("one")))))
        editor.cells[0].state.edit { append(" more") }
        val session = editor.editing!!
        val draft = editor.toDraft()
        editor.startEditing(Entry("2", Item(listOf(Step.Text("two")))))
        assertEquals("2", editor.editing!!.entryId)
        editor.resumeEditing(session, draft)
        assertEquals("1", editor.editing!!.entryId)
        assertEquals(listOf("one more"), editor.steps())
        editor.stopEditing()
        assertNull(editor.editing)
        assertEquals(listOf("mine"), editor.steps())
    }
}
