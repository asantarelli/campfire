/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.progression

import com.pandulapeter.campfire.chordpro.chords.ChordNotation
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.chordpro.model.ChordTuning
import com.pandulapeter.campfire.presentation.ui.chords.shownChordName

/** How the chords of the tree are spelled and drawn for the player. */
internal data class ProgressionChords(
    val preferFlats: Boolean,
    val notation: ChordNotation,
    val tuning: ChordTuning?,
    val storedShapes: Map<String, String>,
) {
    /** The name of [chord] in the standard notation. */
    fun standardName(chord: ProgressionChord) = chord.name(preferFlats)

    /** The name of [chord] as the player reads it. */
    fun shownName(chord: ProgressionChord) = shownChordName(standardName(chord), notation)
}
