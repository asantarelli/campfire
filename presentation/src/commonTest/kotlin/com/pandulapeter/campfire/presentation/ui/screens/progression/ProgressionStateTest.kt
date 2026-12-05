/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.progression

import com.pandulapeter.campfire.chordpro.progression.Progression
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.chordpro.progression.ProgressionRhythm
import com.pandulapeter.campfire.chordpro.progression.ProgressionStyle
import com.pandulapeter.campfire.chordpro.progression.ProgressionTab
import com.pandulapeter.campfire.chordpro.progression.ProgressionTemplates
import com.pandulapeter.campfire.chordpro.progression.SectionKind
import com.pandulapeter.campfire.chordpro.chords.ChordNotation
import com.pandulapeter.campfire.chordpro.model.ChordTuning
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.random.Random

class ProgressionStateTest {

    private val chord = ProgressionChord(root = 9, quality = "m")

    @Test
    fun `the tree starts with no chord in it`() {
        assertTrue(ProgressionState().progression.isEmpty)
    }

    @Test
    fun `an undo takes the last change back`() {
        val state = ProgressionState()
        state.changeSection { adding(chord) }

        state.undo()

        assertEquals(Progression.EMPTY, state.progression)
        assertFalse(state.canUndo)
    }

    @Test
    fun `an added section is the one looked at, and removing it goes back`() {
        val state = ProgressionState()

        state.addSection(SectionKind.CHORUS)
        assertEquals(1, state.sectionIndex)

        state.removeSection()
        assertEquals(0, state.sectionIndex)
        assertEquals(1, state.progression.sections.size)
    }

    @Test
    fun `changing how long a step is held keeps it selected`() {
        val state = ProgressionState()
        state.changeSection { adding(chord) }
        state.changeSection { adding(chord) }
        state.selectedStep = 0

        state.changeSection { holding(0, 2) }

        assertEquals(0, state.selectedStep)
    }

    @Test
    fun `a song is played with its repeats and a section on its own once`() {
        val song = ProgressionTemplates.song(ProgressionStyle.POP, root = 0, random = Random(1))

        assertEquals(4, progressionBars(song, listOf(1), withRepeats = false).size)
        assertEquals(28, progressionBars(song, song.sections.indices.toList(), withRepeats = true).size)
    }

    @Test
    fun `a random song takes what was asked for and brings the rest, and an undo takes it back`() {
        val state = ProgressionState()

        state.generate(RandomOptions(style = ProgressionStyle.ROCK, keyIndex = 4), Random(1))

        assertEquals(ProgressionStyle.ROCK.tempo, state.tempo)
        assertEquals(4, state.keyIndex)
        assertEquals(4, state.progression.sections.size)
        state.undo()
        assertTrue(state.progression.isEmpty)
    }

    @Test
    fun `a random key is one of the natural notes`() {
        val state = ProgressionState()

        repeat(30) {
            state.generate(RandomOptions(tempo = 120), Random(it))
            assertTrue(state.keyIndex in listOf(0, 2, 4, 5, 7, 9, 11))
            assertEquals(120, state.tempo)
        }
    }

    @Test
    fun `a step held for several bars is played in each of them`() {
        val state = ProgressionState()
        state.changeSection { adding(chord) }
        state.changeSection { holding(0, 3) }

        val bars = progressionBars(state.progression, listOf(0), withRepeats = false)

        assertEquals(listOf(0, 0, 0), bars.map { it.step })
    }

    @Test
    fun `a bar of a chord sounds the notes of the shape drawn for it`() {
        val chords = ProgressionChords(preferFlats = false, notation = ChordNotation.STANDARD, tuning = ChordTuning.GUITAR, storedShapes = emptyMap())
        val c = ProgressionChord(root = 0)

        assertEquals(listOf(48, 52, 55, 60, 64), chords.pitchesOf(c))
        assertEquals(
            ProgressionTab.sounds(chords.strikesOf(ProgressionRhythm.ARPEGGIO, c)),
            chords.soundOf(ProgressionRhythm.ARPEGGIO, c),
        )
    }

    @Test
    fun `a keyboard has no tablature and sounds its keys`() {
        val chords = ProgressionChords(preferFlats = false, notation = ChordNotation.STANDARD, tuning = ChordTuning.KEYBOARD, storedShapes = emptyMap())
        val c = ProgressionChord(root = 0)

        assertTrue(chords.strikesOf(ProgressionRhythm.STRUM, c).isEmpty())
        assertEquals(listOf(48, 52, 55), chords.pitchesOf(c))
    }

    @Test
    fun `the strings struck last stay lit until the next ones`() {
        val chords = ProgressionChords(preferFlats = false, notation = ChordNotation.STANDARD, tuning = ChordTuning.GUITAR, storedShapes = emptyMap())
        val strikes = chords.strikesOf(ProgressionRhythm.BALLAD, ProgressionChord(root = 0))

        assertEquals(4, soundingStrings(strikes, 0).size)
        assertEquals(soundingStrings(strikes, 2), soundingStrings(strikes, 3))
    }

    @Test
    fun `keys with flats in their signature are spelled with flats`() {
        assertTrue(prefersFlats(ProgressionChord(root = 2, quality = "m")))
        assertTrue(prefersFlats(ProgressionChord(root = 5, quality = "")))
        assertFalse(prefersFlats(ProgressionChord(root = 4, quality = "m")))
    }
}
