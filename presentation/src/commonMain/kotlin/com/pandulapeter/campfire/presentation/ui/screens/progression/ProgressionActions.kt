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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.chordpro.progression.Progression
import com.pandulapeter.campfire.chordpro.progression.ProgressionChordPro
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_undo
import com.pandulapeter.campfire.presentation.resources.progression_create
import com.pandulapeter.campfire.presentation.resources.progression_new
import com.pandulapeter.campfire.presentation.resources.progression_random
import com.pandulapeter.campfire.presentation.resources.progression_undo
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.dialogs.DialogType
import org.jetbrains.compose.resources.painterResource

/**
 * What can be done to the whole song: drawing one up at random, taking the last change back, starting over, and making a
 * song of the library of it where the library may be added to.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProgressionActions(
    viewModel: CampfireViewModel,
    state: ProgressionState,
    chords: ProgressionChords,
    names: List<String>,
) = FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    val isReadOnly by viewModel.preferencesController.isPerformanceModeEnabled.collectAsStateWithLifecycle()
    val areSongsEnabled by viewModel.preferencesController.areSongsEnabled.collectAsStateWithLifecycle()
    FilledTonalButton(onClick = { viewModel.dialogHost.showDialog(DialogType.RandomSong) }) {
        Text(stringResource(Res.string.progression_random))
    }
    IconButton(enabled = state.canUndo, onClick = state::undo) {
        Icon(painter = painterResource(Res.drawable.ic_undo), contentDescription = stringResource(Res.string.progression_undo))
    }
    TextButton(enabled = !state.progression.isEmpty, onClick = { state.replace(Progression.EMPTY, section = 0) }) {
        Text(stringResource(Res.string.progression_new))
    }
    val features by viewModel.userPreferences.collectAsStateWithLifecycle()
    AnimatedVisibility(
        visible = !isReadOnly && areSongsEnabled && !state.progression.isEmpty && features?.isTabEditorEnabled != false,
        enter = fadeIn() + expandHorizontally(),
        exit = fadeOut() + shrinkHorizontally(),
    ) {
        ProgressionToTab(viewModel = viewModel, state = state, chords = chords, names = names)
    }
    AnimatedVisibility(
        visible = !isReadOnly && areSongsEnabled && !state.progression.isEmpty,
        enter = fadeIn() + expandHorizontally(),
        exit = fadeOut() + shrinkHorizontally(),
    ) {
        Button(
            onClick = {
                val text = ProgressionChordPro.text(
                    progression = state.progression,
                    preferFlats = chords.preferFlats,
                    tempo = state.tempo,
                    tuning = chords.frettedTuning?.takeIf { state.isTabShown },
                    shapeOf = chords::fretsOf,
                ) { names[it] }
                viewModel.openNewSongOn(text)
            },
        ) {
            Text(stringResource(Res.string.progression_create))
        }
    }
}
