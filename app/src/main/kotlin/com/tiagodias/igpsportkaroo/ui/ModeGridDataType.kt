package com.tiagodias.igpsportkaroo.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle

/** "All light modes": every mode of the light on a button of its own, OFF last, over the battery footer. */
class ModeGridDataType(extension: String) : GlanceFieldDataType(extension, TYPE_ID) {

    @Composable
    override fun Content(ui: FieldUi, interactive: Boolean, size: DpSize) {
        ModeGrid(ui, interactive, size)
    }

    companion object {
        const val TYPE_ID = "light-modes"
    }
}

/** How [count] buttons are laid out and how large their text is, for a slot of a given size in dp. */
data class GridLayout(val columns: Int, val twoLines: Boolean, val textSp: Float) {
    companion object {
        const val GAP_DP = 2f
        const val FOOTER_DP = 22f

        /** At most 5 columns: Glance drops a row's children past the tenth, and the gaps count too. */
        private const val MAX_COLUMNS = 5

        fun of(count: Int, widthDp: Float, heightDp: Float, longestLine: Int = 6): GridLayout {
            val columns = when {
                count <= 3 -> count.coerceAtLeast(1)
                count <= 8 -> 4
                else -> MAX_COLUMNS
            }
            val rows = (count + columns - 1) / columns
            val cellWidth = (widthDp - GAP_DP * (columns + 1)) / columns
            val cellHeight = (heightDp - FOOTER_DP - GAP_DP * (rows + 2)) / rows
            // Two lines of the smallest readable text need about 32 dp.
            val twoLines = cellHeight >= 32f
            // Bold capitals are about 0.65 em wide and the longest line has at least 6 of them; a line is about 1.3 em high.
            val byHeight = cellHeight / (if (twoLines) 2 else 1) / 1.3f
            return GridLayout(columns, twoLines, minOf(cellWidth / (longestLine.coerceAtLeast(6) * 0.65f), byHeight).coerceIn(10f, 20f))
        }
    }
}

@Composable
internal fun ModeGrid(ui: FieldUi, interactive: Boolean, size: DpSize) {
    val layout = GridLayout.of(
        ui.modes.size, size.width.value, size.height.value,
        longestLine = ui.modes.maxOf { mode -> mode.label.lines().maxOf(String::length) },
    )
    val gap = GridLayout.GAP_DP.dp
    Column(modifier = GlanceModifier.fillMaxSize().background(Color.Black).padding(gap)) {
        ui.modes.chunked(layout.columns).forEach { row ->
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                repeat(layout.columns) { index ->
                    if (index > 0) Spacer(GlanceModifier.width(gap))
                    val button = row.getOrNull(index)
                    var cell = GlanceModifier.defaultWeight().fillMaxHeight()
                    if (button != null) cell = cell.background(if (button.active) ACTIVE else IDLE).cornerRadius(CORNER)
                    // No click handler in preview mode, or it would hijack the Profiles editor (karoo-ext issue #48).
                    if (button != null && interactive && ui.connected) cell = cell.clickable(modeAction(button.mode))
                    Box(modifier = cell, contentAlignment = Alignment.Center) {
                        if (button != null) {
                            Text(
                                text = if (layout.twoLines) button.label else button.shortLabel,
                                style = TextStyle(
                                    color = if (ui.connected) WHITE else DIM,
                                    fontSize = layout.textSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                ),
                                maxLines = if (layout.twoLines) 2 else 1,
                            )
                        }
                    }
                }
            }
            Spacer(GlanceModifier.height(gap))
        }
        var footer = GlanceModifier.fillMaxWidth().height(GridLayout.FOOTER_DP.dp)
            .background(if (ui.connected) FOOTER else SEARCHING).cornerRadius(CORNER)
        if (interactive && ui.reconnectable) footer = footer.clickable(actionRunCallback<ReconnectAction>())
        Box(modifier = footer, contentAlignment = Alignment.Center) {
            Text(ui.footer, style = TextStyle(color = WHITE, fontSize = 13.sp, textAlign = TextAlign.Center), maxLines = 1)
        }
    }
}
