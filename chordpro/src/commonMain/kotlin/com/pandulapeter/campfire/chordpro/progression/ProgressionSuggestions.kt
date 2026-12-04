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

/** Why a chord is suggested after another. */
public enum class ProgressionRole {
    BASS_STEP,
    DIMINISHED,
    DOMINANT,
    SUBDOMINANT,
    RELATIVE,
    SIXTH_DEGREE,
    SECOND_DEGREE,
    BORROWED,
    RESOLUTION,
}

/** A chord that could come next, a branch of the tree. */
public data class ProgressionSuggestion(val chord: ProgressionChord, val role: ProgressionRole)

/**
 * The branches of the progression tree: what could follow a chord, and when the chords chosen can go back to the first one,
 * which is the tonic of their section. These are the rules of the progression tree of "Wiki Musical" by SkofGzz, used
 * with their permission.
 */
public object ProgressionSuggestions {

    /** What could follow [chord] in a section that began on [tonic], six branches. */
    public fun after(chord: ProgressionChord, tonic: ProgressionChord): List<ProgressionSuggestion> {
        val root = chord.root

        fun branch(role: ProgressionRole, above: Int, quality: String, bass: Int? = null) =
            ProgressionSuggestion(ProgressionChord((root + above).mod(OCTAVE), quality, bass?.let { (root + it).mod(OCTAVE) }), role)
        val branches = if (chord.isMinor) {
            listOf(
                branch(ProgressionRole.BASS_STEP, 0, "m", bass = 10),
                branch(ProgressionRole.DIMINISHED, 8, "dim7"),
                branch(ProgressionRole.DOMINANT, 7, "7"),
                branch(ProgressionRole.SUBDOMINANT, 5, "m7"),
                branch(ProgressionRole.RELATIVE, 3, "maj7"),
                branch(ProgressionRole.SIXTH_DEGREE, 8, "maj7"),
            )
        } else {
            listOf(
                branch(ProgressionRole.DOMINANT, 7, "7"),
                branch(ProgressionRole.SUBDOMINANT, 5, "maj7"),
                branch(ProgressionRole.RELATIVE, 9, "m7"),
                branch(ProgressionRole.BASS_STEP, 0, "", bass = 4),
                branch(ProgressionRole.SECOND_DEGREE, 2, "m7"),
                branch(ProgressionRole.BORROWED, 5, "m6"),
            )
        }
        // From the tonic's own dominant the way home is always one of the branches.
        val isOnDominant = root == (tonic.root + FIFTH).mod(OCTAVE)
        return if (isOnDominant && branches.none { it.chord.root == tonic.root && it.chord.quality == tonic.quality }) {
            branches.dropLast(1) + ProgressionSuggestion(tonic, ProgressionRole.RESOLUTION)
        } else {
            branches
        }
    }

    /** Whether a section of [steps] can be closed into a loop: its last chord leads back to its first. */
    public fun canClose(steps: List<ProgressionStep>): Boolean {
        val tonic = steps.firstOrNull()?.chord ?: return false
        val last = steps.last().chord?.takeIf { steps.size > 1 } ?: return false
        if (last.root == tonic.root && last.quality == tonic.quality) return true
        return when ((last.root - tonic.root).mod(OCTAVE)) {
            FIFTH -> last.quality.isEmpty() || '7' in last.quality
            FOURTH -> true
            FLAT_SEVENTH, MAJOR_SEVENTH -> "dim" in last.quality
            else -> false
        }
    }

    private const val OCTAVE = 12
    private const val FOURTH = 5
    private const val FIFTH = 7
    private const val FLAT_SEVENTH = 10
    private const val MAJOR_SEVENTH = 11
}
