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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.guitarpro.draw.Tone
import com.pandulapeter.campfire.guitarpro.editing.EditCursor
import com.pandulapeter.campfire.guitarpro.layout.LayoutOptions
import com.pandulapeter.campfire.guitarpro.layout.ScoreLayouter
import com.pandulapeter.campfire.guitarpro.layout.ScoreSystem
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.playback.PlaybackCursor
import com.pandulapeter.campfire.presentation.ui.components.fadingTopEdge
import com.pandulapeter.campfire.presentation.ui.dialogs.score.ScorePalette
import com.pandulapeter.campfire.presentation.ui.dialogs.score.ScoreSizes
import com.pandulapeter.campfire.presentation.ui.dialogs.score.drawScoreCursor
import com.pandulapeter.campfire.presentation.ui.dialogs.score.drawScoreSystem

/**
 * The score being written as lines of tablature, with the beat and the string being written marked; a tap moves there. The line of
 * the cursor, or of what is heard, is brought into sight.
 *
 * @param heard Read while drawing, so that the cursor of the player moving redraws the lines in sight and recomposes nothing.
 * @param heardMeasure The measure being heard, null where nothing is.
 */
@Composable
internal fun TabSheet(
    modifier: Modifier = Modifier,
    score: Score,
    trackIndex: Int,
    cursor: EditCursor,
    heard: () -> PlaybackCursor?,
    heardMeasure: Int?,
    onSelected: (EditCursor) -> Unit,
) = BoxWithConstraints(modifier = modifier.fillMaxWidth().testTag(TAB_SHEET_TAG)) {
    val colors = MaterialTheme.colorScheme
    val palette = remember(colors) {
        ScorePalette(ink = colors.onSurface, muted = colors.onSurfaceVariant, accent = colors.primary, background = colors.background)
    }
    val textMeasurer = rememberTextMeasurer()
    val textStyle = MaterialTheme.typography.bodyMedium
    // A phone's page takes a smaller staff, so that a measure of short notes fits across it.
    val staffSpace = if (maxWidth < NARROW_SHEET_WIDTH) NARROW_TAB_SPACE else TAB_SPACE
    val layout = remember(score, trackIndex, maxWidth) {
        val options = LayoutOptions(width = ScoreSizes.systemWidth(maxWidth.value, staffSpace), showNotation = false, isTextBelow = true)
        ScoreLayouter.layout(score = score, trackIndex = trackIndex, options = options)
    }
    val listState = rememberLazyListState()
    val shownMeasure = heardMeasure ?: cursor.measure
    val line = layout.systems.indexOfFirst { system -> system.spans.any { it.index == shownMeasure } }
    // The words are the last thing on a line: where the page is shorter than a line with them, it is moved up until they show.
    val hasWords = layout.systems.getOrNull(line)?.spans.orEmpty().any { span -> score.hasWords(trackIndex, span.index) }
    val lineHeight = layout.systems.getOrNull(line)?.height ?: 0f
    val hidden = if (hasWords) (lineHeight * staffSpace).dp + SHEET_PADDING - maxHeight else 0.dp
    val hiddenPixels = with(LocalDensity.current) { hidden.roundToPx() }.coerceAtLeast(0)
    LaunchedEffect(line, hiddenPixels) {
        val visible = listState.layoutInfo.visibleItemsInfo.filter {
            it.offset >= 0 && it.offset + it.size <= listState.layoutInfo.viewportEndOffset
        }
        if (line >= 0 && (hiddenPixels > 0 || visible.none { it.index == line })) listState.animateScrollToItem(line, hiddenPixels)
    }
    val select by rememberUpdatedState(onSelected)
    LazyColumn(
        modifier = Modifier.fadingTopEdge(listState, colors.background),
        state = listState,
        contentPadding = PaddingValues(vertical = SHEET_PADDING),
    ) {
        itemsIndexed(layout.systems) { index, system ->
            val pitch = (layout.systems.getOrNull(index + 1)?.top ?: layout.height) - system.top
            val shown by rememberUpdatedState(system)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((pitch * staffSpace).dp)
                    .padding(horizontal = ScoreSizes.PAGE_PADDING.dp)
                    .pointerInput(staffSpace) {
                        detectTapGestures { offset ->
                            val space = staffSpace.dp.toPx()
                            tabTargetOf(shown, offset.x / space, shown.top + offset.y / space)?.let { select(it) }
                        }
                    },
            ) {
                val space = staffSpace.dp.toPx()
                drawScoreSystem(system = system, space = space, palette = palette, textMeasurer = textMeasurer, textStyle = textStyle)
                val playing = heard()
                if (playing == null) {
                    drawEditCursor(system, cursor, space, palette.colorOf(Tone.ACCENT))
                } else {
                    drawScoreCursor(system = system, cursor = playing, space = space, color = palette.colorOf(Tone.ACCENT))
                }
            }
        }
    }
}

private fun Score.hasWords(track: Int, measure: Int) =
    tracks.getOrNull(track)?.measures?.getOrNull(measure)?.voices?.firstOrNull().orEmpty().any { it.text != null }

/** A band over the beat being written, and a frame around its place on the string being written. */
private fun DrawScope.drawEditCursor(system: ScoreSystem, cursor: EditCursor, space: Float, color: Color) {
    val mark = system.spans.firstOrNull { it.index == cursor.measure }?.beats?.getOrNull(cursor.beat) ?: return
    val y = system.stringYs.getOrNull(cursor.string - 1) ?: return
    val left = (mark.x - MARK_HALF_WIDTH) * space
    val width = MARK_HALF_WIDTH * 2 * space
    drawRoundRect(
        color = color.copy(alpha = BAND_ALPHA),
        topLeft = Offset(left, (system.cursorTop - system.top) * space),
        size = Size(width, (system.cursorBottom - system.cursorTop) * space),
        cornerRadius = CornerRadius(space * 0.4f),
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(left, (y - system.top - MARK_HALF_HEIGHT) * space),
        size = Size(width, MARK_HALF_HEIGHT * 2 * space),
        cornerRadius = CornerRadius(space * 0.3f),
        style = Stroke(width = 2.dp.toPx()),
    )
}

/** How many dp a staff space of the sheet takes: large enough for a finger to find a string. */
private const val TAB_SPACE = 12
private const val NARROW_TAB_SPACE = 10
private val NARROW_SHEET_WIDTH = 480.dp
private val SHEET_PADDING = 8.dp
private const val MARK_HALF_WIDTH = 1.1f
private const val MARK_HALF_HEIGHT = 0.8f
private const val BAND_ALPHA = 0.14f

internal const val TAB_SHEET_TAG = "tabSheet"
