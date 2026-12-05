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

import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.Score

/**
 * A score of the measure [index] alone, played [times] over with no gap: what a measure being practiced is heard as. It starts at
 * the tempo the whole score has reached there.
 */
public fun Score.measureLoop(index: Int, times: Int): Score {
    val header = headers.getOrNull(index) ?: return this
    val changesBefore = tracks.flatMap { track -> track.measures.take(index).flatMap { measure -> measure.voices.flatten() } }
    val reached = changesBefore.filter { it.tempo != null }.maxByOrNull { it.start }?.tempo ?: tempo
    return copy(
        tempo = reached,
        headers = listOf(header.copy(isRepeatOpen = true, repeatClose = times, repeatAlternative = 0)),
        tracks = tracks.map { track -> track.copy(measures = listOf(track.measures.getOrNull(index) ?: Measure(emptyList()))) },
    ).timed()
}
