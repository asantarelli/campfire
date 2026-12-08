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

import com.pandulapeter.campfire.guitarpro.editing.writable
import com.pandulapeter.campfire.guitarpro.model.MeasureHeader
import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.model.Track
import com.pandulapeter.campfire.guitarpro.model.TrackSound
import com.pandulapeter.campfire.guitarpro.reader.GuitarProException

/**
 * A Standard MIDI File as a score. A MIDI file says what was played and not how it is written, so this is a transcription: times
 * are rounded to figures ([MidiGrid]), notes are put on strings ([MidiStrings]), and a channel of a track is a track of the score.
 */
public object MidiReader {

    private const val MAX_TRACKS = 16
    private const val DEFAULT_BPM = 120

    /** Whether [bytes] start as a MIDI file does. */
    public fun reads(bytes: ByteArray): Boolean = bytes.size >= 4 && bytes.decodeToString(0, 4) == "MThd"

    /** @throws GuitarProException where [bytes] are not such a file, are damaged, or hold no note. */
    public fun read(bytes: ByteArray): Score {
        val song = MidiParser(bytes).parse()
        val parts = song.parts.filter { it.notes.isNotEmpty() }.take(MAX_TRACKS)
        if (parts.isEmpty()) throw GuitarProException(GuitarProException.Reason.CORRUPT)
        val written = parts.map { part ->
            val grid = MidiGrid(part.notes.map { it.start })
            val strings = MidiStrings.tuningOf(part)
            fit(part, grid)
            Written(part, grid, strings, MidiStrings.place(part.notes, strings, part.isPercussion))
        }
        val headers = headersOf(song, written.maxOf { part -> part.notes.maxOfOrNull { it.end } ?: 0 })
        val length = headers.sumOf { it.length }
        // What a file says before its second quarter is the tempo it starts in; what it says later is a change.
        val firstTempo = song.tempos.keys.filter { it < QUARTER_TICKS }.maxOrNull()?.let { song.tempos.getValue(it) }
        val grid = written.first().grid
        val tempos = song.tempos.entries.sortedBy { it.key }
            .filter { it.key >= QUARTER_TICKS && it.key < length }
            .associate { grid.snapped(it.key) to it.value }
        return Score(
            title = song.title,
            tempo = firstTempo ?: DEFAULT_BPM,
            key = song.keys.entries.minByOrNull { it.key }?.value ?: 0,
            headers = headers,
            tracks = written.mapIndexed { index, part ->
                Track(
                    name = part.source.name.ifEmpty { if (part.source.isPercussion) "Drums" else "Track ${index + 1}" },
                    strings = part.strings,
                    capo = 0,
                    isPercussion = part.source.isPercussion,
                    measures = measuresOf(part.notes, headers, part.grid, if (index == 0) tempos else emptyMap()),
                    sound = soundOf(part.source, part.strings),
                )
            },
        ).writable()
    }

    private class Written(val source: MidiPart, val grid: MidiGrid, val strings: List<Int>, val notes: List<MidiNote>)

    /**
     * Moves the notes of [part] onto the [grid]. A note let go a little early, or held a little over, lasts up to the next one,
     * while a silence of more than a quarter of the way there is a rest; a drum is only struck, so it lasts up to the next stroke
     * whatever the file says.
     */
    private fun fit(part: MidiPart, grid: MidiGrid) {
        val notes = part.notes
        for (note in notes) {
            val end = grid.snapped(note.end)
            note.start = grid.snapped(note.start)
            note.end = if (end > note.start) end else note.start + grid.step(note.start)
        }
        var next = Int.MAX_VALUE
        var later = Int.MAX_VALUE
        for (index in notes.indices.reversed()) {
            val note = notes[index]
            if (note.start < later) {
                next = later
                later = note.start
            }
            if (part.isPercussion) {
                note.end = minOf(next, note.start + QUARTER_TICKS)
            } else if (next != Int.MAX_VALUE) {
                if (note.end < next && next - note.end <= maxOf(QUARTER_TICKS / 8, (next - note.start) / 4)) note.end = next
                if (note.end > next && note.end - next < QUARTER_TICKS / 4) note.end = next
            }
        }
    }

    /** As many measures as it takes to reach [last], each of the signature in force where it starts. */
    private fun headersOf(song: MidiSong, last: Int): List<MeasureHeader> {
        val signatures = song.signatures.entries.sortedBy { it.key }
        val keys = song.keys.entries.sortedBy { it.key }
        val headers = ArrayList<MeasureHeader>()
        var at = 0
        var key = keys.firstOrNull()?.value ?: 0
        while (at < last || headers.isEmpty()) {
            val (numerator, denominator) = signatures.lastOrNull { it.key <= at }?.value ?: (4 to 4)
            val header = MeasureHeader(numerator = numerator, denominator = denominator)
            val end = at + header.length
            val change = keys.lastOrNull { it.key < end }?.value?.takeIf { it != key }
            key = change ?: key
            headers += header.copy(
                keyChange = change,
                marker = song.markers.entries.filter { it.key >= at && it.key < end }.minByOrNull { it.key }?.value,
            )
            at = end
        }
        return headers
    }

    private fun soundOf(part: MidiPart, strings: List<Int>): TrackSound {
        val asStrung = TrackSound.of(strings)
        val program = part.program ?: return asStrung
        if (asStrung == TrackSound.BASS) return asStrung
        return TrackSound.ofMidi(program, if (part.hasChorus) 1 else 0, if (part.hasTremolo) 1 else 0)
    }
}
