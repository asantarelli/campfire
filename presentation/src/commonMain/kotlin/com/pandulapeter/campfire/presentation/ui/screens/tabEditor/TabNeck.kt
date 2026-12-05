/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.tabEditor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.tab_editor_neck

/**
 * The neck the notes are put on: the strings of the track from the first, the open ones in the first column, and the frets after
 * it. The notes of the beat being written are filled in, and the string being written is marked; a tap on a place writes the note
 * there, or takes it away. It scrolls sideways, to where the first note of the beat is.
 */
@Composable
internal fun TabNeck(
    modifier: Modifier = Modifier,
    strings: Int,
    selectedString: Int,
    notes: List<Note>,
    onNote: (string: Int, fret: Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()
    val textStyle = MaterialTheme.typography.labelSmall
    val scrollState = rememberScrollState()
    val fretWidth = with(LocalDensity.current) { FRET_WIDTH.toPx() }
    val lowest = notes.minOfOrNull { it.fret }
    LaunchedEffect(lowest) {
        val at = (lowest ?: return@LaunchedEffect) * fretWidth
        if (at < scrollState.value || at > scrollState.value + scrollState.viewportSize - fretWidth) {
            scrollState.animateScrollTo((at - fretWidth).toInt())
        }
    }
    val tapped by rememberUpdatedState(onNote)
    val description = stringResource(Res.string.tab_editor_neck)
    Box(modifier = modifier.fillMaxWidth().testTag(TAB_NECK_TAG).horizontalScroll(scrollState)) {
        Canvas(
            modifier = Modifier
                .width(FRET_WIDTH * (ScoreEditing.MAX_FRET + 1))
                .height(STRING_HEIGHT * strings + NUMBERS_HEIGHT)
                .semantics { contentDescription = description }
                .pointerInput(strings) {
                    detectTapGestures { offset ->
                        neckTargetOf(offset.x, offset.y, FRET_WIDTH.toPx(), STRING_HEIGHT.toPx(), strings, ScoreEditing.MAX_FRET)
                            ?.let { (string, fret) -> tapped(string, fret) }
                    }
                },
        ) {
            val width = FRET_WIDTH.toPx()
            val height = STRING_HEIGHT.toPx()
            drawRect(
                color = colors.primary.copy(alpha = SELECTED_ALPHA),
                topLeft = Offset(0f, height * (selectedString - 1)),
                size = Size(size.width, height),
            )
            drawFrets(strings, width, height, line = colors.outlineVariant, nut = colors.onSurfaceVariant)
            for (fret in 0..ScoreEditing.MAX_FRET) {
                val under = Offset(width * (fret + 0.5f), height * strings + NUMBERS_HEIGHT.toPx() / 2)
                drawCentered(textMeasurer, textStyle, fret.toString(), under, colors.onSurfaceVariant)
            }
            for (note in notes) {
                val center = Offset(width * (note.fret + 0.5f), height * (note.string - 0.5f))
                drawCircle(color = colors.primary, radius = height * DOT_RADIUS, center = center)
                drawCentered(textMeasurer, textStyle, note.fret.toString(), center, colors.onPrimary)
            }
        }
    }
}

/** The inlays, the frets with the nut thicker, and the strings, thicker the lower they are. */
private fun DrawScope.drawFrets(strings: Int, width: Float, height: Float, line: Color, nut: Color) {
    val bottom = height * strings
    val middle = bottom / 2
    for (fret in INLAYS) {
        val x = width * (fret + 0.5f)
        val places = if (fret % OCTAVE == 0) listOf(middle - height, middle + height) else listOf(middle)
        places.forEach { drawCircle(color = line, radius = height * INLAY_RADIUS, center = Offset(x, it)) }
    }
    for (fret in 1..ScoreEditing.MAX_FRET + 1) {
        drawLine(
            color = if (fret == 1) nut else line,
            start = Offset(width * fret, height / 2),
            end = Offset(width * fret, bottom - height / 2),
            strokeWidth = if (fret == 1) 4.dp.toPx() else 1.dp.toPx(),
        )
    }
    for (string in 1..strings) {
        val y = height * (string - 0.5f)
        drawLine(color = nut, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = (1f + (string - 1) * 0.25f).dp.toPx())
    }
}

private fun DrawScope.drawCentered(textMeasurer: TextMeasurer, style: TextStyle, text: String, center: Offset, color: Color) {
    val measured = textMeasurer.measure(text, style)
    drawText(measured, color = color, topLeft = Offset(center.x - measured.size.width / 2f, center.y - measured.size.height / 2f))
}

private val FRET_WIDTH = 44.dp
private val STRING_HEIGHT = 24.dp
private val NUMBERS_HEIGHT = 18.dp
private val INLAYS = listOf(3, 5, 7, 9, 12, 15, 17, 19, 21, 24)
private const val OCTAVE = 12
private const val DOT_RADIUS = 0.45f
private const val INLAY_RADIUS = 0.18f
private const val SELECTED_ALPHA = 0.12f

internal const val TAB_NECK_TAG = "tabNeck"
