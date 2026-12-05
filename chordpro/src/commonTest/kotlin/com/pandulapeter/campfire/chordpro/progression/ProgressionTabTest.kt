/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.chordpro.progression

import com.pandulapeter.campfire.chordpro.ChordProParser
import com.pandulapeter.campfire.chordpro.chords.ChordProTransposer
import com.pandulapeter.campfire.chordpro.model.ChordTuning
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProgressionTabTest {

    private val c = ProgressionChord(0)
    private val openC = listOf(null, 3, 2, 0, 1, 0)

    private fun bar(rhythm: ProgressionRhythm, frets: List<Int?> = openC, tuning: ChordTuning = ChordTuning.GUITAR, chord: ProgressionChord = c) =
        ProgressionTab.bar(rhythm, chord, frets, tuning)

    @Test
    fun `an arpeggio climbs from the thumb through the fingers and back`() {
        val played = bar(ProgressionRhythm.ARPEGGIO).map { it.notes.single() }
        assertEquals(listOf(1, 2, 3, 4, 5, 4, 3, 2), played.map { it.string })
        assertEquals("ppimamip", played.joinToString("") { it.finger!!.letter })
    }

    @Test
    fun `a muted string is never played`() {
        ProgressionRhythm.entries.filter { it != ProgressionRhythm.WALKING_BASS && it != ProgressionRhythm.BOLERO }.forEach { rhythm ->
            assertTrue(bar(rhythm).flatMap { it.notes }.none { it.string == 0 }, rhythm.name)
        }
    }

    @Test
    fun `a strum crosses the strings down and up again without the bass`() {
        val strikes = bar(ProgressionRhythm.UP_AND_DOWN)
        assertEquals(StrumDirection.DOWN, strikes[0].stroke)
        assertEquals(listOf(1, 2, 3, 4, 5), strikes[0].notes.map { it.string })
        assertEquals(StrumDirection.UP, strikes[1].stroke)
        assertEquals(listOf(5, 4, 3, 2), strikes[1].notes.map { it.string })
    }

    @Test
    fun `the bolero alternates the bass with the fifth below it`() {
        val strikes = bar(ProgressionRhythm.BOLERO)
        val bass = strikes[0].notes.single()
        val alternate = strikes[3].notes.single()
        assertEquals(48, bass.pitch)
        assertEquals(43, alternate.pitch)
        assertEquals(0 to 3, alternate.string to alternate.fret)
        assertEquals("ima", strikes[1].notes.joinToString("") { it.finger!!.letter })
    }

    @Test
    fun `a walking bass goes through the third and the fifth to the note under the octave`() {
        val notes = bar(ProgressionRhythm.WALKING_BASS).map { it.notes.single() }
        assertEquals(listOf(48, 52, 55, 59), notes.map { it.pitch })
        notes.forEach { assertEquals(it.pitch, ChordTuning.GUITAR.strings[it.string] + it.fret) }
        assertTrue(notes.all { it.fret <= 4 }, notes.toString())
    }

    @Test
    fun `the thumb takes the lowest note of a re-entrant instrument`() {
        val first = bar(ProgressionRhythm.ARPEGGIO, listOf(0, 0, 0, 3), ChordTuning.UKULELE).first().notes.single()
        assertEquals(1 to 60, first.string to first.pitch)
    }

    @Test
    fun `what is heard is what is drawn`() {
        val strikes = bar(ProgressionRhythm.BALLAD)
        assertEquals(strikes.flatMap { it.notes.map { note -> note.pitch } }, ProgressionTab.sounds(strikes).flatMap { it.pitches })
    }

    @Test
    fun `plucked notes of one moment share a column`() {
        val columns = ProgressionTab.columns(bar(ProgressionRhythm.BALLAD))
        assertEquals(ProgressionTab.SLOTS, columns.size)
        assertEquals(4, columns[0]!!.notes.size)
        assertEquals(null, columns[1])
    }

    @Test
    fun `a shape that sounds nothing has no tablature`() {
        assertTrue(bar(ProgressionRhythm.STRUM, List(6) { null }).isEmpty())
    }

    @Test
    fun `the song made of a progression writes a bar of tablature for each chord`() {
        val section = ProgressionSection(SectionKind.VERSE, rhythm = ProgressionRhythm.ARPEGGIO).adding(c).adding(c)
        val progression = Progression(listOf(section, section.copy(kind = SectionKind.CHORUS)))
        val text = ProgressionChordPro.text(progression, preferFlats = false, tempo = 90, tuning = ChordTuning.GUITAR, shapeOf = { openC }) { "Part" }
        assertEquals(1, Regex.fromLiteral("{start_of_tab-guitar}").findAll(text).count())
        assertTrue(
            text.contains(
                """
                |   C
                |e|-------------0-----------|
                |B|----------1-----1--------|
                |G|-------0-----------0-----|
                |D|----2-----------------2--|
                |A|-3-----------------------|
                |E|-------------------------|
                |   p  p  i  m  a  m  i  p
                """.trimMargin(),
            ),
            text,
        )
    }

    @Test
    fun `strings plucked together have their fingers one under the other`() {
        val section = ProgressionSection(SectionKind.VERSE, rhythm = ProgressionRhythm.BALLAD).adding(c)
        val text = ProgressionChordPro.text(Progression(listOf(section)), preferFlats = false, tempo = 90, tuning = ChordTuning.GUITAR, shapeOf = { openC }) { "Verse" }
        val fingers = """
            |   p
            |   i     i     i     i
            |   m     m     m     m
            |   a     a     a     a
        """.trimMargin()
        assertTrue(text.contains(fingers), text)
        assertTrue(ChordProTransposer.transposeText(text, 2).contains(fingers), ChordProTransposer.transposeText(text, 2))
    }

    @Test
    fun `transposing the song moves the tablature and leaves the fingers alone`() {
        val section = ProgressionSection(SectionKind.VERSE, rhythm = ProgressionRhythm.ARPEGGIO).adding(c)
        val text = ProgressionChordPro.text(Progression(listOf(section)), preferFlats = false, tempo = 90, tuning = ChordTuning.GUITAR, shapeOf = { openC }) { "Verse" }
        val moved = ChordProTransposer.transposeText(text, 2)
        assertTrue(moved.contains("   p  p  i  m  a  m  i  p"), moved)
        assertTrue(moved.contains("|-5-"), moved)
        assertTrue(ChordProParser.parse(moved).blocks.isNotEmpty())
    }
}
