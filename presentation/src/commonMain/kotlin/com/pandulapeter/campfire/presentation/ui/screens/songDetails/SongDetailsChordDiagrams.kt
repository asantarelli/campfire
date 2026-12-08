/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.songDetails

import com.pandulapeter.campfire.presentation.ui.songView.model.ChordDiagrams
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.pandulapeter.campfire.data.model.preferences.UserPreferences
import com.pandulapeter.campfire.presentation.mapper.toChordNotation
import com.pandulapeter.campfire.presentation.ui.instrument.chordTuning
import com.pandulapeter.campfire.presentation.ui.instrument.instrumentTuning
import com.pandulapeter.campfire.presentation.ui.instrument.storedChordShapes
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel

/**
 * What the Chords section of every page is drawn with, null where the diagrams are off. One for the whole pager, since
 * nothing in it belongs to one song: the instrument, the tuning, the player's shapes and whether the section is folded
 * are the same wherever a song is read. An instrument without shapes still gets one, with no tuning to draw in, so that
 * the first section keeps the chips that change it.
 */
@Composable
internal fun rememberChordDiagrams(
    viewModel: CampfireViewModel,
    userPreferences: UserPreferences?,
    shouldShowChords: Boolean,
): ChordDiagrams? {
    val preferences = userPreferences?.takeIf { shouldShowChords && it.areChordDiagramsEnabled } ?: return null
    val chordTuning = preferences.chordTuning()
    val storedChordShapes = chordTuning?.let { preferences.storedChordShapes(it) }.orEmpty()
    val instrument = preferences.instrument
    val instrumentTuning = preferences.instrumentTuning
    val isChordSectionFolded = preferences.isChordSectionFolded
    val notation = preferences.chordSpelling.notation.toChordNotation()
    return remember(chordTuning, storedChordShapes, instrument, instrumentTuning, isChordSectionFolded, notation) {
        ChordDiagrams(
            tuning = chordTuning,
            instrument = instrument,
            instrumentTuning = instrumentTuning,
            storedShapes = storedChordShapes,
            isFolded = isChordSectionFolded,
            onFoldToggled = viewModel.preferencesController::toggleChordSectionFold,
            notation = notation,
        )
    }
}
