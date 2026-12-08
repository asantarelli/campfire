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
import com.pandulapeter.campfire.chordpro.chords.ChordProChords
import com.pandulapeter.campfire.chordpro.model.ChordProBlock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.random.Random
import kotlin.test.assertTrue

class ProgressionTest {

    private val dMinor = ProgressionChord(2, "m")

    @Test
    fun `a new progression holds no chords`() {
        assertTrue(Progression.EMPTY.isEmpty)
        assertNull(Progression.EMPTY.sections.single().tonic)
        assertTrue(Progression.EMPTY.sections.single().suggestions.isEmpty())
    }

    @Test
    fun `a slash chord is named with its bass`() {
        assertEquals("Dm/C", ProgressionChord(2, "m", bass = 0).name())
        assertEquals("Bbmaj7", ProgressionChord(10, "maj7").name(preferFlats = true))
    }

    @Test
    fun `every suggestion and template chord is one the app reads`() {
        val chords = (0..11).flatMap { root ->
            ProgressionSuggestions.after(ProgressionChord(root, "m"), ProgressionChord(root, "m")) +
                ProgressionSuggestions.after(ProgressionChord(root), ProgressionChord(root))
        }.map { it.chord } + everyTemplateSong(0).flatMap { song -> song.sections.flatMap { it.steps }.mapNotNull { it.chord } } +
            (ProgressionChord.MAJOR_QUALITIES + ProgressionChord.MINOR_QUALITIES).map { ProgressionChord(0, it) }
        chords.forEach { assertNotNull(ChordProChords.parse(it.name()), it.name()) }
    }

    @Test
    fun `the way home is offered from the tonic's dominant`() {
        val branches = ProgressionSuggestions.after(ProgressionChord(9, "7"), dMinor)
        assertTrue(branches.any { it.chord == dMinor && it.role == ProgressionRole.RESOLUTION })
    }

    @Test
    fun `a section closes once its last chord leads back and then takes no more`() {
        val open = ProgressionSection(SectionKind.VERSE).adding(dMinor)
        assertFalse(open.canClose)
        val closed = open.adding(ProgressionChord(9, "7"))
        assertTrue(closed.canClose)
        val loop = closed.copy(isClosed = true)
        assertEquals(loop, loop.adding(dMinor))
        assertTrue(loop.suggestions.isEmpty())
        assertFalse(loop.cutAt(1).isClosed)
    }

    @Test
    fun `no template draws up the progression its author asked to leave out`() {
        // A minor tonic, the same over its flat seventh, a diminished seventh on the flat sixth and the dominant, in any key.
        val leftOut = listOf(0 to "m", 0 to "m", 8 to "dim7", 7 to "7")
        everyTemplateSong(2).forEach { song ->
            song.sections.forEach { section ->
                assertFalse(section.steps.mapNotNull { it.chord }.map { (it.root - 2).mod(12) to it.quality } == leftOut)
            }
        }
    }

    @Test
    fun `a full song has two different verses and an essential one a verse and a chorus`() {
        val full = ProgressionTemplates.song(ProgressionStyle.JAZZ, 0, ProgressionForm.FULL, Random(1))
        assertEquals(listOf(SectionKind.INTRO, SectionKind.VERSE, SectionKind.CHORUS, SectionKind.VERSE), full.sections.map { it.kind })
        assertTrue(full.sections[1].steps != full.sections[3].steps)
        val essential = ProgressionTemplates.song(ProgressionStyle.JAZZ, 0, ProgressionForm.ESSENTIAL, Random(1))
        assertEquals(listOf(SectionKind.VERSE, SectionKind.CHORUS), essential.sections.map { it.kind })
    }

    @Test
    fun `a section is copied after itself and its first chord is never silenced`() {
        val song = ProgressionTemplates.song(ProgressionStyle.ROCK, 0, ProgressionForm.ESSENTIAL, Random(1))
        assertEquals(song.sections[0], song.duplicating(0).sections[1])
        assertEquals(song.sections[0], song.sections[0].replacing(0, null))
        assertNull(song.sections[0].replacing(1, null).steps[1].chord)
    }

    /** Enough songs of every style that every verse and chorus of its templates is among them. */
    @Test
    fun `a beginner's song has only major, minor and seventh chords with no bass of their own`() {
        val chords = ProgressionStyle.entries
            .flatMap { style -> (0..60).map { ProgressionTemplates.song(style, 9, random = Random(it), level = ProgressionLevel.BEGINNER) } }
            .flatMap { it.sections }
            .flatMap { it.steps }
            .mapNotNull { it.chord }
        assertTrue(chords.all { it.quality in setOf("", "m", "7") && it.bass == null })
    }

    @Test
    fun `a style has many songs to draw up`() {
        val songs = (0..60).map { ProgressionTemplates.song(ProgressionStyle.POP, 0, random = Random(it)) }
        assertTrue(songs.distinct().size > 20)
    }

    private fun everyTemplateSong(root: Int) = ProgressionStyle.entries.flatMap { style ->
        ProgressionLevel.entries.flatMap { level -> (0..60).map { ProgressionTemplates.song(style, root, random = Random(it), level = level) } }
    }

    @Test
    fun `every rhythm fits its bar`() {
        val voicing = dMinor.voicing()
        ProgressionRhythm.entries.forEach { rhythm ->
            val strikes = rhythm.bar(voicing)
            assertTrue(strikes.isNotEmpty() && strikes.all { it.beat >= 0 && it.beat + it.length <= ProgressionRhythm.BEATS + 0.001 }, "$rhythm")
        }
    }

    @Test
    fun `the song it makes is read back with a section per loop`() {
        val progression = ProgressionTemplates.song(ProgressionStyle.ROCK, 0, ProgressionForm.ESSENTIAL, Random(0))
        val text = ProgressionChordPro.text(progression, preferFlats = true, tempo = 90) { "Part ${it + 1}" }
        val song = ChordProParser.parse(text)
        assertEquals(2, song.blocks.filterIsInstance<ChordProBlock.Section>().size)
        assertEquals(progression.sections[0].tonic?.name(preferFlats = true), song.metadata.key)
        assertTrue("{start_of_chorus: Part 2 (x2)}" in text)
    }
}
