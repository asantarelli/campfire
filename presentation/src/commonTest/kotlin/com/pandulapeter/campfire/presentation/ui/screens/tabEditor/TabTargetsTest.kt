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
import com.pandulapeter.campfire.guitarpro.editing.NewScore
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.guitarpro.layout.LayoutOptions
import com.pandulapeter.campfire.guitarpro.layout.ScoreLayouter
import com.pandulapeter.campfire.guitarpro.model.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TabTargetsTest {

    private val score = ScoreEditing(NewScore.of("Guitar", listOf(64, 59, 55, 50, 45, 40))).lasting(Duration(4)).addMeasure().score

    private val system = ScoreLayouter.layout(score, 0, LayoutOptions(showNotation = false)).systems.first()

    @Test
    fun `a tap on a beat and a string of the tablature moves there`() {
        val span = system.spans[0]
        assertEquals(EditCursor(measure = 0, beat = 1, string = 3), tabTargetOf(system, span.beats[1].x, system.stringYs[2] + 0.2f))
        assertEquals(EditCursor(measure = 1, beat = 0, string = 6), tabTargetOf(system, system.spans[1].beats[0].x, system.stringYs[5] + 9f))
    }

    @Test
    fun `a tap on the neck names a string and a fret, and one past it nothing`() {
        assertEquals(1 to 0, neckTargetOf(x = 5f, y = 5f, fretWidth = 40f, stringHeight = 20f, strings = 6, frets = 24))
        assertEquals(6 to 3, neckTargetOf(x = 130f, y = 110f, fretWidth = 40f, stringHeight = 20f, strings = 6, frets = 24))
        assertNull(neckTargetOf(x = 5f, y = 125f, fretWidth = 40f, stringHeight = 20f, strings = 6, frets = 24))
    }
}
