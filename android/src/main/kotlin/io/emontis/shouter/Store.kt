package io.emontis.shouter

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import io.emontis.shouter.fit.Fitter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** The one JSON form of the app's data: the file, the intents between the activities */
val AppJson = Json { ignoreUnknownKeys = true; encodeDefaults = false }

/** The language a text is hyphenated in; AUTO detects it when shown */
@Serializable
enum class Language { AUTO, GERMAN, ENGLISH }

/** One screen of an [Item]: a text set as big as it fits, or a sketch drawn by hand */
@Serializable
sealed interface Step {
    @Serializable
    @SerialName("text")
    data class Text(val text: String) : Step

    /**
     * Strokes in a frame of height 1 and width [aspect], the screen it was drawn on; shown fitted
     * into whatever screen it is on, centered, like a text is.
     */
    @Serializable
    @SerialName("sketch")
    data class Sketch(val aspect: Float, val strokes: List<Stroke>) : Step
}

/** One line drawn in one go: x, y pairs in the sketch's frame, and its width as a share of the frame's height */
@Serializable
data class Stroke(val width: Float, val points: List<Float>)

/**
 * What is shown: one step, or a sequence of steps tapped through. It carries no colors: those are
 * chosen in the main window and apply to whatever is shown.
 */
@Serializable
data class Item(
    val steps: List<Step>,
    val language: Language = Language.AUTO,
    /** The keyboard's language when the text was typed, AUTO's second guess after detection */
    val keyboardLanguage: String? = null,
) {
    val isSequence: Boolean get() = steps.size > 1

    /** The texts among the steps, what language detection and hyphenation see */
    val texts: List<String> get() = steps.filterIsInstance<Step.Text>().map { it.text }

    /** Same steps in the same language, whatever keyboard it was typed on */
    fun sameAs(other: Item) = steps == other.steps && language == other.language
}

/** A text as a label: without its soft hyphens */
fun String.plain(): String = replace(Fitter.SOFT_HYPHEN.toString(), "")

/**
 * An item in the main window's list. Pinned entries sit at the top in the user's order and show
 * with one tap; the others are the recent ones, newest first. No two entries have the same item.
 */
@Serializable
data class Entry(
    val id: String,
    val item: Item,
    val pinned: Boolean = false,
    /** Shown instead of the text while pinned; kept when unpinned so pinning again brings it back */
    val name: String? = null,
)

/** The editor's content, kept across restarts */
@Serializable
data class Draft(
    val sequence: Boolean = false,
    val steps: List<Step> = listOf(Step.Text("")),
    val language: Language = Language.AUTO,
)

/** Light or dark main window; AUTO follows the system. The full screen has its own colors either way. */
@Serializable
enum class Appearance { AUTO, LIGHT, DARK }

@Serializable
data class Settings(
    val appearance: Appearance = Appearance.AUTO,
    val fullBrightness: Boolean = false,
    val hyphenation: Boolean = true,
    /** AUTO's last resort when neither detection nor the keyboard tells: GERMAN or ENGLISH; null follows the app's language */
    val fallbackLanguage: Language? = null,
) {
    /** The same settings with nothing in them that means nothing: AUTO is no fallback */
    fun normalized(): Settings = if (fallbackLanguage == Language.AUTO) copy(fallbackLanguage = null) else this
}

