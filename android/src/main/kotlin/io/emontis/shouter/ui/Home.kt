package io.emontis.shouter.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.emontis.shouter.Data
import io.emontis.shouter.Entry
import io.emontis.shouter.Item
import io.emontis.shouter.Languages
import io.emontis.shouter.R
import io.emontis.shouter.ShowActivity
import io.emontis.shouter.Step
import io.emontis.shouter.Store
import io.emontis.shouter.export.Export
import io.emontis.shouter.export.Format
import io.emontis.shouter.plain
import kotlinx.coroutines.launch
import java.io.File

/**
 * The pinned entries at the top, then the editor, then the recent entries. A tap on an entry shows
 * it and puts it into the editor; everything else about an entry is in its menu, the same for both.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(data: Data, editor: EditorState, onSettings: () -> Unit) {
    val context = LocalContext.current
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var naming by remember { mutableStateOf<Naming?>(null) }
    var exporting by remember { mutableStateOf<Item?>(null) }
    val removed = stringResource(R.string.removed)
    val discarded = stringResource(R.string.discarded)
    val undo = stringResource(R.string.undo)
    val share = stringResource(R.string.share)
    val shareFailed = stringResource(R.string.export_share_failed)
    val saved = stringResource(R.string.export_saved)
    val saveFailed = stringResource(R.string.export_save_failed)
    val sketch = stringResource(R.string.sketch)

    // The entry being edited went away: the session ends and the editor goes back to what it held
    val editingEntry = editor.editing?.let { data.entry(it.entryId) }
    LaunchedEffect(editor.editing, editingEntry) {
        if (editor.editing != null && editingEntry == null) editor.stopEditing()
    }

    fun show(item: Item) = context.startActivity(ShowActivity.intent(context, Store.record(item)))

    /** Says what just went away; Undo brings it back through [restore] */
    fun offerUndo(message: String, duration: SnackbarDuration, restore: () -> Unit) {
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            if (snackbar.showSnackbar(message, actionLabel = undo, duration = duration) == SnackbarResult.ActionPerformed) restore()
        }
    }

    /** Shows the entry; the editor takes it too, unless it is in a session or holds a text that is not in the list yet */
    fun open(entry: Entry) {
        show(entry.item)
        val held = editor.item(null)
        if (editor.editing != null || held?.sameAs(entry.item) == true) return
        if (held == null || data.entry(held) != null) editor.load(entry.item)
    }

    /** Starts a session for the entry, unless it is being edited already; changes to another entry that were not saved yet can be brought back */
    fun edit(entry: Entry) {
        val session = editor.editing
        if (session?.entryId != entry.id) {
            val draft = editor.toDraft()
            val changed = editingEntry != null && editor.item(null)?.sameAs(editingEntry.item) != true
            editor.startEditing(entry)
            if (session != null && changed) offerUndo(discarded, SnackbarDuration.Long) { editor.resumeEditing(session, draft) }
        }
        scope.launch { list.animateScrollToItem(EDITOR_INDEX) }
    }

    fun remove(entry: Entry) {
        val index = data.entries.indexOf(entry)
        Store.remove(entry.id)
        offerUndo(removed, SnackbarDuration.Short) { Store.restore(entry, index) }
    }

    val actions = EntryActions(
        show = ::open,
        edit = ::edit,
        pin = { naming = Naming.Pin(it.item) },
        unpin = { Store.unpin(it.id) },
        rename = { naming = Naming.Rename(it) },
        move = { entry, by -> Store.move(entry.id, by) },
        export = { exporting = it.item },
        remove = ::remove,
    )

    Scaffold(
        // Above the keyboard as a whole, so the field being typed into scrolls into view and a snackbar is not covered
        Modifier.background(MaterialTheme.colorScheme.background).imePadding(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = { IconButton(onClick = onSettings) { Icon(Icons.Settings, stringResource(R.string.settings)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = padding + PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "pinned") {
                Pinned(data.pinned, data.foreground, data.background, actions)
            }
            item(key = "editor") {
                val held = editor.item(null)
                Editor(
                    editor = editor,
                    editingLabel = editingEntry?.let { label(it, sketch) },
                    pinned = held != null && data.entry(held)?.pinned == true,
                    foreground = data.foreground,
                    background = data.background,
                    settings = data.settings,
                    onColors = { f, b -> Store.setColors(f, b) },
                    onShow = { editor.item(Languages.keyboard(context))?.let { show(it) } },
                    onPin = { editor.item(Languages.keyboard(context))?.let { naming = Naming.Pin(it) } },
                    onExport = { editor.item(Languages.keyboard(context))?.let { exporting = it } },
                    onSave = {
                        val session = editor.editing
                        val item = editor.item(Languages.keyboard(context))
                        if (session != null && item != null) {
                            Store.replaceItem(session.entryId, item)
                            editor.stopEditing()
                        }
                    },
                    onCancel = { editor.stopEditing() },
                    onDiscard = { restore -> offerUndo(discarded, SnackbarDuration.Long, restore) },
                )
            }
            item(key = "recent-title") {
                Text(stringResource(R.string.recent), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
            if (data.recent.isEmpty()) {
                item(key = "recent-empty") {
                    Text(stringResource(R.string.recent_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(data.recent, key = { it.id }) { entry ->
                RecentRow(entry, data.foreground, data.background, actions)
            }
        }
    }

    naming?.let { n ->
        NameDialog(
            title = stringResource(if (n is Naming.Pin) R.string.pin else R.string.rename),
            // Pinning again starts with the name the entry had when it was pinned before
            initial = when (n) {
                is Naming.Pin -> data.entry(n.item)
                is Naming.Rename -> n.entry
            }?.name.orEmpty(),
            onDismiss = { naming = null },
            onSave = { name ->
                when (n) {
                    is Naming.Pin -> Store.pin(n.item, name)
                    is Naming.Rename -> Store.rename(n.entry.id, name)
                }
                naming = null
            },
        )
    }

    // Saving: the user picks a file for a single text or sketch, a folder for the files of a sequence. They are rendered before
    // that, and their paths outlive the activity, which the system may restart while the picker is open.
    var saving by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    fun save(copy: suspend (List<File>) -> Boolean) {
        val files = saving.map(::File)
        scope.launch { snackbar.showSnackbar(if (files.isNotEmpty() && copy(files)) saved else saveFailed) }
    }
    val pickFile = rememberLauncherForActivityResult(CreateFile()) { uri ->
        if (uri != null) save { Export.saveFile(context, it.single(), uri) }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) save { Export.saveToFolder(context, it, uri) }
    }

    exporting?.let { item ->
        /** Renders the item's files and passes them on, or says [failure] */
        fun export(format: Format, solid: Boolean, failure: String, use: (List<File>) -> Unit) {
            exporting = null
            scope.launch {
                val files = Export.render(context, item, data.foreground, if (solid) data.background else null, format, data.settings)
                if (files != null) use(files) else snackbar.showSnackbar(failure)
            }
        }
        ExportDialog(
            onDismiss = { exporting = null },
            onShare = { format, solid -> export(format, solid, shareFailed) { Export.share(context, it, format, share) } },
            onSave = { format, solid ->
                export(format, solid, saveFailed) { files ->
                    saving = files.map { it.path }
                    if (item.isSequence) pickFolder.launch(null) else pickFile.launch(format.mime to files.single().name)
                }
            },
        )
    }
}

/** Asks where to save one file, given its type and the name to suggest */
private class CreateFile : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(input.first).putExtra(Intent.EXTRA_TITLE, input.second)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = if (resultCode == Activity.RESULT_OK) intent?.data else null
}

/** The editor's place in the list: after the pinned entries */
private const val EDITOR_INDEX = 1

private sealed interface Naming {
    data class Pin(val item: Item) : Naming
    data class Rename(val entry: Entry) : Naming
}

/** What the list does with an entry, the same from a pinned chip and a recent row */
@Immutable
private class EntryActions(
    val show: (Entry) -> Unit,
    val edit: (Entry) -> Unit,
    val pin: (Entry) -> Unit,
    val unpin: (Entry) -> Unit,
    val rename: (Entry) -> Unit,
    val move: (Entry, Int) -> Unit,
    val export: (Entry) -> Unit,
    val remove: (Entry) -> Unit,
)

/** An entry's label: its name if it is pinned, or else its first text, or [sketch] when it starts with one */
private fun label(entry: Entry, sketch: String): String = entry.name?.takeIf { entry.pinned } ?: when (val first = entry.item.steps.first()) {
    is Step.Text -> first.text.plain().replace('\n', ' ')
    is Step.Sketch -> sketch
}

/** A small picture of the sketch an entry starts with, in the colors it would show in */
@Composable
private fun Thumbnail(sketch: Step.Sketch, foreground: Int, background: Int, modifier: Modifier = Modifier) {
    SketchView(sketch, foreground, modifier.clip(RoundedCornerShape(6.dp)).background(Color(background)))
}

@Composable
private fun Pinned(entries: List<Entry>, foreground: Int, background: Int, actions: EntryActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.pinned), style = MaterialTheme.typography.titleMedium)
        if (entries.isEmpty()) {
            Text(stringResource(R.string.pinned_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.forEachIndexed { index, entry ->
                    key(entry.id) {
                        PinnedChip(entry, foreground, background, first = index == 0, last = index == entries.lastIndex, actions)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedChip(entry: Entry, foreground: Int, background: Int, first: Boolean, last: Boolean, actions: EntryActions) {
    var menu by remember { mutableStateOf(false) }
    val steps = entry.item.steps.size
    val sketch = entry.item.steps.first() as? Step.Sketch
    val shape = RoundedCornerShape(12.dp)
    Box {
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.clip(shape).combinedClickable(
                onClick = { actions.show(entry) },
                onLongClick = { menu = true },
                onLongClickLabel = stringResource(R.string.options),
            ),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 260.dp), verticalAlignment = Alignment.CenterVertically) {
                if (sketch != null) {
                    Thumbnail(sketch, foreground, background, Modifier.width(48.dp).height(28.dp))
                    Spacer(Modifier.width(12.dp))
                }
                Column {
                    Text(label(entry, stringResource(R.string.sketch)), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (steps > 1) {
                        Text(pluralStringResource(R.plurals.steps, steps, steps), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        EntryMenu(entry, expanded = menu, first = first, last = last, onDismiss = { menu = false }, actions = actions)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecentRow(entry: Entry, foreground: Int, background: Int, actions: EntryActions) {
    var menu by remember { mutableStateOf(false) }
    // Not rememberSwipeToDismissBoxState(): the list would keep its state for the entry, and Undo would bring the row back swiped away
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    val sketch = entry.item.steps.first() as? Step.Sketch
    SwipeToDismissBox(
        state = state,
        backgroundContent = {},
        onDismiss = { if (it != SwipeToDismissBoxValue.Settled) actions.remove(entry) },
    ) {
        Surface(shape = RoundedCornerShape(12.dp), tonalElevation = 1.dp, onClick = { actions.show(entry) }, modifier = Modifier.fillMaxWidth()) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                leadingContent = if (sketch != null) {
                    { Thumbnail(sketch, foreground, background, Modifier.width(64.dp).height(36.dp)) }
                } else null,
                supportingContent = if (entry.item.isSequence) {
                    { Text(pluralStringResource(R.plurals.steps, entry.item.steps.size, entry.item.steps.size)) }
                } else null,
                trailingContent = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.More, stringResource(R.string.options)) }
                        EntryMenu(entry, expanded = menu, first = false, last = false, onDismiss = { menu = false }, actions = actions)
                    }
                },
            ) {
                val text = when (val first = entry.item.steps.first()) {
                    is Step.Text -> first.text.plain()
                    is Step.Sketch -> stringResource(R.string.sketch)
                }
                Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The one menu for every entry; what does not apply to this one is left out */
@Composable
private fun EntryMenu(entry: Entry, expanded: Boolean, first: Boolean, last: Boolean, onDismiss: () -> Unit, actions: EntryActions) {
    fun then(action: () -> Unit): () -> Unit = { onDismiss(); action() }
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.edit)) },
            leadingIcon = { Icon(Icons.Edit, null) },
            onClick = then { actions.edit(entry) },
        )
        if (entry.pinned) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.unpin)) },
                leadingIcon = { Icon(Icons.Unpin, null) },
                onClick = then { actions.unpin(entry) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.rename)) },
                leadingIcon = { Icon(Icons.Rename, null) },
                onClick = then { actions.rename(entry) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.move_left)) },
                leadingIcon = { Icon(Icons.Left, null) },
                enabled = !first,
                onClick = then { actions.move(entry, -1) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.move_right)) },
                leadingIcon = { Icon(Icons.Right, null) },
                enabled = !last,
                onClick = then { actions.move(entry, 1) },
            )
        } else {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.pin)) },
                leadingIcon = { Icon(Icons.Pin, null) },
                onClick = then { actions.pin(entry) },
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.export)) },
            leadingIcon = { Icon(Icons.Share, null) },
            onClick = then { actions.export(entry) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.remove)) },
            leadingIcon = { Icon(Icons.Delete, null) },
            colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error),
            onClick = then { actions.remove(entry) },
        )
    }
}

/** How to export: as PNG or SVG, on the background color or on none; then shared, or saved to files */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportDialog(onDismiss: () -> Unit, onShare: (Format, solid: Boolean) -> Unit, onSave: (Format, solid: Boolean) -> Unit) {
    var format by remember { mutableStateOf(Format.PNG) }
    var solid by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.export_format), style = MaterialTheme.typography.labelLarge)
                ConnectedChoice(Format.entries.map { it to it.name }, format) { format = it }
                Text(stringResource(R.string.export_background), style = MaterialTheme.typography.labelLarge)
                ConnectedChoice(
                    options = listOf(true to stringResource(R.string.background_solid), false to stringResource(R.string.background_transparent)),
                    selected = solid,
                ) { solid = it }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { onSave(format, solid) }) { Text(stringResource(R.string.save)) }
                TextButton(onClick = { onShare(format, solid) }) { Text(stringResource(R.string.share)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.entry_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(name) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
