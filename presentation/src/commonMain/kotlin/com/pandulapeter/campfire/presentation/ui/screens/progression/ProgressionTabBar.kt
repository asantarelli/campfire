/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.progression

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import com.pandulapeter.campfire.chordpro.progression.ProgressionTab
import com.pandulapeter.campfire.chordpro.progression.StrumDirection
import com.pandulapeter.campfire.chordpro.progression.TabColumn
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.progression_tab_of

/**
 * One bar of tablature: its chord over the strings, the fret of every note at its eighth, and under each the finger that
 * plucks it or the direction of the strum.
 *
 * @param stringNames The names of the strings, the top line's first.
 * @param columns What each eighth of the bar holds.
 * @param cursor The eighth being heard, null while the bar is not.
 */
@Composable
internal fun ProgressionTabBar(
    modifier: Modifier = Modifier,
    title: String,
    stringNames: List<String>,
    columns: List<TabColumn?>,
    cursor: Int?,
    nameWidth: Dp,
    slotWidth: Dp,
) {
    val description = stringResource(Res.string.progression_tab_of, title)
    Column(modifier = modifier.semantics { contentDescription = description }) {
        Text(
            modifier = Modifier.padding(start = nameWidth),
            text = title,
            style = MaterialTheme.typography.titleSmall,
        )
        val rowHeight = slotWidth * ROW_HEIGHT
        val colors = TabBarColors(
            line = MaterialTheme.colorScheme.outlineVariant,
            quiet = MaterialTheme.colorScheme.onSurfaceVariant,
            note = MaterialTheme.colorScheme.surfaceContainerHighest,
            onNote = MaterialTheme.colorScheme.onSurface,
            cursor = MaterialTheme.colorScheme.primary,
            onCursor = MaterialTheme.colorScheme.onPrimary,
        )
        val textMeasurer = rememberTextMeasurer()
        val textStyle = MaterialTheme.typography.labelMedium.copy(fontSize = with(LocalDensity.current) { (slotWidth * TEXT_SIZE).toSp() })
        // A change of chord, shape or rhythm fades the notes over; the cursor moves within what is drawn.
        Crossfade(targetState = columns, label = "progressionTabBar") { shown ->
            Canvas(modifier = Modifier.size(width = nameWidth + ProgressionTab.SLOTS * slotWidth + END_PADDING, height = (stringNames.size + 1) * rowHeight)) {
                drawTabBar(stringNames, shown, cursor, nameWidth.toPx(), slotWidth.toPx(), rowHeight.toPx(), colors, textMeasurer, textStyle)
            }
        }
    }
}

/** The colors a bar of tablature is drawn with. */
private data class TabBarColors(
    val line: Color,
    val quiet: Color,
    val note: Color,
    val onNote: Color,
    val cursor: Color,
    val onCursor: Color,
)

private fun DrawScope.drawTabBar(
    stringNames: List<String>,
    columns: List<TabColumn?>,
    cursor: Int?,
    left: Float,
    slot: Float,
    row: Float,
    colors: TabBarColors,
    textMeasurer: TextMeasurer,
    textStyle: TextStyle,
) {
    val right = left + columns.size * slot
    fun x(column: Int) = left + (column + 0.5f) * slot
    fun y(line: Int) = (line + 0.5f) * row
    if (cursor != null && cursor in columns.indices) {
        drawRoundRect(
            color = colors.cursor.copy(alpha = CURSOR_ALPHA),
            topLeft = Offset(left + cursor * slot, 0f),
            size = Size(slot, size.height),
            cornerRadius = CornerRadius(slot / 4, slot / 4),
        )
    }
    val thin = 1.dp.toPx()
    stringNames.forEachIndexed { line, name ->
        drawLine(colors.line, Offset(left, y(line)), Offset(right, y(line)), strokeWidth = thin)
        drawCentered(textMeasurer, name, textStyle.copy(color = colors.quiet), Offset(left / 2, y(line)))
    }
    listOf(left, right).forEach { drawLine(colors.line, Offset(it, y(0)), Offset(it, y(stringNames.lastIndex)), strokeWidth = thin * 2) }
    columns.forEachIndexed { at, column ->
        if (column == null) return@forEachIndexed
        val isHeard = at == cursor
        column.notes.forEach { note ->
            val center = Offset(x(at), y(stringNames.lastIndex - note.string))
            val width = slot * NOTE_WIDTH
            val height = row * NOTE_HEIGHT
            drawRoundRect(
                color = if (isHeard) colors.cursor else colors.note,
                topLeft = Offset(center.x - width / 2, center.y - height / 2),
                size = Size(width, height),
                cornerRadius = CornerRadius(height / 2, height / 2),
            )
            drawCentered(textMeasurer, note.fret.toString(), textStyle.copy(color = if (isHeard) colors.onCursor else colors.onNote, fontWeight = FontWeight.Bold), center)
        }
        val hand = when (column.stroke) {
            StrumDirection.DOWN -> "↓"
            StrumDirection.UP -> "↑"
            null -> column.notes.mapNotNull { it.finger }.distinct().sortedBy { it.ordinal }.joinToString("") { it.letter }
        }
        val style = textStyle.copy(color = if (isHeard) colors.cursor else colors.quiet, fontSize = textStyle.fontSize * if (column.stroke == null) FINGER_TEXT else ARROW_TEXT)
        drawCentered(textMeasurer, hand, style, Offset(x(at), y(stringNames.size)))
    }
}

private fun DrawScope.drawCentered(textMeasurer: TextMeasurer, text: String, style: TextStyle, center: Offset) {
    if (text.isEmpty()) return
    val measured = textMeasurer.measure(text, style, density = this)
    drawText(measured, topLeft = Offset(center.x - measured.size.width / 2f, center.y - measured.size.height / 2f))
}

private val END_PADDING = 2.dp
private const val ROW_HEIGHT = 0.68f
private const val TEXT_SIZE = 0.46f
private const val FINGER_TEXT = 0.9f
private const val ARROW_TEXT = 1.35f
private const val NOTE_WIDTH = 0.82f
private const val NOTE_HEIGHT = 0.92f
private const val CURSOR_ALPHA = 0.18f
