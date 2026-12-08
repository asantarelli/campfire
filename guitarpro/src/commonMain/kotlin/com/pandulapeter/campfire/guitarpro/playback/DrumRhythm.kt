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

import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS

/**
 * A rhythm of the drum machine: a bar of strokes played under every measure of a score, at its tempo. A measure longer than the
 * bar goes round it again, and a shorter one cuts it short.
 */
public enum class DrumRhythm {
    ROCK,
    BALLAD,
    POP,
    SHUFFLE,
    FUNK,
    REGGAE,
    BOSSA,
    CUMBIA,
    WALTZ,
    SIX_EIGHT,
}

/** A stroke [tick] ticks into a measure. */
internal data class DrumStroke(val tick: Int, val drum: Drum, val gain: Float)

/** The strokes of a measure of [length] ticks, in time order. */
internal fun DrumRhythm.strokes(length: Int): List<DrumStroke> {
    val bar = barOf(this)
    val strokes = ArrayList<DrumStroke>()
    for (from in 0 until length step bar.ticks) {
        for ((drum, pattern) in bar.parts) {
            val step = bar.ticks / pattern.length
            pattern.forEachIndexed { index, mark ->
                val tick = from + index * step
                if (mark != '.' && tick < length) strokes += DrumStroke(tick, drum, if (mark == 'x') STRONG else SOFT)
            }
        }
    }
    return strokes.sortedBy { it.tick }
}

/** A bar of [ticks]: for each piece, a mark for every step of it, `x` a stroke, `o` a soft one and a point none. */
private class DrumBar(val ticks: Int, val parts: List<Pair<Drum, String>>)

private fun fourFour(vararg parts: Pair<Drum, String>) = DrumBar(QUARTER_TICKS * 4, parts.toList())

private fun threeQuarters(vararg parts: Pair<Drum, String>) = DrumBar(QUARTER_TICKS * 3, parts.toList())

private fun barOf(rhythm: DrumRhythm): DrumBar = when (rhythm) {
    DrumRhythm.ROCK -> fourFour(
        Drum.KICK to "x.......x.x.....",
        Drum.SNARE to "....x.......x...",
        Drum.CLOSED_HAT to "x.o.x.o.x.o.x.o.",
    )
    DrumRhythm.BALLAD -> fourFour(
        Drum.KICK to "x.........o.....",
        Drum.RIM to "....x.......x...",
        Drum.CLOSED_HAT to "o.o.o.o.o.o.o.o.",
    )
    DrumRhythm.POP -> fourFour(
        Drum.KICK to "x...x...x...x...",
        Drum.SNARE to "....x.......x...",
        Drum.OPEN_HAT to "..o...o...o...o.",
    )
    // Twelve steps: each beat in three, the middle one left out.
    DrumRhythm.SHUFFLE -> fourFour(
        Drum.KICK to "x.....x.....",
        Drum.SNARE to "...x.....x..",
        Drum.CLOSED_HAT to "x.ox.ox.ox.o",
    )
    DrumRhythm.FUNK -> fourFour(
        Drum.KICK to "x..o......x..o..",
        Drum.SNARE to "....x..o.o..x...",
        Drum.CLOSED_HAT to "xoooxoooxoooxooo",
    )
    DrumRhythm.REGGAE -> fourFour(
        Drum.KICK to "........x.......",
        Drum.RIM to "........x.......",
        Drum.CLOSED_HAT to "..x...x...x...x.",
    )
    DrumRhythm.BOSSA -> fourFour(
        Drum.KICK to "x..ox..ox..ox..o",
        Drum.RIM to "x..x..x...x..x..",
        Drum.CLOSED_HAT to "oooooooooooooooo",
    )
    DrumRhythm.CUMBIA -> fourFour(
        Drum.KICK to "x.......x.......",
        Drum.RIM to "....x.......x...",
        Drum.CLOSED_HAT to "x.ooo.ooo.ooo.oo",
    )
    DrumRhythm.WALTZ -> threeQuarters(
        Drum.KICK to "x...........",
        Drum.SNARE to "....o...o...",
        Drum.CLOSED_HAT to "x...o...o...",
    )
    // Six eighths against three quarters, as the dances of the north of Argentina count them.
    DrumRhythm.SIX_EIGHT -> threeQuarters(
        Drum.LOW_TOM to "....x...x...",
        Drum.RIM to "x.....x.....",
        Drum.CLOSED_HAT to "x.o.o.x.o.o.",
    )
}

private const val STRONG = 1f
private const val SOFT = 0.5f
