/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.progression

import com.pandulapeter.campfire.chordpro.progression.Progression
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.chordpro.progression.ProgressionRhythm
import com.pandulapeter.campfire.chordpro.progression.RhythmStrike
import com.pandulapeter.campfire.presentation.ui.practice.SequenceStep

/** A bar as it is played: which section and which of its steps it belongs to, and what sounds in it. */
internal data class ProgressionBar(val section: Int, val step: Int, val sound: SequenceStep)

/**
 * The bars of the sections at [sections], in order: each step held for its bars, played with its section's rhythm. With
 * [withRepeats] every section is played as many times as it says.
 *
 * @param sound What a bar of a chord played with a rhythm sounds like, its bare notes unless a shape says otherwise.
 */
internal fun progressionBars(
    progression: Progression,
    sections: List<Int>,
    withRepeats: Boolean,
    sound: (ProgressionRhythm, ProgressionChord) -> List<RhythmStrike> = { rhythm, chord -> rhythm.bar(chord.voicing()) },
): List<ProgressionBar> = sections.flatMap { index ->
    val section = progression.sections[index]
    val once = section.steps.flatMapIndexed { at, step ->
        val strikes = step.chord?.let { sound(section.rhythm, it) }.orEmpty()
        List(step.bars) { ProgressionBar(index, at, SequenceStep(ProgressionRhythm.BEATS, strikes)) }
    }
    List(if (withRepeats) section.repeats else 1) { once }.flatten()
}

/**
 * Whether the chords of a song whose first chord is [tonic] are spelled with flats where the player left the spelling to the
 * song: in the keys whose signature has them.
 */
internal fun prefersFlats(tonic: ProgressionChord?): Boolean {
    if (tonic == null) return false
    val relativeMajor = if (tonic.isMinor) (tonic.root + 3) % 12 else tonic.root
    return relativeMajor in FLAT_KEYS
}

/** F, B flat, E flat, A flat and D flat major. */
private val FLAT_KEYS = setOf(5, 10, 3, 8, 1)
