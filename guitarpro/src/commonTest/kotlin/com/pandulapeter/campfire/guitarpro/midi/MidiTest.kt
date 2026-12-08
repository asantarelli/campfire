/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.midi

import com.pandulapeter.campfire.guitarpro.editing.withTiming
import com.pandulapeter.campfire.guitarpro.model.Beat
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.MeasureHeader
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteEffects
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.model.Track
import com.pandulapeter.campfire.guitarpro.model.TrackSound
import com.pandulapeter.campfire.guitarpro.playback.PlaybackTimeline
import com.pandulapeter.campfire.guitarpro.reader.GuitarProException
import com.pandulapeter.campfire.guitarpro.reader.GuitarProReader
import com.pandulapeter.campfire.guitarpro.song.ScoreSongText
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MidiTest {

    private val guitar = listOf(64, 59, 55, 50, 45, 40)
    private val bass = listOf(43, 38, 33, 28)

    private fun beat(duration: Duration, vararg notes: Note, tempo: Int? = null) =
        Beat(0, duration, if (notes.isEmpty()) BeatStatus.REST else BeatStatus.NORMAL, notes.toList(), tempo = tempo)

    private fun note(string: Int, fret: Int, kind: NoteKind = NoteKind.NORMAL) = Note(string, fret, kind, NoteEffects())

    private fun track(name: String, strings: List<Int>, sound: TrackSound, vararg measures: List<Beat>, isPercussion: Boolean = false) =
        Track(name, strings, 0, isPercussion, measures.map { Measure(listOf(it, emptyList())) }, sound)

    private fun score(vararg tracks: Track) = Score(
        title = "Prueba",
        tempo = 100,
        key = 1,
        headers = List(tracks.first().measures.size) { MeasureHeader(4, 4) },
        tracks = tracks.toList(),
    ).withTiming()

    /** The track, the time and the pitch of every note heard, which is what a MIDI file has to keep. */
    private fun heard(score: Score) = score.tracks.indices.flatMap { index ->
        PlaybackTimeline.build(score, index).notes
            .sortedWith(compareBy({ it.startMs.roundToInt() }, { it.pitch }))
            .map { listOf(index, it.startMs.roundToInt(), it.durationMs.roundToInt(), it.pitch) }
    }

    @Test
    fun `a score written as MIDI and read back sounds the same notes at the same times`() {
        val quarter = Duration(4)
        val eighth = Duration(8)
        val triplet = Duration(8, enters = 3, times = 2)
        val written = score(
            track(
                "Guitarra",
                guitar,
                TrackSound.TWELVE_STRING,
                listOf(beat(eighth, note(1, 0)), beat(eighth, note(2, 1)), beat(triplet, note(3, 2)), beat(triplet, note(3, 4)), beat(triplet, note(3, 5)), beat(Duration(2), note(6, 3), note(5, 2), note(4, 0))),
                listOf(beat(quarter, note(1, 3)), beat(quarter), beat(Duration(2), note(1, 5), tempo = 140)),
            ),
            track(
                "Bajo",
                bass,
                TrackSound.BASS,
                listOf(beat(Duration(1), note(4, 3))),
                listOf(beat(Duration(1), note(4, 3, NoteKind.TIE))),
            ),
        )

        val read = MidiReader.read(MidiWriter.write(written))

        assertEquals("Prueba", read.title)
        assertEquals(100, read.tempo)
        assertEquals(1, read.key)
        assertEquals(listOf("Guitarra", "Bajo"), read.tracks.map { it.name })
        assertEquals(listOf(TrackSound.TWELVE_STRING, TrackSound.BASS), read.tracks.map { it.sound })
        assertEquals(listOf(guitar, bass), read.tracks.map { it.strings })
        assertEquals(heard(written), heard(read))
    }

    @Test
    fun `a repeat is written out as it is played and section names are kept`() {
        val measure = listOf(beat(Duration(1), note(1, 0)))
        val written = score(track("Guitarra", guitar, TrackSound.STEEL, measure)).let { score ->
            score.copy(headers = listOf(score.headers.single().copy(isRepeatOpen = true, repeatClose = 3, marker = "Estribillo")))
        }
        val read = MidiReader.read(MidiWriter.write(written))
        assertEquals(3, read.headers.size)
        assertEquals("Estribillo", read.headers.first().marker)
    }

    @Test
    fun `a drum track goes through the percussion channel and stays one`() {
        val drums = listOf(0, 0, 0, 0, 0, 0)
        val written = score(
            track(
                "Batería",
                drums,
                TrackSound.STEEL,
                listOf(beat(Duration(4), note(1, 36), note(2, 42)), beat(Duration(4), note(1, 38)), beat(Duration(2), note(1, 36))),
                isPercussion = true,
            ),
        )
        val read = MidiReader.read(MidiWriter.write(written))
        assertTrue(read.tracks.single().isPercussion)
        fun strokes(score: Score) = PlaybackTimeline.build(score, 0).hits.map { it.startMs.roundToInt() to it.drum }.toSet()
        assertEquals(strokes(written), strokes(read))
    }

    @Test
    fun `notes played a little early or late are written on their figures`() {
        // A format 0 file of a quarter of 480 ticks: four quarters, each a few ticks off and let go early.
        val events = listOf(
            0 to listOf(0x90, 64, 90),
            440 to listOf(0x80, 64, 0),
            52 to listOf(0x90, 65, 90),
            450 to listOf(0x90, 65, 0),
            20 to listOf(0x90, 67, 90),
            430 to listOf(0x80, 67, 0),
            48 to listOf(0x90, 69, 90),
            480 to listOf(0x80, 69, 0),
        )
        val beats = MidiReader.read(file(480, events)).tracks.single().measures.single().voices.first()
        assertEquals(List(4) { 4 }, beats.map { it.duration.value })
        assertEquals(listOf(64, 65, 67, 69), beats.map { beat -> beat.notes.single().let { guitar[it.string - 1] + it.fret } })
    }

    @Test
    fun `a note held across the bar line is tied`() {
        val read = MidiReader.read(file(480, listOf(1440 to listOf(0x90, 64, 90), 960 to listOf(0x80, 64, 0))))
        val kinds = read.tracks.single().measures.map { measure -> measure.voices.first().flatMap { it.notes }.map { it.kind } }
        assertEquals(listOf(listOf(NoteKind.NORMAL), listOf(NoteKind.TIE)), kinds)
    }

    @Test
    fun `a MIDI file is imported as a score song holding a Guitar Pro file`() {
        val text = ScoreSongText.of(MidiWriter.write(score(track("Guitarra", guitar, TrackSound.NYLON, listOf(beat(Duration(1), note(1, 0)))))), "archivo")
        assertNotNull(text)
        assertTrue(text.startsWith("{title: Prueba}"))
        val custom = Regex("""\{meta: (\S+) (\S+)}""").findAll(text).groupBy({ it.groupValues[1] }, { it.groupValues[2] })
        val held = GuitarProReader.read(assertNotNull(ScoreSongText.bytesOf(custom)))
        assertEquals(TrackSound.NYLON, held.tracks.single().sound)
    }

    @Test
    fun `a file with no note or cut short is refused`() {
        assertFailsWith<GuitarProException> { MidiReader.read(file(480, emptyList())) }
        assertFailsWith<GuitarProException> { MidiReader.read(file(480, listOf(0 to listOf(0x90, 64, 90))).copyOf(10)) }
    }

    /** A file of format 0 with one track of [events], each so many ticks after the one before it. */
    private fun file(division: Int, events: List<Pair<Int, List<Int>>>): ByteArray {
        val out = MidiBytes()
        out.text("MThd")
        out.number(6, bytes = 4)
        out.number(0, bytes = 2)
        out.number(1, bytes = 2)
        out.number(division, bytes = 2)
        var tick = 0
        val timed = events.map { (delta, data) -> MidiEvent(delta.let { tick += it; tick }, 0, ByteArray(data.size) { data[it].toByte() }) }
        out.track(timed, tick)
        return out.toByteArray()
    }
}
