package io.emontis.shouter.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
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
import java.util.UUID

enum class Format(val extension: String, val mime: String) { PNG("png", "image/png"), SVG("svg", "image/svg+xml") }

/**
 * An item as image files, one per step, the size of the full screen and looking just like it: text
 * as glyph outlines in an SVG, so no font is needed to open it; a sketch as its strokes. They are rendered into the
 * app's cache and go from there to the share sheet or into files the user picks.
 */
object Export {
    /** How long the files of an export stay in the cache, for an app that opens what it was sent only later */
    private const val KEEP_MS = 24 * 60 * 60 * 1000L

    /** Renders the files, numbered in a sequence; [background] null means transparent. Null if that failed, the storage being full for example. */
    suspend fun render(context: Context, item: Item, foreground: Int, background: Int?, format: Format, settings: Settings): List<File>? =
        withContext(Dispatchers.Default) {
            try {
                val box = Geometry.predicted(context)
                val density = context.resources.displayMetrics.density
                val locale = if (item.texts.isEmpty()) null else Languages.locale(Languages.resolve(context, item, settings))
                val dir = directory(context)
                item.steps.mapIndexed { index, step ->
                    val file = File(dir, if (item.isSequence) "shouter-${index + 1}.${format.extension}" else "shouter.${format.extension}")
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
                                val paths = step.strokes.map {
                                    val width = it.width * placement.scale
                                    Paths.data(SketchRenderer.path(it.points, placement, width)) to width
                                }
                                file.writeText(Svg.document(box.width, box.height, null, background, Svg.stroked(paths, foreground)))
                            }
                        }
                    }
                    file
                }
            } catch (e: IOException) {
                Log.e("Shouter", "Could not export", e)
                null
            }
        }

    /**
     * A new directory for the files of one export, so that no later one replaces them: an app may read what it was sent only
     * when it gets to it. Those of exports long past go away here.
     */
    private fun directory(context: Context): File {
        val exports = File(context.cacheDir, "exports")
        val old = System.currentTimeMillis() - KEEP_MS
        exports.listFiles()?.filter { it.lastModified() < old }?.forEach { it.deleteRecursively() }
        return File(exports, UUID.randomUUID().toString()).apply { mkdirs() }
    }

    private fun png(file: File, width: Int, height: Int, background: Int?, draw: (Canvas) -> Unit) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (background != null) canvas.drawColor(background)
        draw(canvas)
        val complete = file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        // The only sign that writing failed: compress() throws nothing
        if (!complete) throw IOException("$file could not be written")
    }

    /** Opens the share sheet with the rendered [files] */
    fun share(context: Context, files: List<File>, format: Format, title: String) {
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

    /** Copies a rendered [file] into [target], a document the user picked; false if that failed */
    suspend fun saveFile(context: Context, file: File, target: Uri): Boolean = save(context, listOf(file)) { target }

    /**
     * Copies the rendered [files] into [tree], a folder the user picked, under their own names; the folder's provider adds a
     * number to a name already taken. False if that failed
     */
    suspend fun saveToFolder(context: Context, files: List<File>, tree: Uri): Boolean {
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return save(context, files) { file ->
            val mime = Format.entries.first { it.extension == file.extension }.mime
            DocumentsContract.createDocument(context.contentResolver, folder, mime, file.name)
        }
    }

    private suspend fun save(context: Context, files: List<File>, target: (File) -> Uri?): Boolean = withContext(Dispatchers.IO) {
        try {
            for (file in files) {
                val uri = target(file) ?: return@withContext false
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
}
