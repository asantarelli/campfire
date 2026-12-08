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

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** A stroke on a piece of the kit: tones that fall in pitch for the skins, and noise with the low end taken off for the metals. */
internal class DrumVoice(
    private val drum: Drum,
    private val sampleRate: Int,
    seed: Int,
    gain: Float,
) : Voice((secondsOf(drum) * sampleRate).toInt(), sampleRate, gain) {

    private val random = Random(seed)
    private var turn = 0.0
    private var noiseBefore = 0f

    override fun next(): Float {
        val seconds = age.toDouble() / sampleRate
        return when (drum) {
            Drum.KICK -> skin(seconds, from = 138.0, to = 48.0, fall = 0.03) * fade(seconds, 0.12) * 1.8f
            Drum.SNARE -> noise() * fade(seconds, 0.07) * 0.6f + tone(seconds, 190.0) * fade(seconds, 0.05) * 0.6f
            Drum.RIM -> tone(seconds, 820.0) * fade(seconds, 0.012) * 0.9f + noise() * fade(seconds, 0.006) * 0.4f
            Drum.CLOSED_HAT -> noise() * fade(seconds, 0.018) * 0.45f
            Drum.OPEN_HAT -> noise() * fade(seconds, 0.12) * 0.35f
            Drum.LOW_TOM -> skin(seconds, from = 125.0, to = 88.0, fall = 0.05) * fade(seconds, 0.18) * 1.3f
            Drum.HIGH_TOM -> skin(seconds, from = 205.0, to = 150.0, fall = 0.05) * fade(seconds, 0.14) * 1.1f
            Drum.CRASH -> noise() * fade(seconds, 0.45) * 0.35f
            Drum.RIDE -> noise() * fade(seconds, 0.2) * 0.15f + (tone(seconds, 3100.0) + tone(seconds, 4300.0)) * fade(seconds, 0.3) * 0.08f
        }
    }

    private fun tone(seconds: Double, hertz: Double) = sin(2.0 * PI * hertz * seconds).toFloat()

    /** A tone that starts at [from] hertz and settles on [to], as a struck skin does. */
    private fun skin(seconds: Double, from: Double, to: Double, fall: Double): Float {
        turn += 2.0 * PI * (to + (from - to) * exp(-seconds / fall)) / sampleRate
        return sin(turn).toFloat()
    }

    private fun noise(): Float {
        val noise = random.nextFloat() * 2f - 1f
        val high = (noise - noiseBefore) * 0.7f
        noiseBefore = noise
        return high
    }

    private fun fade(seconds: Double, over: Double) = exp(-seconds / over).toFloat()

    private companion object {
        fun secondsOf(drum: Drum) = when (drum) {
            Drum.RIM, Drum.CLOSED_HAT -> 0.1
            Drum.SNARE -> 0.3
            Drum.KICK, Drum.OPEN_HAT -> 0.45
            Drum.LOW_TOM, Drum.HIGH_TOM -> 0.6
            Drum.RIDE -> 1.0
            Drum.CRASH -> 1.6
        }
    }
}
