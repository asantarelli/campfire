/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.academy

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pandulapeter.campfire.chordpro.training.FingerPattern

/** Where the practice academy was left: the exercise picked, how it is played, and the note reached, held for the session. */
internal class AcademyState {

    var choice by mutableStateOf(AcademyChoice())
        private set

    var step by mutableIntStateOf(0)

    var tempo by mutableIntStateOf(80)

    /** Picks another exercise, which starts from its first note. */
    fun choose(change: AcademyChoice.() -> AcademyChoice) {
        val next = choice.change()
        if (next != choice) {
            choice = next
            step = 0
        }
    }
}

/**
 * An exercise of the academy: its [category] and what is picked in it, the key as a pitch class from 0 (C), and the [fret] the
 * hand starts at.
 */
internal data class AcademyChoice(
    val category: AcademyCategory = AcademyCategory.FINGERS,
    val pattern: FingerPattern = FingerPattern.SPIDER,
    val scaleIndex: Int = 0,
    val arpeggio: AcademyArpeggio = AcademyArpeggio.MAJOR,
    val keyIndex: Int = 0,
    val fret: Int = 1,
)

internal enum class AcademyCategory { FINGERS, SCALES, ARPEGGIOS }

/** The chords an arpeggio can be practiced on: their notes in semitones above the root, and the [suffix] a chart writes. */
internal enum class AcademyArpeggio(val intervals: List<Int>, val suffix: String) {
    MAJOR(listOf(0, 4, 7), ""),
    MINOR(listOf(0, 3, 7), "m"),
    SEVENTH(listOf(0, 4, 7, 10), "7"),
    MAJOR_SEVENTH(listOf(0, 4, 7, 11), "maj7"),
    MINOR_SEVENTH(listOf(0, 3, 7, 10), "m7"),
    DIMINISHED(listOf(0, 3, 6, 9), "dim7"),
}
