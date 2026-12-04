/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.chordpro.training

/**
 * A note of an exercise, one at a time: the [row] of its string counted from the top of a neck diagram (the highest string),
 * the [fret], the fretting [finger] from 1 (index) to 4 (little), 0 for an open string, and the [pitch] it sounds as a MIDI note.
 */
public data class ExerciseNote(val row: Int, val fret: Int, val finger: Int, val pitch: Int)

/** The exercises that train the fretting hand, each at most four frets wide from the fret it starts at. */
public enum class FingerPattern {
    /** Fingers 1 2 3 4 on every string from the lowest, then back down the strings one fret higher. */
    SPIDER,

    /** Fingers 1 3 2 4 on every string from the lowest. */
    ALTERNATE,

    /** Fingers 4 3 2 1 on every string from the highest, which works the little finger. */
    LITTLE_FINGER,

    /** Fingers 1 2 3 4, a fret further up on every higher string. */
    DIAGONAL,

    /** Fingers 1 2 3 4 on strings that are skipped over: the first, the third, the second, the fourth and so on. */
    SKIPPING,

    /** A pedal note on the second string between fingers 1, 2 and 4 on the first, up and back, as neoclassical runs go. */
    PEDAL,
}

/**
 * The exercises of the practice academy, worked out for whatever strings the player's instrument has. Every list of open strings
 * here is in the order of a neck diagram's rows, the highest string first, as [FretboardTrainer] takes them.
 */
public object PracticeExercises {

    /** The notes of [pattern] on [openStrings], its first finger at [baseFret], which is held inside the frets the exercise fits in. */
    public fun fingers(pattern: FingerPattern, openStrings: List<Int>, baseFret: Int, maxFret: Int = MAX_FRET): List<ExerciseNote> {
        if (openStrings.isEmpty()) return emptyList()
        val base = baseFret.coerceIn(1, highestBaseFret(pattern, openStrings.size, maxFret))
        val lowToHigh = openStrings.indices.reversed().toList()

        fun run(row: Int, firstFret: Int, offsets: List<Int> = FOUR_FINGERS) = offsets.map { offset ->
            ExerciseNote(row = row, fret = firstFret + offset, finger = offset + 1, pitch = openStrings[row] + firstFret + offset)
        }
        return when (pattern) {
            FingerPattern.SPIDER -> lowToHigh.flatMap { run(it, base) } + lowToHigh.reversed().flatMap { run(it, base + 1) }
            FingerPattern.ALTERNATE -> lowToHigh.flatMap { run(it, base, ALTERNATE_FINGERS) }
            FingerPattern.LITTLE_FINGER -> lowToHigh.reversed().flatMap { run(it, base, FOUR_FINGERS.reversed()) }
            FingerPattern.DIAGONAL -> lowToHigh.flatMapIndexed { string, row -> run(row, base + string) }
            FingerPattern.SKIPPING -> skippedStrings(openStrings.size).flatMap { run(lowToHigh[it], base) }
            FingerPattern.PEDAL -> {
                val pedal = run(1.coerceAtMost(openStrings.lastIndex), base, listOf(0)).single()
                run(0, base, PEDAL_FINGERS).flatMap { listOf(pedal, it) }
            }
        }
    }

    /** The highest fret [pattern] can start at on [strings] strings without running past [maxFret]. */
    public fun highestBaseFret(pattern: FingerPattern, strings: Int, maxFret: Int = MAX_FRET): Int {
        val reach = when (pattern) {
            FingerPattern.SPIDER -> FOUR_FINGERS.size
            FingerPattern.DIAGONAL -> FOUR_FINGERS.size - 1 + (strings - 1).coerceAtLeast(0)
            else -> FOUR_FINGERS.size - 1
        }
        return (maxFret - reach).coerceAtLeast(1)
    }

    /**
     * The notes of [intervals] (semitones above [root], a pitch class: a scale's or a chord's) that lie in the position at
     * [baseFret], five frets wide, played up from the lowest and back down without repeating the top. A pitch found on two strings
     * is played once, where it is nearer the nut.
     */
    public fun position(intervals: List<Int>, root: Int, openStrings: List<Int>, baseFret: Int, maxFret: Int = MAX_FRET): List<ExerciseNote> {
        val base = baseFret.coerceIn(0, highestPosition(maxFret))
        val pitchClasses = intervals.map { (root + it).mod(OCTAVE) }.toSet()
        val up = openStrings.indices
            .flatMap { row ->
                (base..base + POSITION_REACH).mapNotNull { fret ->
                    val pitch = openStrings[row] + fret
                    if (pitch.mod(OCTAVE) in pitchClasses) ExerciseNote(row, fret, fingerAt(fret, base), pitch) else null
                }
            }
            .sortedWith(compareBy({ it.pitch }, { it.fret }))
            .distinctBy { it.pitch }
        return up + up.reversed().drop(1)
    }

    /** The highest fret a position can start at without running past [maxFret]. */
    public fun highestPosition(maxFret: Int = MAX_FRET): Int = (maxFret - POSITION_REACH).coerceAtLeast(0)

    private fun fingerAt(fret: Int, base: Int) = if (fret == 0) 0 else (fret - base.coerceAtLeast(1) + 1).coerceIn(1, FOUR_FINGERS.size)

    /** The strings the skipping exercise visits, counted from the lowest: two up, one back. */
    private fun skippedStrings(strings: Int): List<Int> = if (strings < 3) {
        (0 until strings).toList()
    } else {
        (0 until strings - 2).flatMap { listOf(it, it + 2) } + listOf(strings - 2, strings - 1)
    }

    /** The frets every exercise stays within: those a neck diagram draws. */
    public const val MAX_FRET: Int = 12

    private const val OCTAVE = 12
    private const val POSITION_REACH = 4
    private val FOUR_FINGERS = listOf(0, 1, 2, 3)
    private val ALTERNATE_FINGERS = listOf(0, 2, 1, 3)
    private val PEDAL_FINGERS = listOf(0, 1, 3, 1)
}
