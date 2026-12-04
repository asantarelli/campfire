/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.chordpro.training

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PracticeExercisesTest {

    @Test
    fun `the pedal exercise returns to the second string between every note of the first`() {
        val notes = PracticeExercises.fingers(FingerPattern.PEDAL, listOf(64, 59, 55, 50, 45, 40), baseFret = 5)
        assertEquals(listOf(1, 0, 1, 0, 1, 0, 1, 0), notes.map { it.row })
        assertEquals(listOf(5, 5, 5, 6, 5, 8, 5, 6), notes.map { it.fret })
        assertEquals(listOf(1, 1, 1, 2, 1, 4, 1, 2), notes.map { it.finger })
    }

    // A guitar's strings as a neck diagram draws them, the high E first.
    private val guitar = listOf(64, 59, 55, 50, 45, 40)

    @Test
    fun `the spider starts on the lowest string with one finger per fret`() {
        val notes = PracticeExercises.fingers(FingerPattern.SPIDER, guitar, baseFret = 1)
        assertEquals(listOf(1, 2, 3, 4), notes.take(4).map { it.finger })
        assertEquals(listOf(41, 42, 43, 44), notes.take(4).map { it.pitch })
        assertTrue(notes.take(4).all { it.row == guitar.lastIndex })
        assertEquals(guitar.size * 8, notes.size)
    }

    @Test
    fun `no exercise runs past the frets a neck draws`() {
        FingerPattern.entries.forEach { pattern ->
            val notes = PracticeExercises.fingers(pattern, guitar, baseFret = 30)
            assertTrue(notes.all { it.fret in 1..PracticeExercises.MAX_FRET }, "$pattern")
        }
    }

    @Test
    fun `every pattern works on four strings`() {
        val ukulele = listOf(69, 64, 60, 67)
        FingerPattern.entries.forEach { pattern ->
            val notes = PracticeExercises.fingers(pattern, ukulele, baseFret = 2)
            assertTrue(notes.isNotEmpty() && notes.all { it.row in ukulele.indices }, "$pattern")
        }
    }

    @Test
    fun `a scale in a position climbs and comes back without repeating a pitch on the way up`() {
        val notes = PracticeExercises.position(listOf(0, 2, 4, 5, 7, 9, 11), root = 0, openStrings = guitar, baseFret = 0)
        val up = notes.take(notes.size / 2 + 1).map { it.pitch }
        assertEquals(up.sorted().distinct(), up)
        assertEquals(up.reversed(), notes.takeLast(up.size).map { it.pitch })
        assertEquals(40, up.first())
        assertTrue(notes.all { it.fret in 0..4 })
        assertTrue(notes.filter { it.fret == 0 }.all { it.finger == 0 })
    }

    @Test
    fun `a note is taken once and only again after something else is heard`() {
        val follower = NoteFollower()
        assertFalse(follower.hear(41, target = 40))
        assertTrue(follower.hear(40, target = 40))
        assertFalse(follower.hear(40, target = 40))
        assertFalse(follower.hear(null, target = 40))
        assertTrue(follower.hear(40, target = 40))
    }

    @Test
    fun `the same name an octave away is not the note`() {
        assertFalse(NoteFollower().hear(52, target = 40))
    }
}
