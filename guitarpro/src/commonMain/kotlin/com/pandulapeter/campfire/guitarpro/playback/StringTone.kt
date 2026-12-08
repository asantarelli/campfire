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

import com.pandulapeter.campfire.guitarpro.model.TrackSound

/**
 * What tells the strings of one instrument from those of another: how much of the pluck's noise is smoothed away, how long it
 * takes to fade to half, how much of the high end is taken off what is heard ([warmth]), how hard it drives an amplifier, how
 * deep its loudness trembles, and how loud it is.
 */
internal data class StringTone(
    val smoothing: Float,
    val halfLife: Double,
    val level: Float = 1f,
    val warmth: Float = 0f,
    val drive: Float = 0f,
    val tremolo: Float = 0f,
) {

    companion object {

        private val STEEL = StringTone(smoothing = 0.5f, halfLife = 1.5)
        private val CLEAN = StringTone(smoothing = 0.6f, halfLife = 2.4, level = 1.1f, warmth = 0.35f)

        /** A piano has no strings plucked ([PianoKey]); asked for, it is answered as a steel guitar. */
        fun of(sound: TrackSound): StringTone = when (sound) {
            TrackSound.NYLON -> StringTone(smoothing = 0.72f, halfLife = 1.0, level = 1.25f)
            TrackSound.STEEL, TrackSound.PIANO -> STEEL
            TrackSound.CLEAN -> CLEAN
            TrackSound.TWELVE_STRING -> STEEL.copy(level = 0.7f)
            TrackSound.TREMOLO -> CLEAN.copy(tremolo = 0.7f, level = 1.3f)
            TrackSound.OVERDRIVE -> StringTone(smoothing = 0.55f, halfLife = 3.0, level = 0.42f, warmth = 0.3f, drive = 7f)
            TrackSound.BASS -> StringTone(smoothing = 0.85f, halfLife = 2.2, level = 1.8f)
        }
    }
}
