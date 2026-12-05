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

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.data.model.preferences.UserPreferences
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.instrument_bass
import com.pandulapeter.campfire.presentation.resources.progression_to_tab
import com.pandulapeter.campfire.presentation.resources.progression_to_tab_bass
import com.pandulapeter.campfire.presentation.resources.progression_to_tab_chords
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.components.menu.OverflowMenu
import com.pandulapeter.campfire.presentation.ui.instrument.instrumentLabel
import com.pandulapeter.campfire.presentation.ui.screens.tabEditor.progressionScore

/**
 * Writes the song of the tree out as a score and opens it in the tablature editor, with or without a bass track. Nothing is saved
 * until the editor saves it.
 *
 * @param names The name of each section of the song.
 */
@Composable
internal fun ProgressionToTab(
    viewModel: CampfireViewModel,
    state: ProgressionState,
    chords: ProgressionChords,
    names: List<String>,
) {
    val tuning = chords.frettedTuning ?: return
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val trackName = instrumentLabel(userPreferences?.instrument ?: UserPreferences.Instrument.GUITAR)
    val bassName = stringResource(Res.string.instrument_bass)
    val open = { bass: String? ->
        val score = progressionScore(
            progression = state.progression,
            tempo = state.tempo,
            tuning = tuning,
            trackName = trackName,
            bassName = bass,
            strikesOf = chords::strikesOf,
            chordName = chords::standardName,
            sectionName = { names[it] },
        )
        if (score != null) viewModel.openInTabEditor(score)
    }
    OverflowMenu(button = { show -> FilledTonalButton(onClick = show) { Text(stringResource(Res.string.progression_to_tab)) } }) { select ->
        DropdownMenuItem(text = { Text(stringResource(Res.string.progression_to_tab_chords)) }, onClick = { select { open(null) } })
        DropdownMenuItem(text = { Text(stringResource(Res.string.progression_to_tab_bass)) }, onClick = { select { open(bassName) } })
    }
}
