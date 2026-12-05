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

import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.playback.PlaybackTimeline
import com.pandulapeter.campfire.guitarpro.reader.GuitarProReader
import com.pandulapeter.campfire.guitarpro.writer.GuitarProWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class ScoreTracksTest {

    private val guitar = ScoreEditing(NewScore.of("Guitar", listOf(64, 59, 55, 50, 45, 40))).lasting(Duration(4))

    private val duet = guitar.write(3).addTrack("Bass", BASS).lasting(Duration(2)).write(5)

    private fun ScoreEditing.frets(trackIndex: Int) =
        score.tracks[trackIndex].measures.flatMap { measure -> measure.voices.first().flatMap { beat -> beat.notes.map { it.fret } } }

    @Test
    fun `a track added is silent, as long as the others, and the one written in`() {
        val added = guitar.write(3).addMeasure().addTrack("Bass", BASS)
        assertEquals(1, added.track)
        assertEquals(listOf(2, 2), added.score.tracks.map { it.measures.size })
        assertEquals(emptyList(), added.frets(1))
        assertEquals(listOf(3), added.frets(0))
    }

    @Test
    fun `what is written goes into the track written in alone`() {
        assertEquals(listOf(3), duet.frets(0))
        assertEquals(listOf(5), duet.frets(1))
    }

    @Test
    fun `a measure duplicated is every track's own`() {
        val twice = duet.duplicateMeasure()
        assertEquals(listOf(3, 3), twice.frets(0))
        assertEquals(listOf(5, 5), twice.frets(1))
    }

    @Test
    fun `another track is gone to on the beat sounding there`() {
        val onBass = duet.at(EditCursor(beat = 0, string = 4)).onTrack(0).at(EditCursor(beat = 1, string = 6)).onTrack(1)
        assertEquals(EditCursor(measure = 0, beat = 0, string = 4), onBass.cursor)
        assertSame(onBass, onBass.onTrack(5))
    }

    @Test
    fun `a track removed leaves the others, an undo brings it back, and the last one stays`() {
        val removed = duet.removeTrack()
        assertEquals(listOf("Guitar"), removed.score.tracks.map { it.name })
        assertSame(removed, removed.removeTrack())
        assertEquals(1, removed.undo().track)
        assertEquals(listOf(5), removed.undo().frets(1))
    }

    @Test
    fun `the tracks heard sound together and the cursor follows the one asked for`() {
        val both = PlaybackTimeline.build(duet.score, trackIndex = 0, heard = listOf(0, 1))
        assertEquals(listOf(48, 67), both.notes.map { it.pitch }.sorted())
        assertEquals(PlaybackTimeline.build(duet.score, 0).beats, both.beats)
        assertEquals(emptyList(), PlaybackTimeline.build(duet.score, 0, heard = emptyList()).notes)
    }

    @Test
    fun `a score of two tracks is read back as it was written`() {
        val read = GuitarProReader.read(GuitarProWriter.write(duet.score))
        assertEquals(duet.score.tracks.map { it.name to it.strings }, read.tracks.map { it.name to it.strings })
        assertEquals(listOf(5), read.tracks[1].measures.first().voices.first().flatMap { beat -> beat.notes.map { it.fret } })
    }

    private companion object {
        val BASS = listOf(43, 38, 33, 28)
    }
}
