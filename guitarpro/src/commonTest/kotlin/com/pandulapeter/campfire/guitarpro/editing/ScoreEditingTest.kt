/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.editing

import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS
import com.pandulapeter.campfire.guitarpro.reader.GuitarProReader
import com.pandulapeter.campfire.guitarpro.writer.GuitarProWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

class ScoreEditingTest {

    private val blank = ScoreEditing(NewScore.of("Guitarra", listOf(64, 59, 55, 50, 45, 40)))

    private fun ScoreEditing.beats(measure: Int = 0) = score.tracks.first().measures[measure].voices.first()

    private fun ScoreEditing.figures(measure: Int = 0) = beats(measure).map { it.duration.value }

    private fun ScoreEditing.assertEveryMeasureIsFull() {
        score.headers.forEachIndexed { index, header -> assertEquals(header.length, beats(index).sumOf { it.duration.ticks }, "measure $index") }
    }

    @Test
    fun `a new score is one silent measure of four quarters`() {
        assertEquals(listOf(1), blank.figures())
        assertEquals(BeatStatus.REST, blank.beat.status)
        assertFalse(blank.canUndo)
    }

    @Test
    fun `a shorter figure leaves rests after it and the measure stays full`() {
        val edited = blank.lasting(Duration(4))
        assertEquals(listOf(4, 2, 4), edited.figures())
        edited.assertEveryMeasureIsFull()
    }

    @Test
    fun `a longer figure takes the place of the beats that follow`() {
        val edited = blank.lasting(Duration(8)).lasting(Duration(2))
        assertEquals(2, edited.figures().first())
        edited.assertEveryMeasureIsFull()
    }

    @Test
    fun `a figure the measure has no room for is refused`() {
        val atEnd = blank.lasting(Duration(4)).at(EditCursor(beat = 2))
        assertSame(atEnd, atEnd.lasting(Duration(1)))
    }

    @Test
    fun `a note is written on the string of the cursor and erasing the last leaves a rest`() {
        val written = blank.lasting(Duration(4)).write(3).down().write(2)
        assertEquals(listOf(1 to 3, 2 to 2), written.beat.notes.map { it.string to it.fret })
        val erased = written.erase().up().erase()
        assertEquals(BeatStatus.REST, erased.beat.status)
    }

    @Test
    fun `moving past the last beat adds a measure once something is written in it`() {
        assertEquals(1, blank.right().score.headers.size)
        val next = blank.write(0).right()
        assertEquals(2, next.score.headers.size)
        assertEquals(EditCursor(measure = 1), next.cursor)
        assertEquals(QUARTER_TICKS * 5, next.beat.start)
    }

    @Test
    fun `measures are copied and removed, and the only one is emptied`() {
        val copied = blank.write(5).duplicateMeasure()
        assertEquals(copied.beats(0).map { it.notes }, copied.beats(1).map { it.notes })
        assertEquals(1, copied.removeMeasure().score.headers.size)
        assertEquals(BeatStatus.REST, blank.write(5).removeMeasure().beat.status)
    }

    @Test
    fun `a new time signature refits the measures that had the old one`() {
        val edited = blank.write(1).right().signature(7, 8).at(EditCursor()).signature(3, 4)
        assertEquals(listOf(3 to 4, 7 to 8), edited.score.headers.map { it.numerator to it.denominator })
        edited.assertEveryMeasureIsFull()
    }

    @Test
    fun `a change is undone and done again`() {
        val written = blank.write(7)
        assertEquals(blank.score, written.undo().score)
        assertEquals(written.score, written.undo().redo().score)
    }

    @Test
    fun `what is written is saved and read back`() {
        val edited = blank.lasting(Duration(8, isDotted = true)).write(3).chord("C").right().write(1).tempo(120).right().signature(6, 8)
        val read = GuitarProReader.read(GuitarProWriter.write(edited.score))
        assertEquals(edited.score, read)
    }
}
