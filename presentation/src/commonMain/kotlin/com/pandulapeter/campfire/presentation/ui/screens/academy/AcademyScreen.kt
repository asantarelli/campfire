/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.academy

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.data.model.preferences.UserPreferences
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.mapper.toChordNotation
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.training_needs_strings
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
import com.pandulapeter.campfire.presentation.ui.practice.PracticeChordCell
import com.pandulapeter.campfire.presentation.ui.practice.PracticePage
import com.pandulapeter.campfire.presentation.ui.practice.UNTRAINED_INSTRUMENTS
import com.pandulapeter.campfire.presentation.ui.practice.emptyNeckOf
import com.pandulapeter.campfire.presentation.ui.practice.practiceChord
import com.pandulapeter.campfire.presentation.ui.scales.ScaleDiagramGeometry

/**
 * The practice academy: finger exercises, scales and arpeggios walked a note at a time on the neck of the player's
 * instrument, with the chord of an arpeggio drawn beside it. An instrument without a neck of frets gets a line saying so.
 */
@Composable
internal fun AcademyScreen(
    modifier: Modifier = Modifier,
    viewModel: CampfireViewModel,
    contentPadding: PaddingValues,
) {
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val spelling = userPreferences?.chordSpelling ?: UserPreferences.ChordSpelling.Default
    val notation = spelling.notation.toChordNotation()
    val instrument = userPreferences?.instrument ?: UserPreferences.Instrument.GUITAR
    // The tuner lists the strings from the lowest, and a neck is drawn from the highest.
    val strings = userPreferences?.instrumentTuning?.strings?.reversed().orEmpty()
    val neck = remember(strings, instrument) {
        if (strings.isEmpty() || instrument in UNTRAINED_INSTRUMENTS) null else emptyNeckOf(strings, instrument) as? ScaleDiagramGeometry.Fretboard
    }
    val state = viewModel.academy
    val scrollState = rememberRetainedScrollState(viewModel.navigator.academyScrollPosition)
    ScrollToTopOnRequest(
        requests = viewModel.navigator.scrollToTopRequests,
        destination = CampfireDestination.Academy,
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
                instrument = instrument,
                tuning = userPreferences?.instrumentTuning,
                notation = notation,
                onInstrumentClicked = { viewModel.dialogHost.showDialog(DialogType.Instrument) },
                onTuningClicked = { viewModel.dialogHost.showDialog(DialogType.Tuning) },
            )
            if (neck == null) {
                Text(
                    modifier = Modifier.fillMaxWidth(),
                    text = stringResource(Res.string.training_needs_strings),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            } else {
                AcademyCategories(state)
                val notes = remember(state.choice, strings) { academyNotes(state.choice, strings) }
                if (notes.isNotEmpty()) {
                    AcademyPractice(viewModel = viewModel, state = state, notes = notes, neck = neck, notation = notation)
                }
            }
        },
        side = {
            if (neck != null) {
                AcademyPicker(
                    state = state,
                    keys = remember(spelling.accidentals) { libraryKeys(spelling.accidentals) },
                    notation = notation,
                    strings = strings.size,
                )
                AcademyChord(viewModel = viewModel, choice = state.choice, preferFlats = spelling.accidentals == UserPreferences.Accidentals.FLATS)
            }
        },
    )
}

/** The chord an arpeggio spells out, drawn on the player's instrument; selecting it opens every shape of it. */
@Composable
private fun AcademyChord(
    viewModel: CampfireViewModel,
    choice: AcademyChoice,
    preferFlats: Boolean,
) = AnimatedVisibility(
    visible = choice.category == AcademyCategory.ARPEGGIOS,
    enter = fadeIn() + expandVertically(),
    exit = fadeOut() + shrinkVertically(),
) {
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val notation = (userPreferences?.chordSpelling ?: UserPreferences.ChordSpelling.Default).notation.toChordNotation()
    val tuning = userPreferences?.chordTuning()
    val name = academyChordName(choice, preferFlats)
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PracticeChordCell(
            name = name,
            notation = notation,
            tuning = tuning,
            storedShapes = tuning?.let { userPreferences?.storedChordShapes(it) }.orEmpty(),
            scale = CHORD_SCALE,
            onClick = { tuning?.let { practiceChord(name, notation, it) }?.let { viewModel.dialogHost.showDialog(DialogType.ChordReference(it)) } },
        )
    }
}

private const val CHORD_SCALE = 1.4f
