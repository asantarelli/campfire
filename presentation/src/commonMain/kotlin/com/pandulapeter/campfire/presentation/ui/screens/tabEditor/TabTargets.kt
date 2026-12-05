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

import com.pandulapeter.campfire.guitarpro.editing.EditCursor
import com.pandulapeter.campfire.guitarpro.layout.ScoreSystem
import kotlin.math.abs

/**
 * What a tap on a line of the tablature means: the measure it is in or nearest to, the beat of it whose notes are nearest, and the
 * string nearest. [x] and [y] are in staff spaces from the top left of the page. Null for a line with nothing to point at.
 */
internal fun tabTargetOf(system: ScoreSystem, x: Float, y: Float): EditCursor? {
    val span = system.spans.minByOrNull { if (x < it.left) it.left - x else if (x > it.right) x - it.right else 0f } ?: return null
    val beat = span.beats.indices.minByOrNull { abs(span.beats[it].x - x) } ?: return null
    val string = system.stringYs.indices.minByOrNull { abs(system.stringYs[it] - y) } ?: return null
    return EditCursor(measure = span.index, beat = beat, string = string + 1)
}

/** The string and the fret at [x], [y] on a neck whose frets are [fretWidth] wide, the open string first, and strings [stringHeight] apart. */
internal fun neckTargetOf(x: Float, y: Float, fretWidth: Float, stringHeight: Float, strings: Int, frets: Int): Pair<Int, Int>? {
    if (x < 0f || y < 0f) return null
    val fret = (x / fretWidth).toInt()
    val string = (y / stringHeight).toInt() + 1
    return if (fret <= frets && string <= strings) string to fret else null
}
