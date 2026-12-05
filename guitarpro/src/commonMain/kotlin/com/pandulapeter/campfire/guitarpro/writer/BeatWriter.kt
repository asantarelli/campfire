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
import com.pandulapeter.campfire.guitarpro.model.ChordShape

internal class BeatWriter(private val sink: ByteSink) {

    private val noteWriter = NoteWriter(sink)

    fun beat(beat: Beat) {
        val duration = beat.duration
        val hasChord = beat.chord != null || beat.chordShape != null
        var flags = 0
        if (duration.isDotted) flags = flags or 0x01
        if (hasChord) flags = flags or 0x02
        if (beat.text != null) flags = flags or 0x04
        if (beat.tempo != null) flags = flags or 0x10
        if (duration.enters != 1) flags = flags or 0x20
        if (beat.status != BeatStatus.NORMAL) flags = flags or 0x40
        sink.u8(flags)
        if (flags and 0x40 != 0) sink.u8(if (beat.status == BeatStatus.REST) 2 else 0)
        // A whole note is written as -2, and each half of it as one more.
        sink.u8(duration.value.coerceAtLeast(1).countTrailingZeroBits() - 2)
        if (duration.enters != 1) sink.i32(duration.enters)
        if (hasChord) chord(beat.chord.orEmpty(), beat.chordShape)
        beat.text?.let(sink::intByteSizeString)
        beat.tempo?.let(::tempoChange)
        notes(beat)
        sink.i16(0) // Nothing of how the beat is drawn.
    }

    /** A chord diagram as Guitar Pro 4 and 5 write it, of which only the name and the frets say something. */
    private fun chord(name: String, shape: ChordShape?) {
        sink.boolean(true)
        sink.zeros(16) // Its spelling: the root, the kind, the extension, the bass and the tonality.
        sink.byteSizeString(name, CHORD_NAME_ROOM)
        sink.zeros(3) // The alterations.
        sink.i32(shape?.firstFret ?: 0)
        repeat(CHORD_STRINGS) { sink.i32(shape?.frets?.getOrNull(it) ?: -1) }
        sink.zeros(16) // No barres.
        repeat(CHORD_STRINGS) { sink.boolean(true) } // No interval is left out.
        sink.zeros(1)
        repeat(CHORD_STRINGS) { sink.u8(NO_FINGER) }
        sink.boolean(false) // The fingering is not shown.
    }

    /** A change of the mixer in which only the tempo changes. */
    private fun tempoChange(tempo: Int) {
        sink.u8(-1) // The instrument.
        repeat(4) { sink.i32(-1) } // The one of the sound engine.
        repeat(6) { sink.u8(-1) } // Volume, balance, chorus, reverb, phaser and tremolo.
        sink.intByteSizeString("")
        sink.i32(tempo)
        sink.zeros(1) // At once.
        sink.boolean(false) // The tempo is shown.
        sink.zeros(1) // No change is for every track.
        sink.u8(-1) // No wah.
        sink.intByteSizeString("")
        sink.intByteSizeString("")
    }

    private fun notes(beat: Beat) {
        val notes = beat.notes.sortedBy { it.string }
        sink.u8(notes.fold(0) { flags, note -> flags or (1 shl (7 - note.string)) })
        notes.forEach(noteWriter::note)
    }

    private companion object {
        const val CHORD_NAME_ROOM = 22
        const val CHORD_STRINGS = 7
        const val NO_FINGER = -1
    }
}
