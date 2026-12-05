/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.editing

import com.pandulapeter.campfire.guitarpro.model.Beat
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.MeasureHeader
import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS
import com.pandulapeter.campfire.guitarpro.model.Score

/** The figures a rest is made of, the longest first. */
private val FIGURES = listOf(1, 2, 4, 8, 16, 32, 64)

internal fun restOf(duration: Duration) = Beat(start = 0, duration = duration, status = BeatStatus.REST, notes = emptyList())

/** The rests that last [ticks], as few and as long as there are; what no figure is short enough for is left out. */
internal fun restsOf(ticks: Int): List<Beat> {
    var left = ticks
    return buildList {
        for (value in FIGURES) {
            val figure = Duration(value)
            while (figure.ticks <= left) {
                add(restOf(figure))
                left -= figure.ticks
            }
        }
    }
}

/** A measure of [length] ticks with nothing played, and the second voice a file of Guitar Pro 5 always has, empty. */
internal fun silentMeasure(length: Int) = Measure(listOf(restsOf(length), emptyList()))

/** The beats that fit a measure of [length] ticks, cut after the last that does and filled with rests up to the end of it. */
internal fun fitted(beats: List<Beat>, length: Int): List<Beat> {
    var filled = 0
    val kept = beats.takeWhile { beat ->
        (filled + beat.duration.ticks <= length).also { fits -> if (fits) filled += beat.duration.ticks }
    }
    return kept + restsOf(length - filled)
}

/**
 * [beats] with the one at [index] lasting [duration]: what it frees becomes rests after it, and what it needs is taken from the
 * beats that follow. `null` where the measure has not that much left from there on.
 */
internal fun lasting(beats: List<Beat>, index: Int, duration: Duration): List<Beat>? {
    val beat = beats[index]
    var spare = beat.duration.ticks - duration.ticks
    var next = index + 1
    while (spare < 0) {
        spare += beats.getOrNull(next++)?.duration?.ticks ?: return null
    }
    return beats.take(index) + beat.copy(duration = duration) + restsOf(spare) + beats.drop(next)
}

/** A score put together by hand, with every measure and beat starting where the durations before it end, as one that is read. */
public fun Score.withTiming(): Score = timed()

/** The score with every measure and every beat starting where the durations before it end. */
internal fun Score.timed(): Score {
    var start = QUARTER_TICKS
    val headers = headers.map { header -> header.copy(start = start).also { start += header.length } }
    return copy(
        headers = headers,
        tracks = tracks.map { track ->
            track.copy(measures = track.measures.mapIndexed { index, measure -> measure.timedFrom(headers[index]) })
        },
    )
}

private fun Measure.timedFrom(header: MeasureHeader) = Measure(
    voices.map { beats ->
        var start = header.start
        beats.map { beat -> beat.copy(start = start).also { start += beat.duration.ticks } }
    },
)
