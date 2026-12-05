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

import com.pandulapeter.campfire.chordpro.model.ChordTuning
import com.pandulapeter.campfire.chordpro.tabs.ChordProTabs

/** A bar of tablature to be written: the [chord] named over it and what it plays. */
internal data class WrittenTabBar(val chord: String, val strikes: List<TabStrike>)

/**
 * The lines of a `{start_of_tab}` holding [bars] on the strings of [tuning]: the chord names over the staff, and under it
 * the plucking finger or the strum's direction of every moment. Where strings are plucked together, each finger gets a
 * line of its own, so that their letters stand one under the other. Two bars to a system, with a blank line between systems, and a bar narrow enough to fit a phone whole.
 */
internal fun tabLines(bars: List<WrittenTabBar>, tuning: ChordTuning): List<String> {
    // The empty staff names the strings the way every other tab of the app does; only its names are wanted.
    val names = ChordProTabs.emptyStaff(tuning.strings) { SHARP_NAMES[it.mod(SHARP_NAMES.size)] }.map { it.substringBefore('|') }
    val margin = " ".repeat(names.first().length + 1)
    return bars.chunked(BARS_PER_SYSTEM).flatMapIndexed { index, system ->
        val columns = system.map { ProgressionTab.columns(it.strikes) }
        val chords = "$margin " + system.joinToString("") { it.chord.padEnd(BAR_WIDTH) }
        val staff = names.mapIndexed { row, name ->
            // The top line of a tab is the last of the tuning's strings.
            val string = tuning.strings.lastIndex - row
            name + "|" + columns.joinToString("") { bar ->
                "-" + bar.joinToString("") { column ->
                    (column?.notes?.firstOrNull { it.string == string }?.fret?.toString() ?: "").padEnd(SLOT_WIDTH, '-')
                } + "|"
            }
        }
        val handLines = handRows(columns).map { row ->
            margin + columns.joinToString("") { bar ->
                " " + bar.joinToString("") { row(it).padEnd(SLOT_WIDTH) } + " "
            }
        }
        val lines = (listOf(chords) + staff + handLines).map { it.trimEnd() }
        if (index == 0) lines else listOf("") + lines
    }
}

/**
 * What each line under the staff says of a column of [bars]: one line naming the strum's arrow or the finger that plucks,
 * or, where any moment takes several fingers, a line for each finger used.
 */
private fun handRows(bars: List<List<TabColumn?>>): List<(TabColumn?) -> String> {
    val columns = bars.flatten().filterNotNull()
    if (columns.all { it.stroke != null || fingersOf(it).size <= 1 }) {
        return listOf { column ->
            when (column?.stroke) {
                StrumDirection.DOWN -> "↓"
                StrumDirection.UP -> "↑"
                null -> fingersOf(column).joinToString("") { it.letter }
            }
        }
    }
    return columns.flatMap(::fingersOf).distinct().sorted().map { finger ->
        { column -> if (finger in fingersOf(column)) finger.letter else "" }
    }
}

private fun fingersOf(column: TabColumn?) = column?.notes.orEmpty().mapNotNull { it.finger }.distinct()

private val SHARP_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private const val BARS_PER_SYSTEM = 2
private const val SLOT_WIDTH = 3
private const val BAR_WIDTH = ProgressionTab.SLOTS * SLOT_WIDTH + 2
