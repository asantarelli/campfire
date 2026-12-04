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

import com.pandulapeter.campfire.chordpro.chords.ChordProChords

/**
 * A chord of a progression: its [root] as a pitch class from 0 (C), its [quality] as a chart writes it after the root
 * (empty for major, `m7`, `dim7`), and the pitch class of the [bass] of a slash chord.
 */
public data class ProgressionChord(val root: Int, val quality: String = "", val bass: Int? = null) {

    /** The chord's name in the standard notation, its notes spelled with flats or sharps as [preferFlats] says. */
    public fun name(preferFlats: Boolean = false): String {
        val names = if (preferFlats) FLAT_NAMES else SHARP_NAMES
        return names[root.mod(OCTAVE)] + quality + (bass?.takeIf { it.mod(OCTAVE) != root.mod(OCTAVE) }?.let { "/" + names[it.mod(OCTAVE)] } ?: "")
    }

    /** Whether it is heard as a minor chord, a diminished one included. */
    public val isMinor: Boolean get() = quality.startsWith("m") && !quality.startsWith("maj") || quality.startsWith("dim")

    /**
     * The MIDI notes it is played with, the lowest first: the bass in the lowest octave of a guitar, and the chord's own
     * notes in the octave above it.
     */
    public fun voicing(): List<Int> {
        val intervals = ChordProChords.parse(name())?.intervals ?: listOf(0)
        val low = lowNote(bass ?: root)
        val first = lowNote(root) + OCTAVE
        return listOf(low) + intervals.map { first + it }
    }

    /** The lowest note of pitch class [pitchClass] from a guitar's low E up. */
    private fun lowNote(pitchClass: Int) = LOW_E + (pitchClass - LOW_E).mod(OCTAVE)

    public companion object {
        /** The qualities a major chord can be given by hand, the plain one first. */
        public val MAJOR_QUALITIES: List<String> = listOf("", "7", "maj7", "6", "9", "maj9", "add9", "sus4", "sus2", "7sus4", "aug", "7b9", "7b13")

        /** The qualities a minor chord can be given by hand, the plain one first. */
        public val MINOR_QUALITIES: List<String> = listOf("m", "m7", "m6", "m9", "madd9", "dim", "dim7", "m7b5")

        private const val OCTAVE = 12
        private const val LOW_E = 40
        private val SHARP_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        private val FLAT_NAMES = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")
    }
}
