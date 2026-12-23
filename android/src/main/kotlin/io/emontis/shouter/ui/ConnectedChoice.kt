package io.emontis.shouter.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * One of a few values, as a connected button group across the full width: the chosen button is filled and rounder.
 * With [fitLabels], each button is as wide as its label needs, so a long label gets more room than a short one;
 * otherwise all are equally wide, as long as that is enough for each. Where a large font leaves too little room, labels
 * of several words wrap to a second line, and if a single word still does not fit, all labels get smaller.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> ConnectedChoice(
    options: List<Pair<T, String>>,
    selected: T?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fitLabels: Boolean = false,
    onSelect: (T) -> Unit,
) {
    val labelStyle = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labels = options.map { it.second }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val (weights, scale) = remember(labels, labelStyle, density, fitLabels, width) {
            with(density) {
                fun measure(text: String) = measurer.measure(text, labelStyle, maxLines = 1).size.width.toFloat()
                val padding = (LABEL_PADDING * 2).toPx()
                val room = width - padding * labels.size - (ButtonGroupDefaults.ConnectedSpaceBetween * (labels.size - 1)).toPx()
                val fit = LabelFit.of(labels.map(::measure), labels.map { label -> LabelFit.wrapped(label, ::measure) }, room, equal = !fitLabels)
                fit.widths.map { it + padding } to fit.scale
            }
        }
        val style = if (scale == 1f) labelStyle else labelStyle.copy(fontSize = with(density) { (labelStyle.fontSize.toPx() * scale).toSp() })
        // The buttons share the height of the tallest, so a wrapped label does not make one stick out
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            options.forEachIndexed { index, (value, label) ->
                ToggleButton(
                    checked = value == selected,
                    onCheckedChange = { onSelect(value) },
                    modifier = Modifier.weight(weights[index]).fillMaxHeight().semantics { role = Role.RadioButton },
                    enabled = enabled,
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    contentPadding = PaddingValues(horizontal = LABEL_PADDING, vertical = 8.dp),
                ) {
                    Text(label, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, style = style)
                }
            }
        }
    }
}

/** The room on either side of a label */
private val LABEL_PADDING = 12.dp

/** How a row of labels shares its width: how wide each may be, in px, and by how much their font has to shrink for that */
internal data class LabelFit(val widths: List<Float>, val scale: Float) {
    companion object {
        /** The layout rounds the widths to whole px; this much more keeps a label from wrapping for a fraction of one */
        private const val SLACK = 1f

        /**
         * Labels that need [full] px on one line, or [wrapped] px on two, in [room] px altogether: all as wide as each other
         * if [equal] and enough, else as each needs; those that can wrap give way first, and only then all shrink.
         */
        fun of(full: List<Float>, wrapped: List<Float>, room: Float, equal: Boolean): LabelFit {
            val share = room / full.size
            if (equal && full.all { it + SLACK <= share }) return LabelFit(full.map { share }, 1f)
            val wide = full.map { it + SLACK }
            if (wide.sum() <= room) return LabelFit(wide, 1f)
            val narrow = wrapped.map { it + SLACK }
            if (narrow.sum() > room) return (room / narrow.sum()).let { scale -> LabelFit(narrow.map { it * scale }, scale) }
            val give = (room - narrow.sum()) / (wide.sum() - narrow.sum())
            return LabelFit(narrow.zip(wide) { n, w -> n + (w - n) * give }, 1f)
        }

        /** The width [label] needs on two lines, broken at the space that suits best: that of one line for a single word */
        fun wrapped(label: String, measure: (String) -> Float): Float =
            label.indices.filter { label[it] == ' ' }.minOfOrNull { maxOf(measure(label.substring(0, it)), measure(label.substring(it + 1))) } ?: measure(label)
    }
}
