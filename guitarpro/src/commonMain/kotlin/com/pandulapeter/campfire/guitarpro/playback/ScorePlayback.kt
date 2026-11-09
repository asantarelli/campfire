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

/** A note to sound: when it starts and how long it rings, in milliseconds at the score's own tempo, and the MIDI pitch it has. */
public data class PlayedNote(
    val startMs: Double,
    val durationMs: Double,
    /** The MIDI note: the string's tuning, the capo and the fret. */
    val pitch: Int,
    /** The string it is played on, 1 being the highest. */
    val string: Int,
    /** The index in [ScorePlayback.measures] it starts in. */
    val position: Int,
)

/** One pass over a measure: a measure inside a repeat is played more than once, and each pass has its own times. */
public data class PlayedMeasure(
    /** The measure of the score, from 0. */
    val index: Int,
    val startMs: Double,
    val endMs: Double,
    /** The tempo it starts at, in beats a minute. */
    val bpm: Int,
    val numerator: Int,
    val denominator: Int,
)

/** A beat of the track, for a cursor to stop on: how far into the pass over its measure it is, in ticks, and when it sounds. */
public data class PlayedBeat(
    val position: Int,
    val tick: Int,
    val startMs: Double,
)

/** A place in the score: a measure, from 0, and how far through it, from 0 to 1. */
public data class PlaybackCursor(val measure: Int, val fraction: Double)

/** A track of a score laid out in time, repeats written out, so that what plays it needs to know nothing of Guitar Pro. */
public class ScorePlayback(
    public val notes: List<PlayedNote>,
    public val measures: List<PlayedMeasure>,
    public val beats: List<PlayedBeat>,
) {

    public val durationMs: Double get() = measures.lastOrNull()?.endMs ?: 0.0

    /** Where on the page [ms] is: the measure of the score it falls in and how far through it, or null for a track with no measures. */
    public fun cursorAt(ms: Double): PlaybackCursor? {
        val measure = measures.getOrNull(positionAt(ms)) ?: return null
        return PlaybackCursor(measure.index, fractionAt(ms))
    }

    /** The pass over a measure that [ms] falls in: the last one when it is past the end, the first when it is before it. */
    public fun positionAt(ms: Double): Int {
        if (measures.isEmpty()) return 0
        var low = 0
        var high = measures.lastIndex
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (measures[middle].startMs <= ms) low = middle else high = middle - 1
        }
        return low
    }

    /** Where [ms] is within its pass over a measure, from 0 at the bar line to 1 at the next. */
    public fun fractionAt(ms: Double): Double {
        val measure = measures.getOrNull(positionAt(ms)) ?: return 0.0
        val length = measure.endMs - measure.startMs
        return if (length <= 0.0) 0.0 else ((ms - measure.startMs) / length).coerceIn(0.0, 1.0)
    }
}
