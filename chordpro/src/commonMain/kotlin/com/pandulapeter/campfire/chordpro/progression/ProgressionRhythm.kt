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

/** Notes struck together [beat] beats into a bar, ringing for [length] beats. */
public data class RhythmStrike(val beat: Double, val length: Double, val pitches: List<Int>)

/**
 * How the chords of a section are played, each bar of four beats. [bar] plays it on a bare list of notes, for what has no
 * strings; on a fretted instrument [ProgressionTab] plays it on the chord's shape.
 */
public enum class ProgressionRhythm {
    STRUM,
    UP_AND_DOWN,
    BOLERO,
    ARPEGGIO,
    BALLAD,
    WALKING_BASS,
    ;

    /** The strikes of one bar of a chord played with [voicing], see [ProgressionChord.voicing]. */
    public fun bar(voicing: List<Int>): List<RhythmStrike> {
        if (voicing.isEmpty()) return emptyList()
        val bass = voicing.first()
        val upper = voicing.drop(1).ifEmpty { voicing }
        val fifth = bass + FIFTH
        return when (this) {
            STRUM -> rolled(0.0, 2.0, voicing) + rolled(2.0, 2.0, voicing)
            UP_AND_DOWN -> (0 until BEATS).flatMap { rolled(it.toDouble(), 0.5, voicing) + rolled(it + 0.5, 0.5, upper.reversed()) }
            BOLERO -> listOf(
                RhythmStrike(0.0, 1.0, listOf(bass)),
                RhythmStrike(1.0, 0.5, upper),
                RhythmStrike(1.5, 0.5, upper),
                RhythmStrike(2.0, 1.0, listOf(fifth)),
                RhythmStrike(3.0, 0.5, upper),
                RhythmStrike(3.5, 0.5, upper),
            )

            ARPEGGIO -> {
                val climb = listOf(bass) + upper
                val wave = climb + climb.reversed().drop(1).dropLast(1)
                (0 until BEATS * 2).map { RhythmStrike(it * 0.5, minOf(1.0, BEATS - it * 0.5), listOf(wave[it % wave.size])) }
            }

            BALLAD -> listOf(RhythmStrike(0.0, BEATS.toDouble(), listOf(bass))) + (0 until BEATS).map { RhythmStrike(it.toDouble(), 1.0, upper) }
            WALKING_BASS -> {
                // The root, the chord's second and third notes an octave down, and a step back towards the root.
                val second = upper.getOrElse(1) { upper.first() } - OCTAVE
                val third = upper.getOrElse(2) { upper.last() } - OCTAVE
                listOf(bass, second, third, bass + OCTAVE - 1).mapIndexed { beat, pitch -> RhythmStrike(beat.toDouble(), 1.0, listOf(pitch)) }
            }
        }
    }

    public companion object {
        public const val BEATS: Int = 4
        private const val ROLL = 0.025
        private const val FIFTH = 7
        private const val OCTAVE = 12

        /** The notes of a strum, each a moment after the one before, as a hand crosses the strings. */
        internal fun rolled(beat: Double, length: Double, pitches: List<Int>): List<RhythmStrike> =
            pitches.mapIndexed { index, pitch -> RhythmStrike(beat + index * ROLL, length - index * ROLL, listOf(pitch)) }
    }
}
