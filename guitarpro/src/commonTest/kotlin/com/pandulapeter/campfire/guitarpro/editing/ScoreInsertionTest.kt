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

import com.pandulapeter.campfire.guitarpro.layout.LayoutOptions
import com.pandulapeter.campfire.guitarpro.layout.ScoreLayouter
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.playback.PlayOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class ScoreInsertionTest {

    private val start = ScoreEditing(NewScore.of("Guitar", listOf(64, 59, 55, 50, 45, 40)))

    private fun ScoreEditing.frets(measure: Int) = score.tracks.first().measures[measure].voices.first().map { it.notes.firstOrNull()?.fret }

    /** A measure of four quarters on the first string, at frets 1 to 4, with the cursor back on the first. */
    private fun filled(): ScoreEditing {
        var editing = start.lasting(Duration(4))
        for (fret in 1..4) {
            editing = editing.write(fret)
            if (fret < 4) editing = editing.right()
        }
        return editing.at(EditCursor())
    }

    @Test
    fun `an insertion leaves a rest at the cursor and moves what follows into a new measure`() {
        val inserted = filled().insert()
        assertEquals(listOf(null, 1, 2, 3), inserted.frets(0))
        assertEquals(4, inserted.frets(1).first())
        assertEquals(BeatStatus.REST, inserted.beat.status)
        assertEquals(2, inserted.score.headers.size)
        assertEquals(filled().score, inserted.undo().score)
    }

    @Test
    fun `an insertion takes the room of the silence the score ends in rather than a new measure`() {
        val editing = start.lasting(Duration(4)).write(5).insert()
        assertEquals(1, editing.score.headers.size)
        assertEquals(listOf(null, 5), editing.frets(0).take(2))
    }

    @Test
    fun `a note moved across a bar line is cut there and tied over it`() {
        // A half note in the second half of the measure, pushed a quarter later.
        val editing = start.lasting(Duration(2)).right().write(7).at(EditCursor()).lasting(Duration(4)).insert()
        val measures = editing.score.tracks.first().measures
        assertEquals(2, measures.size)
        val tied = measures[1].voices.first().first().notes.single()
        assertEquals(7, tied.fret)
        assertEquals(NoteKind.TIE, tied.kind)
        measures.forEach { measure -> assertEquals(3840, measure.voices.first().sumOf { it.duration.ticks }) }
    }

    @Test
    fun `a repeat is opened and closed on measures, and played as many times as it says`() {
        val editing = start.write(1).addMeasure().at(EditCursor()).toggleRepeatOpen().at(EditCursor(measure = 1)).repeatClose(3)
        assertEquals(listOf(0, 1, 0, 1, 0, 1), PlayOrder.of(editing.score.headers))
        assertEquals(listOf(0, 1), PlayOrder.of(editing.repeatClose(0).score.headers))
    }

    @Test
    fun `a tablature with no staff draws its rests`() {
        val options = LayoutOptions(width = 60f, showNotation = false, showRhythm = false)
        val silent = ScoreLayouter.layout(start.score, 0, options).systems.single().draws.size
        val written = ScoreLayouter.layout(start.write(3).score, 0, options).systems.single().draws.size
        assertTrue(silent > written - 1)
    }

    @Test
    fun `a measure wider than the page is squeezed into it`() {
        var editing = start.lasting(Duration(16))
        repeat(16) { editing = editing.write(3).right() }
        val system = ScoreLayouter.layout(editing.score, 0, LayoutOptions(width = 28f, showNotation = false)).systems.first()
        assertTrue(system.spans.first().right <= 28f)
    }
}
