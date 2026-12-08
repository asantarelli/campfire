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
import com.pandulapeter.campfire.guitarpro.model.TrackSound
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
    /** How hard it is struck, 1 for a plain note. */
    val gain: Float = 1f,
    val muting: Muting = Muting.NONE,
    /** How its pitch moves, going evenly from one point to the next and staying after the last; none holds [pitch]. */
    val slides: List<PitchPoint> = emptyList(),
    /** Where it wavers. */
    val vibratos: List<TimeSpan> = emptyList(),
    /** The instrument it is played on. */
    val sound: TrackSound = TrackSound.STEEL,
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

/** A click of the metronome that counts the score, [startMs] into it. */
public data class PlayedClick(val startMs: Double, val isAccent: Boolean)

/** A place in the score: a measure, from 0, how far through it, from 0 to 1, and the same in ticks, which follows the beats. */
public data class PlaybackCursor(val measure: Int, val fraction: Double, val tick: Double)

/** A track of a score laid out in time, repeats written out, so that what plays it needs to know nothing of Guitar Pro. */
public class ScorePlayback(
    public val notes: List<PlayedNote>,
    public val measures: List<PlayedMeasure>,
    public val beats: List<PlayedBeat>,
    /** The clicks of a metronome that counts the score: every beat of every measure, the first of each accented. */
    public val clicks: List<PlayedClick> = emptyList(),
    /** The strokes of the drum tracks heard and of the drum machine, in time order. */
    public val hits: List<PlayedHit> = emptyList(),
) {

    private val beatsOfPass: Map<Int, List<PlayedBeat>> by lazy { beats.groupBy { it.position } }

    public val durationMs: Double get() = measures.lastOrNull()?.endMs ?: 0.0

    /** Where on the page [ms] is: the measure of the score it falls in and how far through it, or null for a track with no measures. */
    public fun cursorAt(ms: Double): PlaybackCursor? {
        val position = positionAt(ms)
        val measure = measures.getOrNull(position) ?: return null
        return PlaybackCursor(measure.index, fractionAt(ms), tickAt(position, measure, ms))
    }

    /** When the beat [tick] ticks into the measure [index] of the score is first heard; the start of the score where it never is. */
    public fun millisOf(index: Int, tick: Int): Double {
        val position = measures.indexOfFirst { it.index == index }
        if (position < 0) return 0.0
        return beatsOfPass[position].orEmpty().firstOrNull { it.tick == tick }?.startMs ?: measures[position].startMs
    }

    /** The ticks into a pass over a measure that [ms] is, between the beats it is between. */
    private fun tickAt(position: Int, measure: PlayedMeasure, ms: Double): Double {
        val length = measure.numerator * (QUARTER_TICKS * 4 / measure.denominator.coerceAtLeast(1))
        val anchors = buildList {
            add(0 to measure.startMs)
            beatsOfPass[position].orEmpty().forEach { if (it.tick in 1 until length) add(it.tick to it.startMs) }
            add(length to measure.endMs)
        }
        val next = anchors.indexOfFirst { it.second > ms }.let { if (it < 0) anchors.lastIndex else it.coerceAtLeast(1) }
        val (fromTick, fromMs) = anchors[next - 1]
        val (toTick, toMs) = anchors[next]
        return if (toMs <= fromMs) fromTick.toDouble() else fromTick + (toTick - fromTick) * ((ms - fromMs) / (toMs - fromMs)).coerceIn(0.0, 1.0)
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
