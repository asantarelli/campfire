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

/** What a section of a song is. */
public enum class SectionKind { INTRO, VERSE, CHORUS, BRIDGE }

/** A step of a section: a [chord], or silence where it is null, held for [bars] bars. */
public data class ProgressionStep(val chord: ProgressionChord?, val bars: Int = 1)

/**
 * A section of the song being built: the chain of chords chosen in the tree, how it is played, how many times, and whether
 * it has been closed into a loop, after which it takes no further chord.
 */
public data class ProgressionSection(
    val kind: SectionKind,
    val steps: List<ProgressionStep> = emptyList(),
    val rhythm: ProgressionRhythm = ProgressionRhythm.STRUM,
    val repeats: Int = 1,
    val isClosed: Boolean = false,
) {

    /** The chord the section began on, which its branches resolve to. */
    val tonic: ProgressionChord? get() = steps.firstOrNull()?.chord

    /** The branches after its last chord, none for a section that is empty, closed or full. */
    val suggestions: List<ProgressionSuggestion>
        get() {
            val tonic = tonic ?: return emptyList()
            // A silence has no branches of its own: the chord before it is the one that is followed.
            val last = steps.lastOrNull { it.chord != null }?.chord ?: tonic
            return if (isClosed || steps.size >= MAX_STEPS) emptyList() else ProgressionSuggestions.after(last, tonic)
        }

    val canClose: Boolean get() = !isClosed && ProgressionSuggestions.canClose(steps)

    /** With [chord] chosen after the last step; a closed or full section stays as it is. */
    public fun adding(chord: ProgressionChord?): ProgressionSection =
        if (isClosed || steps.size >= MAX_STEPS || steps.isEmpty() && chord == null) this else copy(steps = steps + ProgressionStep(chord))

    /** With the step at [index] playing [chord], or silent where it is null; the first step is never silent. */
    public fun replacing(index: Int, chord: ProgressionChord?): ProgressionSection =
        if (index !in steps.indices || index == 0 && chord == null) this else copy(steps = steps.mapIndexed { at, step -> if (at == index) step.copy(chord = chord) else step })

    /** Cut before the step at [index], which opens the loop again. */
    public fun cutAt(index: Int): ProgressionSection =
        if (index !in steps.indices) this else copy(steps = steps.take(index), isClosed = false)

    /** With the step at [index] held for [bars] bars. */
    public fun holding(index: Int, bars: Int): ProgressionSection =
        if (index !in steps.indices) this else copy(steps = steps.mapIndexed { at, step -> if (at == index) step.copy(bars = bars.coerceIn(1, MAX_BARS)) else step })

    public companion object {
        public const val MAX_STEPS: Int = 16
        public const val MAX_BARS: Int = 4
        public const val MAX_REPEATS: Int = 8
    }
}

/** The song being built: its sections in the order they are played. */
public data class Progression(val sections: List<ProgressionSection>) {

    /** Which of the sections of its kind the one at [index] is, from 1: the second verse is 2. */
    public fun numberOf(index: Int): Int = sections.take(index + 1).count { it.kind == sections[index].kind }

    /** Whether no chord has been chosen anywhere. */
    val isEmpty: Boolean get() = sections.all { it.steps.isEmpty() }

    /** With a copy of the section at [index] after it. */
    public fun duplicating(index: Int): Progression =
        if (index !in sections.indices || sections.size >= MAX_SECTIONS) this else copy(sections = sections.take(index + 1) + sections[index] + sections.drop(index + 1))

    public companion object {
        /** A song with one verse and no chords yet. */
        public val EMPTY: Progression = Progression(listOf(ProgressionSection(SectionKind.VERSE)))
        public const val MAX_SECTIONS: Int = 12
    }
}
