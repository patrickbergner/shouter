package io.emontis.shouter.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import io.emontis.shouter.Item
import io.emontis.shouter.Languages
import io.emontis.shouter.Settings
import io.emontis.shouter.Step
import io.emontis.shouter.fit.Geometry
import io.emontis.shouter.fit.Outlines
import io.emontis.shouter.fit.Typesetter
import io.emontis.shouter.plain
import io.emontis.shouter.sketch.SketchRenderer
import io.emontis.shouter.sketch.Strokes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

enum class Format(val extension: String, val mime: String) { PNG("png", "image/png"), SVG("svg", "image/svg+xml") }

/**
 * An item as image files, one per step, the size of the full screen and looking just like it: text
 * as glyph outlines in an SVG, so no font is needed to open it; a sketch as its strokes. They go to the share sheet or
 * into files the user picks.
 */
object Export {
    /** Renders the files into the app's cache and opens the share sheet with them; [background] null means transparent */
    suspend fun share(context: Context, item: Item, foreground: Int, background: Int?, format: Format, settings: Settings, title: String) {
        val files = withContext(Dispatchers.Default) { render(context, item, foreground, background, format, settings) }
        val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        intent.type = format.mime
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, title))
    }

    /** The name of each step's file: one per step, numbered in a sequence */
    fun names(item: Item, format: Format): List<String> =
        if (item.isSequence) item.steps.indices.map { "shouter-${it + 1}.${format.extension}" } else listOf("shouter.${format.extension}")

    /** Renders the one file of a single text or sketch into [target], a document the user picked; false if that failed */
    suspend fun saveFile(context: Context, item: Item, foreground: Int, background: Int?, format: Format, settings: Settings, target: Uri): Boolean =
        save(context, item, foreground, background, format, settings) { _, _ -> target }

    /**
     * Renders the files into [tree], a folder the user picked, under their usual names; the folder's provider adds a
     * number to a name already taken. False if that failed
     */
    suspend fun saveToFolder(context: Context, item: Item, foreground: Int, background: Int?, format: Format, settings: Settings, tree: Uri): Boolean {
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return save(context, item, foreground, background, format, settings) { name, mime ->
            DocumentsContract.createDocument(context.contentResolver, folder, mime, name)
        }
    }

    private suspend fun save(
        context: Context, item: Item, foreground: Int, background: Int?, format: Format, settings: Settings,
        target: (name: String, mime: String) -> Uri?,
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            for (file in render(context, item, foreground, background, format, settings)) {
                val uri = target(file.name, format.mime) ?: return@withContext false
                val out = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext false
                out.use { file.inputStream().use { input -> input.copyTo(it) } }
            }
            true
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun render(context: Context, item: Item, foreground: Int, background: Int?, format: Format, settings: Settings): List<File> {
        // The last export's files are what is left in there; whoever received them has read them by now
        val dir = File(context.cacheDir, "exports").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val box = Geometry.predicted(context)
        val density = context.resources.displayMetrics.density
        val locale = if (item.texts.isEmpty()) null else Languages.locale(Languages.resolve(context, item, settings))
        val names = names(item, format)
        return item.steps.mapIndexed { index, step ->
            val file = File(dir, names[index])
            when (step) {
                is Step.Text -> {
                    val typeset = Typesetter.typeset(step.text, box, locale!!, settings.hyphenation, Geometry.MIN_SIZE_DP * density)
                    when (format) {
                        Format.PNG -> png(file, box.width, box.height, background) { typeset.draw(it, foreground) }
                        Format.SVG -> file.writeText(
                            Svg.document(box.width, box.height, step.text.plain(), background, Svg.filled(Outlines.lines(typeset).map { Paths.data(it) }, foreground)),
                        )
                    }
                }
                is Step.Sketch -> when (format) {
                    Format.PNG -> png(file, box.width, box.height, background) { SketchRenderer.draw(it, step, box.width.toFloat(), box.height.toFloat(), foreground) }
                    Format.SVG -> {
                        val placement = Strokes.fit(step.aspect, box.width.toFloat(), box.height.toFloat())
                        val paths = step.strokes.map { Paths.data(SketchRenderer.path(it.points, placement)) to it.width * placement.scale }
                        file.writeText(Svg.document(box.width, box.height, null, background, Svg.stroked(paths, foreground)))
                    }
                }
            }
            file
        }
    }

    private fun png(file: File, width: Int, height: Int, background: Int?, draw: (Canvas) -> Unit) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (background != null) canvas.drawColor(background)
        draw(canvas)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}
