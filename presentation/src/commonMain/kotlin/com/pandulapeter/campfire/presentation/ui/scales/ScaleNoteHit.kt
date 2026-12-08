/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.scales

import kotlin.math.hypot

/**
 * The note of [geometry] whose dot is under a press at [x], [y] of a neck drawn [width] by [height], or null where there is
 * none. [hasNumbers] says whether the fret numbers take a band under it. A press a little off a dot still reaches it.
 */
internal fun scaleNoteAt(
    geometry: ScaleDiagramGeometry.Fretboard,
    width: Float,
    height: Float,
    hasNumbers: Boolean,
    x: Float,
    y: Float,
): ScaleDiagramGeometry.Fretboard.Note? {
    val fretGap = width / (geometry.fretCount + OPEN_COLUMN)
    val rowGap = (height - if (hasNumbers) fretGap * NUMBERS_BAND else 0f) / geometry.strings
    val nut = fretGap * OPEN_COLUMN
    fun distance(note: ScaleDiagramGeometry.Fretboard.Note): Float {
        val noteX = if (note.fret == 0) nut / 2f else nut + (note.fret - 0.5f) * fretGap
        return hypot(x - noteX, y - (note.row + 0.5f) * rowGap)
    }
    return geometry.notes.minByOrNull(::distance)?.takeIf { distance(it) <= maxOf(fretGap, rowGap) / 2f }
}
