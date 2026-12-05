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

import com.pandulapeter.campfire.guitarpro.model.MeasureHeader
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.model.Track

public object NewScore {

    public const val DEFAULT_TEMPO: Int = 90

    /**
     * A score of one track with one silent measure of four quarters, to be written in.
     *
     * @param strings the tuning, one MIDI note per string from the highest to the lowest.
     */
    public fun of(trackName: String, strings: List<Int>): Score {
        val header = MeasureHeader(numerator = 4, denominator = 4)
        return Score(
            tempo = DEFAULT_TEMPO,
            headers = listOf(header),
            tracks = listOf(
                Track(
                    name = trackName,
                    strings = strings,
                    capo = 0,
                    isPercussion = false,
                    measures = listOf(silentMeasure(header.length)),
                ),
            ),
        ).timed()
    }
}
