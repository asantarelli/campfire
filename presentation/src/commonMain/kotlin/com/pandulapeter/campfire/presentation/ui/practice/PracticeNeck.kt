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

import com.pandulapeter.campfire.chordpro.scales.Scales
import com.pandulapeter.campfire.data.model.preferences.UserPreferences
import com.pandulapeter.campfire.presentation.ui.scales.ScaleDiagramGeometry
import com.pandulapeter.campfire.presentation.ui.scales.scaleDiagramGeometryOf

/** The instruments with no neck of frets to practice on: a keyboard has none, a banjo's drone string starts at the fifth fret and a violin has no frets. */
internal val UNTRAINED_INSTRUMENTS = setOf(
    UserPreferences.Instrument.KEYBOARD,
    UserPreferences.Instrument.OTHER,
    UserPreferences.Instrument.BANJO,
    UserPreferences.Instrument.VIOLIN,
)

/** The neck of [instrument] strung with [strings], for a practice to put its own dots on. */
internal fun emptyNeckOf(strings: List<Int>, instrument: UserPreferences.Instrument): ScaleDiagramGeometry =
    scaleDiagramGeometryOf(Scales.all.first { it.intervals.size == CHROMATIC_NOTES }, root = 0, strings = strings, instrument = instrument)

/** How many notes the chromatic scale has, which is every one: the scale that puts a dot wherever a practice asks. */
private const val CHROMATIC_NOTES = 12
