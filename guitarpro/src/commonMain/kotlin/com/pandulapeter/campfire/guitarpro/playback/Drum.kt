/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.playback

/** A piece of the drum kit. */
public enum class Drum {
    KICK,
    SNARE,
    RIM,
    CLOSED_HAT,
    OPEN_HAT,
    LOW_TOM,
    HIGH_TOM,
    CRASH,
    RIDE,
    ;

    public companion object {

        /** The piece nearest to the drum a General MIDI percussion [key] names; a click on the rim for the small percussion. */
        public fun ofMidi(key: Int): Drum = when (key) {
            35, 36 -> KICK
            38, 39, 40 -> SNARE
            41, 43, 45 -> LOW_TOM
            47, 48, 50 -> HIGH_TOM
            42, 44 -> CLOSED_HAT
            46 -> OPEN_HAT
            49, 52, 55, 57 -> CRASH
            51, 53, 59 -> RIDE
            else -> RIM
        }
    }
}

/** A stroke to sound, [startMs] into the score. */
public data class PlayedHit(val startMs: Double, val drum: Drum, val gain: Float = 1f)
