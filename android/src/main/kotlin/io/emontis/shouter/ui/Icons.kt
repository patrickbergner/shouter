package io.emontis.shouter.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp

/** The few icons the app needs, drawn as 24×24 outlines so no icon library is needed; Icon() tints them */
object Icons {
    val Close = outline("close") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    val Add = outline("add") { moveTo(12f, 5f); verticalLineTo(19f); moveTo(5f, 12f); horizontalLineTo(19f) }
    val Swap = outline("swap") {
        moveTo(8f, 20f); verticalLineTo(4f); moveTo(4f, 8f); lineTo(8f, 4f); lineTo(12f, 8f)
        moveTo(16f, 4f); verticalLineTo(20f); moveTo(12f, 16f); lineTo(16f, 20f); lineTo(20f, 16f)
    }
    val Settings = outline("settings") {
        moveTo(4f, 6f); horizontalLineTo(20f); moveTo(4f, 12f); horizontalLineTo(20f); moveTo(4f, 18f); horizontalLineTo(20f)
        moveTo(9f, 4f); verticalLineTo(8f); moveTo(15f, 10f); verticalLineTo(14f); moveTo(8f, 16f); verticalLineTo(20f)
    }
    val Delete = outline("delete") {
        moveTo(4f, 7f); horizontalLineTo(20f)
        moveTo(6f, 7f); lineTo(7f, 20f); horizontalLineTo(17f); lineTo(18f, 7f)
        moveTo(9f, 7f); verticalLineTo(4f); horizontalLineTo(15f); verticalLineTo(7f)
        moveTo(10f, 11f); verticalLineTo(16f); moveTo(14f, 11f); verticalLineTo(16f)
    }
    val Pin = outline("pin") { moveTo(6f, 4f); horizontalLineTo(18f); verticalLineTo(20f); lineTo(12f, 15f); lineTo(6f, 20f); close() }
    /** The pin crossed out, open where the line runs through it */
    val Unpin = outline("unpin") {
        moveTo(9f, 4f); horizontalLineTo(18f); verticalLineTo(13f)
        moveTo(18f, 18f); verticalLineTo(20f); lineTo(12f, 15f); lineTo(6f, 20f); verticalLineTo(6f)
        moveTo(3f, 3f); lineTo(21f, 21f)
    }
    val Edit = outline("edit") {
        moveTo(4f, 20f); horizontalLineTo(8f); lineTo(19f, 9f); lineTo(15f, 5f); lineTo(4f, 16f); close()
        moveTo(13f, 7f); lineTo(17f, 11f)
    }
    /** A text field with the cursor in it */
    val Rename = outline("rename") {
        moveTo(11f, 4f); horizontalLineTo(17f); moveTo(14f, 4f); verticalLineTo(20f); moveTo(11f, 20f); horizontalLineTo(17f)
        moveTo(10f, 8f); horizontalLineTo(3f); verticalLineTo(16f); horizontalLineTo(10f)
        moveTo(18f, 8f); horizontalLineTo(21f); verticalLineTo(16f); horizontalLineTo(18f)
    }
    val Back = outline("back") { moveTo(19f, 12f); horizontalLineTo(5f); moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f) }
    val Up = outline("up") { moveTo(6f, 15f); lineTo(12f, 9f); lineTo(18f, 15f) }
    val Down = outline("down") { moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f) }
    val Left = outline("left") { moveTo(15f, 6f); lineTo(9f, 12f); lineTo(15f, 18f) }
    val Right = outline("right") { moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f) }
    val Check = outline("check") { moveTo(5f, 12f); lineTo(10f, 17f); lineTo(19f, 7f) }
    val Undo = outline("undo") {
        moveTo(8f, 7f); lineTo(4f, 11f); lineTo(8f, 15f)
        moveTo(4f, 11f); horizontalLineTo(14f)
        arcTo(4.5f, 4.5f, 0f, false, true, 14f, 20f); horizontalLineTo(10f)
    }
    val Share = outline("share") {
        moveTo(12f, 4f); verticalLineTo(14f); moveTo(8f, 8f); lineTo(12f, 4f); lineTo(16f, 8f)
        moveTo(6f, 12f); horizontalLineTo(4f); verticalLineTo(20f); horizontalLineTo(20f); verticalLineTo(12f); horizontalLineTo(18f)
    }
    val Play = filled("play") { moveTo(8f, 5f); lineTo(19f, 12f); lineTo(8f, 19f); close() }
    val More = filled("more") {
        for (y in listOf(6f, 12f, 18f)) {
            moveTo(10.5f, y)
            arcTo(1.5f, 1.5f, 0f, true, true, 13.5f, y)
            arcTo(1.5f, 1.5f, 0f, true, true, 10.5f, y)
            close()
        }
    }

    private fun outline(name: String, path: PathBuilder.() -> Unit) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(
            pathData = PathBuilder().apply(path).nodes,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()

    private fun filled(name: String, path: PathBuilder.() -> Unit) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(pathData = PathBuilder().apply(path).nodes, fill = SolidColor(Color.Black))
        .build()
}
