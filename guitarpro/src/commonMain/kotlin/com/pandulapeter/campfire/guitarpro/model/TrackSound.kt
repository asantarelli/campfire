/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.model

/**
 * What a track sounds like, as far as the synthesizer tells instruments apart. A file says it as a General MIDI [program] on the
 * track's channel, with the channel's [chorus] and [tremolo], which is what sets twelve strings and a tremolo apart from the
 * guitar they are made of.
 */
public enum class TrackSound(public val program: Int, public val chorus: Int = 0, public val tremolo: Int = 0) {
    NYLON(program = 24),
    STEEL(program = 25),
    CLEAN(program = 27),
    TWELVE_STRING(program = 25, chorus = 8),
    TREMOLO(program = 27, tremolo = 8),
    OVERDRIVE(program = 29),
    PIANO(program = 0),
    BASS(program = 33),
    ;

    public companion object {

        /** The open note of the highest string of a five or four string bass, up to which a track is taken for one. */
        private const val HIGHEST_BASS_STRING = 48

        /** What a track of a new score strung as [strings] (MIDI notes) sounds like. */
        public fun of(strings: List<Int>): TrackSound = if ((strings.maxOrNull() ?: 0) in 1..HIGHEST_BASS_STRING) BASS else STEEL

        /** The nearest sound to a [program] of General MIDI with its effects; a steel guitar for an instrument there is none for. */
        public fun ofMidi(program: Int, chorus: Int = 0, tremolo: Int = 0): TrackSound = when (program) {
            in 0..7 -> PIANO
            24 -> NYLON
            25 -> if (chorus > 0) TWELVE_STRING else STEEL
            26, 27, 28, 31 -> if (tremolo > 0) TREMOLO else CLEAN
            29, 30 -> OVERDRIVE
            in 32..39, 43 -> BASS
            else -> STEEL
        }
    }
}
