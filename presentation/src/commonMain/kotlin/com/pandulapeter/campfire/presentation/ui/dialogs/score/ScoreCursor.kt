/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.dialogs.score

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.pandulapeter.campfire.guitarpro.layout.ScoreSystem
import com.pandulapeter.campfire.guitarpro.playback.PlaybackCursor
import kotlin.math.max

/** Draws the cursor across the staves of [system] where the measure it is in is on it, and nothing where it is on another line. */
internal fun DrawScope.drawScoreCursor(
    system: ScoreSystem,
    cursor: PlaybackCursor,
    space: Float,
    color: Color,
) {
    val span = system.spans.firstOrNull { it.index == cursor.measure } ?: return
    val x = (span.left + (span.right - span.left) * cursor.fraction.toFloat()) * space
    drawLine(
        color = color.copy(alpha = CURSOR_ALPHA),
        start = Offset(x, (system.cursorTop - system.top) * space),
        end = Offset(x, (system.cursorBottom - system.top) * space),
        strokeWidth = max(CURSOR_WIDTH * space, MIN_CURSOR_WIDTH),
    )
}

private const val CURSOR_ALPHA = 0.85f
private const val CURSOR_WIDTH = 0.3f
private const val MIN_CURSOR_WIDTH = 2f
