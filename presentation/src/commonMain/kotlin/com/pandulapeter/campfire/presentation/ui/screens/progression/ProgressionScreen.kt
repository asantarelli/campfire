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

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.data.model.preferences.UserPreferences
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.mapper.toChordNotation
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.progression_credit
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.chords.libraryKeys
import com.pandulapeter.campfire.presentation.ui.chrome.TOOL_PAGE_PADDING
import com.pandulapeter.campfire.presentation.ui.components.ScrollToTopOnRequest
import com.pandulapeter.campfire.presentation.ui.components.bleedHorizontally
import com.pandulapeter.campfire.presentation.ui.components.rememberRetainedScrollState
import com.pandulapeter.campfire.presentation.ui.dialogs.DialogType
import com.pandulapeter.campfire.presentation.ui.instrument.ToolInstrumentSetting
import com.pandulapeter.campfire.presentation.ui.instrument.chordTuning
import com.pandulapeter.campfire.presentation.ui.instrument.instrumentTuning
import com.pandulapeter.campfire.presentation.ui.instrument.storedChordShapes
import com.pandulapeter.campfire.presentation.ui.navigation.CampfireDestination
import com.pandulapeter.campfire.presentation.ui.practice.PracticePage

/**
 * The progression tree: a song's chords chosen branch by branch, section by section, each drawn on the player's instrument,
 * heard with a rhythm, and made into a new song of the library. The idea and its branches are those of the progression tree
 * of SkofGzz's Wiki Musical.
 */
@Composable
internal fun ProgressionScreen(
    modifier: Modifier = Modifier,
    viewModel: CampfireViewModel,
    contentPadding: PaddingValues,
) {
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val spelling = userPreferences?.chordSpelling ?: UserPreferences.ChordSpelling.Default
    val notation = spelling.notation.toChordNotation()
    val state = viewModel.progression
    val tonic = state.progression.sections.firstNotNullOfOrNull { it.tonic }
        ?: ProgressionChord(root = state.keyIndex, quality = if (state.isMinorStart) "m" else "")
    val preferFlats = when (spelling.accidentals) {
        UserPreferences.Accidentals.ORIGINAL -> prefersFlats(tonic)
        UserPreferences.Accidentals.SHARPS -> false
        UserPreferences.Accidentals.FLATS -> true
    }
    val tuning = userPreferences?.chordTuning()
    val storedShapes = tuning?.let { userPreferences?.storedChordShapes(it) }.orEmpty()
    val chords = remember(preferFlats, notation, tuning, storedShapes) {
        ProgressionChords(preferFlats = preferFlats, notation = notation, tuning = tuning, storedShapes = storedShapes)
    }
    val keys = remember(spelling.accidentals) { libraryKeys(spelling.accidentals) }
    val names = sectionNames(state.progression)
    val playback = rememberProgressionPlayback(state)
    val scrollState = rememberRetainedScrollState(viewModel.navigator.progressionScrollPosition)
    ScrollToTopOnRequest(
        requests = viewModel.navigator.scrollToTopRequests,
        destination = CampfireDestination.Progression,
        scrollState = scrollState,
        onSelectDestination = viewModel::selectTopLevelDestination,
    )
    PracticePage(
        modifier = modifier,
        scrollState = scrollState,
        contentPadding = contentPadding,
        main = {
            ToolInstrumentSetting(
                modifier = Modifier.bleedHorizontally(TOOL_PAGE_PADDING),
                instrument = userPreferences?.instrument ?: UserPreferences.Instrument.GUITAR,
                tuning = userPreferences?.instrumentTuning,
                notation = notation,
                onInstrumentClicked = { viewModel.dialogHost.showDialog(DialogType.Instrument) },
                onTuningClicked = { viewModel.dialogHost.showDialog(DialogType.Tuning) },
            )
            ProgressionActions(
                viewModel = viewModel,
                state = state,
                preferFlats = preferFlats,
                names = names,
            )
            if (playback != null && !state.progression.isEmpty) {
                ProgressionTransport(state = state, playback = playback, chords = chords)
            }
            ProgressionMap(state = state, names = names, chords = chords, keys = keys, playback = playback)
        },
        side = {
            ProgressionInspector(
                state = state,
                chords = chords,
                keys = keys,
                playback = playback,
                onAllShapes = { viewModel.dialogHost.showDialog(DialogType.ChordReference(it)) },
            )
            Text(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(Res.string.progression_credit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
    )
}
