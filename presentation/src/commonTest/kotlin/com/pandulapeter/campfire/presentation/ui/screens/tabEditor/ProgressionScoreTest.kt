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

import com.pandulapeter.campfire.chordpro.model.ChordTuning
import com.pandulapeter.campfire.chordpro.progression.Progression
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.chordpro.progression.ProgressionRhythm
import com.pandulapeter.campfire.chordpro.progression.ProgressionSection
import com.pandulapeter.campfire.chordpro.progression.ProgressionStep
import com.pandulapeter.campfire.chordpro.progression.ProgressionTab
import com.pandulapeter.campfire.chordpro.progression.SectionKind
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.playback.PlaybackTimeline
import com.pandulapeter.campfire.guitarpro.reader.GuitarProReader
import com.pandulapeter.campfire.guitarpro.writer.GuitarProWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgressionScoreTest {

    private val tuning = ChordTuning.GUITAR

    private val chord = ProgressionChord(root = 0)

    /** C major as a guitar holds it, from the lowest string. */
    private val shape = listOf(null, 3, 2, 0, 1, 0)

    private fun score(rhythm: ProgressionRhythm, bassName: String? = "Bass"): Score? {
        val section = ProgressionSection(SectionKind.VERSE, listOf(ProgressionStep(chord, bars = 2), ProgressionStep(null)), rhythm, repeats = 2)
        return progressionScore(
            progression = Progression(listOf(section)),
            tempo = 100,
            tuning = tuning,
            trackName = "Guitar",
            bassName = bassName,
            strikesOf = { played, held -> ProgressionTab.bar(played, held, shape, tuning) },
            chordName = { it.name() },
            sectionName = { "Verse" },
        )
    }

    @Test
    fun `every rhythm fills every measure of both tracks`() {
        ProgressionRhythm.entries.forEach { rhythm ->
            val score = assertNotNull(score(rhythm))
            assertEquals(3, score.headers.size)
            score.tracks.forEach { track ->
                track.measures.forEachIndexed { index, measure ->
                    assertEquals(score.headers[index].length, measure.voices.first().sumOf { it.duration.ticks }, "$rhythm ${track.name} $index")
                }
            }
        }
    }

    @Test
    fun `the notes of the shape are the notes heard, and the bass gives the root and the fifth`() {
        val score = assertNotNull(score(ProgressionRhythm.STRUM))
        val guitar = PlaybackTimeline.build(score, 0).notes.map { it.pitch }.toSet()
        val held = shape.mapIndexedNotNull { string, fret -> fret?.let { tuning.strings[string] + it } }.toSet()
        assertEquals(held, guitar)
        assertEquals(setOf(36, 43), PlaybackTimeline.build(score, 1).notes.map { it.pitch }.toSet())
    }

    @Test
    fun `a section is marked, named by its chords and repeated`() {
        val score = assertNotNull(score(ProgressionRhythm.ARPEGGIO, bassName = null))
        assertEquals(1, score.tracks.size)
        assertEquals("Verse", score.headers.first().marker)
        assertEquals("C", score.tracks.first().measures.first().voices.first().first().chord)
        assertEquals(6, PlaybackTimeline.build(score, 0).measures.size)
        assertTrue(GuitarProReader.read(GuitarProWriter.write(score)).headers.size == 3)
    }

    @Test
    fun `a song with no chord makes no score`() {
        assertNull(
            progressionScore(Progression.EMPTY, 90, tuning, "Guitar", null, { _, _ -> emptyList() }, { it.name() }, { "" }),
        )
    }
}