@Serializable
data class Data(
    val foreground: Int = 0xFFFFFFFF.toInt(),
    val background: Int = 0xFF000000.toInt(),
    val draft: Draft = Draft(),
    /** Pinned entries first, in the user's order, then the recent ones, newest first */
    val entries: List<Entry> = emptyList(),
    val settings: Settings = Settings(),
) {
    val pinned: List<Entry> get() = entries.filter { it.pinned }
    val recent: List<Entry> get() = entries.filterNot { it.pinned }

    fun entry(id: String): Entry? = entries.firstOrNull { it.id == id }

    /** The entry with the same text as [item], whatever keyboard it was typed on */
    fun entry(item: Item): Entry? = entries.firstOrNull { it.item.sameAs(item) }

    private fun ordered(pinned: List<Entry>, recent: List<Entry>) = copy(entries = pinned + recent.take(RECENT_LIMIT))

    /** [item] goes to the top of the recent entries, unless it is pinned: then it is a tap away already and nothing changes */
    fun record(item: Item): Data {
        val existing = entry(item)
        if (existing?.pinned == true) return this
        val entry = existing?.copy(item = item) ?: Entry(newId(), item)
        return ordered(pinned, listOf(entry) + recent.filterNot { it.id == entry.id })
    }

    /** Pins the entry with [item]'s text, or a new one, at the end of the pinned entries, under [name] if given */
    fun pin(item: Item, name: String?): Data {
        val existing = entry(item)
        if (existing?.pinned == true) return this
        val entry = (existing ?: Entry(newId(), item)).copy(item = item, pinned = true, name = name.cleanName())
        return ordered(pinned + entry, recent.filterNot { it.id == entry.id })
    }

    /** The entry becomes the newest recent one */
    fun unpin(id: String): Data {
        val entry = entry(id)?.takeIf { it.pinned } ?: return this
        return ordered(pinned.filterNot { it.id == id }, listOf(entry.copy(pinned = false)) + recent)
    }

    fun rename(id: String, name: String?): Data = copy(entries = entries.map { if (it.id == id) it.copy(name = name.cleanName()) else it })

    /** Moves a pinned entry [by] places, -1 to the left, 1 to the right */
    fun move(id: String, by: Int): Data {
        val list = pinned.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + by
        if (from < 0 || to !in list.indices) return this
        return ordered(list.apply { add(to, removeAt(from)) }, recent)
    }

    fun remove(id: String): Data = copy(entries = entries.filterNot { it.id == id })

    /** Puts a removed entry back at [index], or as close to it as the order of pinned before recent allows */
    fun restore(entry: Entry, index: Int): Data {
        val without = remove(entry.id)
        val pinnedCount = without.pinned.size
        val at = if (entry.pinned) index.coerceIn(0, pinnedCount) else index.coerceIn(pinnedCount, without.entries.size)
        val list = without.entries.toMutableList().apply { add(at, entry) }
        return ordered(list.filter { it.pinned }, list.filterNot { it.pinned })
    }

    /** The entry [id] gets the edited [item]; any other entry that had that same text goes away */
    fun replaceItem(id: String, item: Item): Data = copy(
        entries = entries.filterNot { it.id != id && it.item.sameAs(item) }.map { if (it.id == id) it.copy(item = item) else it },
    )

    fun clearRecent(): Data = copy(entries = pinned)

    fun encode(): String = AppJson.encodeToString(serializer(), this)

    companion object {
        const val RECENT_LIMIT = 100

        fun decode(text: String): Data = AppJson.decodeFromString(serializer(), text)

        private fun newId() = UUID.randomUUID().toString()

        private fun String?.cleanName() = this?.trim()?.ifEmpty { null }
    }
}

/**
 * All of the app's data, in one JSON file in the app's files. It is small, so it is read once at
 * start and written whole after every change, the latest change only when they come quickly.
 */
object Store {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writes = Channel<Data>(Channel.CONFLATED)
    private lateinit var file: AtomicFile

    private val state = MutableStateFlow(Data())
    val data: StateFlow<Data> get() = state

    fun init(context: Context) {
        file = AtomicFile(File(context.filesDir, "shouter.json"))
        state.value = try {
            Data.decode(String(file.readFully(), Charsets.UTF_8))
        } catch (_: java.io.FileNotFoundException) {
            Data()
        } catch (e: Exception) {
            Log.e("Shouter", "Unreadable data, starting empty", e)
            Data()
        }
        scope.launch {
            for (data in writes) write(data)
        }
    }

    private fun write(data: Data) {
        val out = file.startWrite()
        try {
            out.write(data.encode().toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            Log.e("Shouter", "Could not save", e)
        }
    }

    fun update(change: (Data) -> Data) {
        state.update(change)
        writes.trySend(state.value)
    }

    fun setColors(foreground: Int, background: Int) = update { it.copy(foreground = foreground, background = background) }

    fun setDraft(draft: Draft) = update { it.copy(draft = draft) }

    fun setSettings(change: (Settings) -> Settings) = update { it.copy(settings = change(it.settings).normalized()) }

    fun record(item: Item) = update { it.record(item) }

    fun pin(item: Item, name: String?) = update { it.pin(item, name) }

    fun unpin(id: String) = update { it.unpin(id) }

    fun rename(id: String, name: String?) = update { it.rename(id, name) }

    fun move(id: String, by: Int) = update { it.move(id, by) }

    fun remove(id: String) = update { it.remove(id) }

    fun restore(entry: Entry, index: Int) = update { it.restore(entry, index) }

    fun replaceItem(id: String, item: Item) = update { it.replaceItem(id, item) }

    fun clearRecent() = update { it.clearRecent() }
}
