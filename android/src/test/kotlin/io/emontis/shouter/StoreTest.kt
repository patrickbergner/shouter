package io.emontis.shouter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreTest {
    private fun item(vararg steps: String, language: Language = Language.AUTO) = Item(steps.map { Step.Text(it) }, language)

    private fun texts(data: Data) = data.entries.map { (it.item.steps.first() as Step.Text).text }

    @Test
    fun `recording puts a text on top of the recent ones once`() {
        val data = Data().record(item("a")).record(item("b")).record(item("a"))
        assertEquals(listOf("a", "b"), texts(data))
        // The same text in another language is another entry
        assertEquals(listOf("a", "a", "b"), texts(data.record(item("a", language = Language.GERMAN))))
    }

    @Test
    fun `recording a pinned text changes nothing`() {
        val data = Data().pin(item("a"), null).record(item("b"))
        assertSame(data, data.record(item("a")))
    }

    @Test
    fun `recording a pinned text leaves it in its place, with the keyboard's language of this time`() {
        val data = Data().pin(item("a"), "A").pin(item("b"), null).record(item("c"))
        val after = data.record(item("a").copy(keyboardLanguage = "de"))
        assertEquals(listOf("a", "b", "c"), texts(after))
        assertEquals("A", after.entries.first().name)
        assertEquals("de", after.entries.first().item.keyboardLanguage)
    }

    @Test
    fun `pinning moves a recent entry to the end of the pinned ones and keeps its id`() {
        val before = Data().pin(item("p"), "P").record(item("a")).record(item("b"))
        val id = before.entry(item("a"))!!.id
        val after = before.pin(item("a"), " Named ")
        assertEquals(listOf("p", "a", "b"), texts(after))
        assertEquals(listOf(true, true, false), after.entries.map { it.pinned })
        assertEquals("Named", after.entry(id)!!.name)
        assertEquals(id, after.entry(item("a"))!!.id)
    }

    @Test
    fun `pinning a new text adds it pinned, with a blank name as none`() {
        val data = Data().record(item("a")).pin(item("new"), "  ")
        assertEquals(listOf("new", "a"), texts(data))
        assertNull(data.entry(item("new"))!!.name)
        assertTrue(data.entry(item("new"))!!.pinned)
    }

    @Test
    fun `unpinning makes the entry the newest recent one and keeps the name`() {
        val data = Data().pin(item("p1"), "one").pin(item("p2"), "two").record(item("a"))
        val after = data.unpin(data.entry(item("p1"))!!.id)
        assertEquals(listOf("p2", "p1", "a"), texts(after))
        assertEquals(listOf(true, false, false), after.entries.map { it.pinned })
        assertEquals("one", after.entry(item("p1"))!!.name)
    }

    @Test
    fun `moving works among the pinned only and stops at the ends`() {
        val data = Data().pin(item("p1"), null).pin(item("p2"), null).record(item("a"))
        val p2 = data.entry(item("p2"))!!.id
        assertEquals(listOf("p2", "p1", "a"), texts(data.move(p2, -1)))
        assertSame(data, data.move(p2, 1))
        assertSame(data, data.move(data.entry(item("a"))!!.id, -1))
    }

    @Test
    fun `removing and restoring brings an entry back where it was`() {
        val data = Data().pin(item("p1"), null).pin(item("p2"), null).record(item("b")).record(item("a"))
        for (text in listOf("p1", "p2", "a", "b")) {
            val entry = data.entry(item(text))!!
            val index = data.entries.indexOf(entry)
            val removed = data.remove(entry.id)
            assertFalse(removed.entries.any { it.id == entry.id })
            assertEquals(data, removed.restore(entry, index))
        }
    }

    @Test
    fun `restoring keeps pinned before recent even with a stale index`() {
        val data = Data().pin(item("p"), null).record(item("a"))
        val pinned = data.entry(item("p"))!!
        val recent = data.entry(item("a"))!!
        assertEquals(listOf("p", "a"), texts(data.remove(pinned.id).restore(pinned, 5)))
        assertEquals(listOf("p", "a"), texts(data.remove(recent.id).restore(recent, 0)))
    }

    @Test
    fun `restoring an entry whose text was shown again meanwhile makes no second one`() {
        val pinned = Data().pin(item("p"), "P").record(item("a"))
        val p = pinned.entry(item("p"))!!
        val restored = pinned.remove(p.id).record(item("p")).restore(p, 0)
        assertEquals(listOf("p", "a"), texts(restored))
        assertEquals(p, restored.entries.first())

        val recent = Data().record(item("b")).record(item("a"))
        val shown = recent.remove(recent.entry(item("b"))!!.id).record(item("b"))
        assertEquals(shown, shown.restore(recent.entry(item("b"))!!, 1))
    }

    @Test
    fun `replacing an item drops another entry with the new text`() {
        val data = Data().pin(item("p"), "P").record(item("p edited")).record(item("other"))
        val after = data.replaceItem(data.entry(item("p"))!!.id, item("p edited"))
        assertEquals(listOf("p edited", "other"), texts(after))
        assertEquals("P", after.entries.first().name)
        assertTrue(after.entries.first().pinned)
    }

    @Test
    fun `a recent entry edited to a pinned text gives way to the pinned one`() {
        val data = Data().pin(item("Thanks!"), "Polite").record(item("Thanks")).record(item("other"))
        val after = data.replaceItem(data.entry(item("Thanks"))!!.id, item("Thanks!"))
        assertEquals(listOf("Thanks!", "other"), texts(after))
        assertEquals(data.entries.first(), after.entries.first())
    }

    @Test
    fun `of two pinned entries with the same text the edited one stays, and a name does`() {
        val data = Data().pin(item("a"), null).pin(item("b"), "B").pin(item("c"), "C")
        val named = data.replaceItem(data.entry(item("a"))!!.id, item("b"))
        assertEquals(listOf("b", "c"), texts(named))
        assertEquals("B", named.entries.first().name)
        val own = data.replaceItem(data.entry(item("c"))!!.id, item("b"))
        assertEquals(listOf("a", "b"), texts(own))
        assertEquals("C", own.entries.last().name)
    }

    @Test
    fun `clearing the recent entries keeps the pinned ones`() {
        val data = Data().pin(item("p"), null).record(item("a")).clearRecent()
        assertEquals(listOf("p"), texts(data))
    }

    @Test
    fun `the recent entries are limited, the pinned ones are not`() {
        var data = Data()
        for (i in 1..Data.RECENT_LIMIT + 5) data = data.record(item("r$i"))
        for (i in 1..3) data = data.pin(item("p$i"), null)
        assertEquals(Data.RECENT_LIMIT, data.recent.size)
        assertEquals("r${Data.RECENT_LIMIT + 5}", texts(data).drop(3).first())
        assertEquals(3, data.pinned.size)
    }

    @Test
    fun `a sketch entry is kept once too, and survives the JSON`() {
        val sketch = Step.Sketch(2f, listOf(Stroke(0.012f, listOf(0.1f, 0.2f, 0.3f, 0.4f))))
        val data = Data().record(Item(listOf(sketch))).record(item("a")).record(Item(listOf(sketch)))
        assertEquals(2, data.entries.size)
        assertEquals(sketch, data.entries.first().item.steps.first())
        assertEquals(data, Data.decode(data.encode()))
    }

    @Test
    fun `a draft, an editing session and a sketch being drawn survive the JSON`() {
        val sketch = Step.Sketch(2f, listOf(Stroke(0.012f, listOf(0.1f, 0.2f))))
        val draft = Draft(steps = listOf(sketch), covered = mapOf(0 to "typed before"))
        val data = Data(draft = draft, editing = Editing("id", Draft(steps = listOf(Step.Text("held")))), sketch = sketch)
        assertEquals(data, Data.decode(data.encode()))
    }

    @Test
    fun `a value that is unknown or means nothing becomes the default instead of costing the file`() {
        val data = Data.decode(
            """{"entries": [{"id": "1", "pinned": true, "item": {"steps": [{"type": "text", "text": "a"}], "language": "KLINGON"}}],
                "settings": {"appearance": "SEPIA", "fallbackLanguage": "AUTO"}}""",
        )
        assertEquals(listOf("a"), texts(data))
        assertEquals(Language.AUTO, data.entries.first().item.language)
        assertEquals(Settings(), data.settings)
    }
}
