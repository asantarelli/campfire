/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.practice

import com.pandulapeter.campfire.chordpro.progression.RhythmStrike
import com.pandulapeter.campfire.guitarpro.playback.PlayedClick
import com.pandulapeter.campfire.guitarpro.playback.PlayedMeasure
import com.pandulapeter.campfire.guitarpro.playback.PlayedNote
import com.pandulapeter.campfire.guitarpro.playback.ScorePlayback

/** A step of something practiced: how many beats it lasts and what sounds in it, its strikes counted from its own start. */
internal data class SequenceStep(val beats: Int, val strikes: List<RhythmStrike>)

/**
 * Steps laid out in time for the score's synthesizer to play, [passes] times over, with a click on every beat and every fourth
 * one accented.
 *
 * @param stepStarts Where each step of one pass begins, in milliseconds.
 * @param passMillis How long one pass lasts.
 * @param beatMillis How long one beat lasts.
 */
internal class SequenceTimeline(
    val playback: ScorePlayback,
    private val stepStarts: List<Double>,
    private val passMillis: Double,
    private val beatMillis: Double,
) {

    val stepCount: Int get() = stepStarts.size

    /** The step that sounds at [millis], whichever pass that falls in. */
    fun stepAt(millis: Double): Int {
        if (passMillis <= 0.0) return 0
        val within = millis.coerceAtLeast(0.0) % passMillis
        return stepStarts.indexOfLast { it <= within + TOLERANCE }.coerceAtLeast(0)
    }

    /** Which eighth note of its step sounds at [millis], from 0. */
    fun eighthAt(millis: Double): Int {
        if (passMillis <= 0.0) return 0
        val into = millis.coerceAtLeast(0.0) % passMillis - startOf(stepAt(millis))
        return ((into + TOLERANCE) / (beatMillis / 2)).toInt().coerceAtLeast(0)
    }

    /** When the step at [index] of the first pass begins. */
    fun startOf(index: Int): Double = stepStarts.getOrElse(index) { 0.0 }

    private companion object {
        const val TOLERANCE = 0.01
    }
}

internal fun sequenceTimeline(steps: List<SequenceStep>, tempo: Int, passes: Int): SequenceTimeline {
    val beatMillis = MILLIS_PER_MINUTE / tempo.coerceAtLeast(1)
    val beats = steps.sumOf { it.beats }
    val passMillis = beats * beatMillis
    val stepStarts = steps.runningFold(0) { sum, step -> sum + step.beats }.dropLast(1).map { it * beatMillis }
    val notes = (0 until passes).flatMap { pass ->
        steps.flatMapIndexed { index, step ->
            val start = pass * passMillis + stepStarts[index]
            step.strikes.flatMap { strike ->
                strike.pitches.map { pitch ->
                    PlayedNote(
                        startMs = start + strike.beat * beatMillis,
                        durationMs = strike.length * beatMillis,
                        pitch = pitch,
                        string = 1,
                        position = 0,
                    )
                }
            }
        }
    }.sortedBy { it.startMs }
    val total = passes * passMillis
    return SequenceTimeline(
        playback = ScorePlayback(
            notes = notes,
            measures = listOf(PlayedMeasure(index = 0, startMs = 0.0, endMs = total, bpm = tempo, numerator = BEATS_PER_BAR, denominator = BEATS_PER_BAR)),
            beats = emptyList(),
            clicks = (0 until passes * beats).map { PlayedClick(startMs = it * beatMillis, isAccent = beats > 0 && (it % beats) % BEATS_PER_BAR == 0) },
        ),
        stepStarts = stepStarts,
        passMillis = passMillis,
        beatMillis = beatMillis,
    )
}

private const val MILLIS_PER_MINUTE = 60_000.0
private const val BEATS_PER_BAR = 4
