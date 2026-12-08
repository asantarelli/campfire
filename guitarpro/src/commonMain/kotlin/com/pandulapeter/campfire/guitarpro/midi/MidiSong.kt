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

/** What a MIDI file says that a score is made of, its times in the ticks of a score. */
internal class MidiSong(
    val title: String,
    val parts: List<MidiPart>,
    /** The beats a minute from each tick on. */
    val tempos: Map<Int, Int>,
    /** The numerator and denominator from each tick on. */
    val signatures: Map<Int, Pair<Int, Int>>,
    /** The sharps (positive) or flats (negative) from each tick on. */
    val keys: Map<Int, Int>,
    val markers: Map<Int, String>,
)

/** The notes of one channel of one track of the file. */
internal class MidiPart(
    val name: String,
    val isPercussion: Boolean,
    val program: Int?,
    val hasChorus: Boolean,
    val hasTremolo: Boolean,
    val notes: List<MidiNote>,
)

/** A [key] held from [start] to [end]; the string and the fret it is played at are given to it by [MidiStrings]. */
internal class MidiNote(var start: Int, var end: Int, var key: Int, var string: Int = 0, var fret: Int = 0)
