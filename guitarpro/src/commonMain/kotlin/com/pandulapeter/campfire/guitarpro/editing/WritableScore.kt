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

import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.Score

/**
 * A score made elsewhere as the editor writes in one (see [ScoreEditing]): the first voice of every measure full, cut after the
 * last beat that fits it and filled with rests, and a second voice beside it. A file may hold a pickup shorter than its measure,
 * or a measure its first voice says nothing in.
 */
public fun Score.writable(): Score = copy(
    tracks = tracks.map { track ->
        track.copy(
            measures = track.measures.mapIndexed { index, measure ->
                val written = measure.voices.firstOrNull().orEmpty().filter { it.status != BeatStatus.EMPTY }
                val others = measure.voices.drop(1).ifEmpty { listOf(emptyList()) }
                Measure(listOf(fitted(written, headers[index].length)) + others)
            },
        )
    },
).timed()
