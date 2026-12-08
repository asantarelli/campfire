/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.writer

import com.pandulapeter.campfire.guitarpro.model.Beat
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Bend
import com.pandulapeter.campfire.guitarpro.model.BendPoint
import com.pandulapeter.campfire.guitarpro.model.ChordShape
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.MeasureHeader
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteEffects
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.model.Slide
import com.pandulapeter.campfire.guitarpro.model.Track
import com.pandulapeter.campfire.guitarpro.model.TrackSound
import com.pandulapeter.campfire.guitarpro.reader.GuitarProReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GuitarProWriterTest {

    private fun note(string: Int, fret: Int, effects: NoteEffects = NoteEffects(), kind: NoteKind = NoteKind.NORMAL) =
        Note(string = string, fret = fret, kind = kind, effects = effects)

    /** Beats one after the other from [start], which is how a reader places them. */
    private fun beats(start: Int, vararg beats: Beat): List<Beat> {
        var at = start
        return beats.map { beat -> beat.copy(start = at).also { at += beat.duration.ticks } }
    }

    private fun beat(value: Int, vararg notes: Note) = Beat(start = 0, duration = Duration(value), status = BeatStatus.NORMAL, notes = notes.toList())

    private val rest = Beat(start = 0, duration = Duration(1), status = BeatStatus.REST, notes = emptyList())

    private fun scoreOf(headers: List<MeasureHeader>, vararg tracks: List<List<Beat>>): Score = Score(
        title = "Canción de prueba",
        artist = "Nadie",
        tempo = 96,
        headers = headers,
        tracks = tracks.mapIndexed { index, measures ->
            Track(
                name = "Pista ${index + 1}",
                strings = if (index == 0) listOf(64, 59, 55, 50, 45, 40) else listOf(43, 38, 33, 28),
                capo = index * 2,
                isPercussion = false,
                measures = measures.map { Measure(listOf(it, emptyList())) },
            )
        },
    )

    private fun header(index: Int, numerator: Int = 4, denominator: Int = 4) =
        MeasureHeader(numerator = numerator, denominator = denominator, start = QUARTER_TICKS + index * QUARTER_TICKS * 4)

    private fun assertWrittenAndReadBack(score: Score) = assertEquals(score, GuitarProReader.read(GuitarProWriter.write(score)))

    @Test
    fun `figures, rests, chords, texts and tempo changes are read back`() {
        val first = beats(
            QUARTER_TICKS,
            beat(4, note(1, 0), note(2, 1)).copy(chord = "Am", chordShape = ChordShape(1, listOf(0, 1, 2, 2, 0, -1))),
            beat(8, note(6, 5)).copy(chord = "F", text = "ritardando"),
            beat(8, note(3, 2)).copy(tempo = 72),
            beat(4).copy(status = BeatStatus.REST),
            beat(4, note(4, 24)).copy(duration = Duration(4)),
        )
        val second = beats(
            QUARTER_TICKS * 5,
            beat(4, note(1, 3)).copy(duration = Duration(4, isDotted = true)),
            beat(16, note(2, 3)).copy(duration = Duration(8)),
            beat(8, note(2, 5)).copy(duration = Duration(8, enters = 3, times = 2)),
        )
        assertWrittenAndReadBack(scoreOf(listOf(header(0), header(1)), listOf(first, second)))
    }

    @Test
    fun `the effects of the notes are read back`() {
        val measure = beats(
            QUARTER_TICKS,
            beat(8, note(1, 5, NoteEffects(hammer = true, letRing = true, accent = true))),
            beat(8, note(1, 7, NoteEffects(slide = Slide.OUT_UP, vibrato = true, ghost = true))),
            beat(8, note(1, 7, kind = NoteKind.TIE)),
            beat(8, note(2, 0, NoteEffects(palmMute = true, heavyAccent = true), NoteKind.DEAD)),
            beat(8, note(3, 12, NoteEffects(harmonic = true, trill = true))),
            beat(8, note(3, 7, NoteEffects(bend = Bend(listOf(BendPoint(0, 0), BendPoint(6, 4), BendPoint(12, 4))), grace = 5))),
        )
        assertWrittenAndReadBack(scoreOf(listOf(header(0)), listOf(measure)))
    }

    @Test
    fun `measures keep their signature, repeats, marker and key, in two tracks`() {
        val headers = listOf(
            header(0).copy(isRepeatOpen = true, marker = "Estribillo", keyChange = -1),
            header(1).copy(repeatClose = 1, hasDoubleBar = true),
            MeasureHeader(numerator = 6, denominator = 8, repeatAlternative = 2, start = QUARTER_TICKS * 9),
        )
        val measures = listOf(
            beats(QUARTER_TICKS, rest),
            beats(QUARTER_TICKS * 5, rest),
            beats(QUARTER_TICKS * 9, rest.copy(duration = Duration(2, isDotted = true))),
        )
        assertWrittenAndReadBack(scoreOf(headers, measures, measures))
    }

    @Test
    fun `the sound of each track is read back`() {
        val measure = beats(QUARTER_TICKS, beat(1, note(1, 0)))
        val base = scoreOf(listOf(header(0)), listOf(measure))
        assertWrittenAndReadBack(base.copy(tracks = TrackSound.entries.map { base.tracks.single().copy(name = it.name, sound = it) }))
    }

    @Test
    fun `text outside Latin-1 is read back`() {
        assertWrittenAndReadBack(scoreOf(listOf(header(0)), listOf(beats(QUARTER_TICKS, rest))).copy(title = "Erdő ♯", artist = "Kőbánya"))
    }

    @Test
    fun `a track without one of the measures is refused`() {
        val score = scoreOf(listOf(header(0)), listOf(beats(QUARTER_TICKS, rest)))
        assertFailsWith<IllegalArgumentException> { GuitarProWriter.write(score.copy(headers = listOf(header(0), header(1)))) }
    }
}
