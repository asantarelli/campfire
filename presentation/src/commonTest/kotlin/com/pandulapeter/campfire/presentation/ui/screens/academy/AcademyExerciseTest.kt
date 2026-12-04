/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.academy

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AcademyExerciseTest {

    /** A guitar in standard tuning, from the highest string. */
    private val guitar = listOf(64, 59, 55, 50, 45, 40)

    @Test
    fun `every category has notes on a guitar`() {
        AcademyCategory.entries.forEach { category ->
            assertTrue(academyNotes(AcademyChoice(category = category), guitar).isNotEmpty(), category.name)
        }
    }

    @Test
    fun `the Phrygian mode is among the scales to practice`() {
        assertTrue(academyScales.any { it.id == "phrygian" })
    }

    @Test
    fun `an arpeggio names the chord it spells out`() {
        assertEquals("Am7", academyChordName(AcademyChoice(arpeggio = AcademyArpeggio.MINOR_SEVENTH, keyIndex = 9), preferFlats = false))
    }

    @Test
    fun `a fret outside what an exercise allows is brought inside`() {
        val choice = AcademyChoice(fret = 0)

        assertEquals(academyNotes(choice.copy(fret = 1), guitar), academyNotes(choice, guitar))
    }

    @Test
    fun `another exercise starts from its first note`() {
        val state = AcademyState().apply { step = 5 }

        state.choose { copy(category = AcademyCategory.SCALES) }

        assertEquals(0, state.step)
    }
}
