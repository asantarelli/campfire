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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class ScaleNoteHitTest {

    private val open = ScaleDiagramGeometry.Fretboard.Note(row = 0, fret = 0, degree = 0, isRoot = true)
    private val fretted = ScaleDiagramGeometry.Fretboard.Note(row = 1, fret = 3, degree = 2, isRoot = false)
    private val neck = ScaleDiagramGeometry.Fretboard(
        strings = 2,
        fretCount = 12,
        isFretless = false,
        stringStarts = listOf(0, 0),
        stringWeights = listOf(0f, 1f),
        notes = listOf(open, fretted),
        markers = emptyList(),
    )

    // 12 frets and the open column of 0.62, so a fret is 100 wide.
    private fun noteAt(x: Float, y: Float) = scaleNoteAt(neck, width = 1262f, height = 200f, hasNumbers = false, x = x, y = y)

    @Test
    fun `a press on a dot reaches its note`() {
        assertEquals(open, noteAt(31f, 50f))
        assertEquals(fretted, noteAt(312f, 150f))
    }

    @Test
    fun `a press away from every dot reaches none`() = assertNull(noteAt(900f, 50f))
}
