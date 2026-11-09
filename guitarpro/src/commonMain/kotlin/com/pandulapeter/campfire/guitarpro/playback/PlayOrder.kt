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

import com.pandulapeter.campfire.guitarpro.model.MeasureHeader

/** The order the measures of a score are played in, with its repeats and its endings written out. */
public object PlayOrder {

    /**
     * The index of each measure played, in turn. A repeat that opens at a measure and closes at a later one is played as many
     * times as the closing measure says; a measure that belongs to some of the endings is skipped on the passes it does not belong
     * to, and a repeat with no opening goes back to the start of the score, or to where the one before it ended.
     */
    public fun of(headers: List<MeasureHeader>): List<Int> {
        val order = ArrayList<Int>(headers.size)
        var index = 0
        var start = 0
        var pass = 1
        while (index < headers.size && order.size < MAX_MEASURES) {
            val header = headers[index]
            if (header.isRepeatOpen) start = index
            val endings = header.repeatAlternative
            if (endings != 0 && endings and (1 shl (pass - 1).coerceAtMost(MAX_ENDING_BIT)) == 0) {
                index++
                continue
            }
            order += index
            if (header.repeatClose > pass) {
                pass++
                index = start
                continue
            }
            if (header.repeatClose > -1) {
                pass = 1
                start = index + 1
            }
            index++
        }
        return order
    }

    /** A damaged file cannot make the list endless. */
    private const val MAX_MEASURES = 20_000
    private const val MAX_ENDING_BIT = 30
}
