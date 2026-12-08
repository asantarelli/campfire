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

import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS
import kotlin.math.abs

/**
 * The places a note of one part may start and end at. A player is never quite in time, so every quarter is taken as divided in
 * thirty-seconds or in triplets, whichever its notes are nearer to, and each note is moved to the closest of those places.
 */
internal class MidiGrid(onsets: List<Int>) {

    private val triplets: Set<Int> = onsets.groupBy { it / QUARTER_TICKS }
        .filterValues { inQuarter -> off(inQuarter, TRIPLET) < off(inQuarter, STRAIGHT) }
        .keys

    fun isTriplet(tick: Int): Boolean = tick / QUARTER_TICKS in triplets

    /** The shortest a note starting at [tick] can be. */
    fun step(tick: Int): Int = if (isTriplet(tick)) TRIPLET else STRAIGHT

    fun snapped(tick: Int): Int {
        val quarter = tick / QUARTER_TICKS * QUARTER_TICKS
        return quarter + nearest(tick - quarter, step(tick))
    }

    /** Where the triplet quarters from [from] to [to] begin and end, which no figure may cross. */
    fun bounds(from: Int, to: Int): List<Int> = (from / QUARTER_TICKS..to / QUARTER_TICKS)
        .filter { it in triplets }
        .flatMap { listOf(it * QUARTER_TICKS, (it + 1) * QUARTER_TICKS) }
        .filter { it in from..to }

    private fun nearest(tick: Int, step: Int) = (tick + step / 2) / step * step

    private fun off(onsets: List<Int>, step: Int) = onsets.sumOf { abs(it % QUARTER_TICKS - nearest(it % QUARTER_TICKS, step)) }

    private companion object {
        const val STRAIGHT = QUARTER_TICKS / 8
        const val TRIPLET = QUARTER_TICKS / 6
    }
}
