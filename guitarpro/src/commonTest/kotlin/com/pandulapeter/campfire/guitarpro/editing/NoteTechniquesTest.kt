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

import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.Slide
import com.pandulapeter.campfire.guitarpro.reader.GuitarProReader
import com.pandulapeter.campfire.guitarpro.writer.GuitarProWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NoteTechniquesTest {

    private val blank = ScoreEditing(NewScore.of("Guitar", listOf(64, 59, 55, 50, 45, 40)))

    @Test
    fun `a technique takes a note, and switching it again takes it away`() {
        assertFalse(blank.canApply(NoteTechnique.VIBRATO))
        assertEquals(blank, blank.toggle(NoteTechnique.VIBRATO))
        val vibrating = blank.write(5).toggle(NoteTechnique.VIBRATO)
        assertTrue(vibrating.has(NoteTechnique.VIBRATO))
        assertFalse(vibrating.toggle(NoteTechnique.VIBRATO).has(NoteTechnique.VIBRATO))
    }

    @Test
    fun `a tie writes the note it holds and follows its fret`() {
        val tied = blank.write(5).right().toggle(NoteTechnique.TIE)
        assertEquals(NoteKind.TIE, tied.note?.kind)
        assertEquals(5, tied.note?.fret)
        val moved = tied.left().write(7).right()
        assertEquals(7, moved.note?.fret)
        assertEquals(NoteKind.TIE, moved.note?.kind)
        assertEquals(NoteKind.NORMAL, tied.left().erase().right().note?.kind)
    }

    @Test
    fun `a tie takes a note just before on its string`() {
        assertFalse(blank.write(5).canApply(NoteTechnique.TIE))
        assertFalse(blank.write(5).right().down().canApply(NoteTechnique.TIE))
    }

    @Test
    fun `writing another fret keeps how the note is played`() {
        val written = blank.write(1).toggle(NoteTechnique.PALM_MUTE).write(12)
        assertEquals(12, written.note?.fret)
        assertTrue(written.has(NoteTechnique.PALM_MUTE))
    }

    @Test
    fun `a slide and a hammer-on, and let ring and palm mute, take each other's place`() {
        val note = blank.write(3)
        val slid = note.toggle(NoteTechnique.HAMMER).toggle(NoteTechnique.SLIDE)
        assertEquals(Slide.SHIFT, slid.note?.effects?.slide)
        assertFalse(slid.has(NoteTechnique.HAMMER))
        assertFalse(slid.toggle(NoteTechnique.HAMMER).has(NoteTechnique.SLIDE))
        val ringing = note.toggle(NoteTechnique.PALM_MUTE).toggle(NoteTechnique.LET_RING)
        assertFalse(ringing.has(NoteTechnique.PALM_MUTE))
    }

    @Test
    fun `every technique and the words of a beat are read back from the file`() {
        var editing = blank.write(3).text("Hola mundo")
        NoteTechnique.entries.filter { it != NoteTechnique.TIE }.forEach { technique ->
            editing = editing.right().write(2).toggle(technique)
        }
        editing = editing.right().toggle(NoteTechnique.TIE)
        assertEquals(editing.score.tracks, GuitarProReader.read(GuitarProWriter.write(editing.score)).tracks)
    }
}
