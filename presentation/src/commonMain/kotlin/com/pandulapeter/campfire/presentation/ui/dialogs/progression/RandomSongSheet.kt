/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.dialogs.progression

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.chordpro.progression.ProgressionForm
import com.pandulapeter.campfire.chordpro.progression.ProgressionLevel
import com.pandulapeter.campfire.chordpro.progression.ProgressionStyle
import com.pandulapeter.campfire.data.model.preferences.UserPreferences
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.mapper.toChordNotation
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.progression_any_key
import com.pandulapeter.campfire.presentation.resources.progression_any_style
import com.pandulapeter.campfire.presentation.resources.progression_chosen_key
import com.pandulapeter.campfire.presentation.resources.progression_form_essential
import com.pandulapeter.campfire.presentation.resources.progression_form_full
import com.pandulapeter.campfire.presentation.resources.progression_generate
import com.pandulapeter.campfire.presentation.resources.progression_key
import com.pandulapeter.campfire.presentation.resources.progression_level
import com.pandulapeter.campfire.presentation.resources.progression_level_advanced
import com.pandulapeter.campfire.presentation.resources.progression_level_beginner
import com.pandulapeter.campfire.presentation.resources.progression_level_intermediate
import com.pandulapeter.campfire.presentation.resources.progression_random_title
import com.pandulapeter.campfire.presentation.resources.progression_structure
import com.pandulapeter.campfire.presentation.resources.progression_style
import com.pandulapeter.campfire.presentation.resources.progression_tempo
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.chords.LibraryKeyStepper
import com.pandulapeter.campfire.presentation.ui.chords.libraryKeys
import com.pandulapeter.campfire.presentation.ui.components.bounceVerticalScroll
import com.pandulapeter.campfire.presentation.ui.components.fadingTopEdge
import com.pandulapeter.campfire.presentation.ui.dialogs.DialogType
import com.pandulapeter.campfire.presentation.ui.dialogs.sheet.BottomSheetConfirmButton
import com.pandulapeter.campfire.presentation.ui.dialogs.sheet.CampfireBottomSheet
import com.pandulapeter.campfire.presentation.ui.dialogs.sheet.sheetContainerColor
import com.pandulapeter.campfire.presentation.ui.practice.ChoiceChips
import com.pandulapeter.campfire.presentation.ui.practice.TempoStepper
import com.pandulapeter.campfire.presentation.ui.screens.progression.RandomOptions
import com.pandulapeter.campfire.presentation.ui.screens.progression.label

/** The options of a random song: its level, its style, its key, its tempo and how long it is, each of which may be left to chance. */
@Composable
internal fun RandomSongSheet(
    viewModel: CampfireViewModel,
    dialog: DialogType.RandomSong,
) {
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val spelling = userPreferences?.chordSpelling ?: UserPreferences.ChordSpelling.Default
    val notation = spelling.notation.toChordNotation()
    var options by remember { mutableStateOf(viewModel.progression.randomOptions) }
    CampfireBottomSheet(
        title = stringResource(Res.string.progression_random_title),
        actions = { close ->
            BottomSheetConfirmButton(
                onClick = {
                    viewModel.progression.generate(options)
                    close()
                },
            ) { Text(stringResource(Res.string.progression_generate)) }
        },
        onDismiss = { viewModel.dialogHost.dismissSheet(dialog) },
    ) { contentPadding ->
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .fadingTopEdge(scrollState, sheetContainerColor())
                .bounceVerticalScroll(scrollState)
                .padding(contentPadding)
                .padding(top = 8.dp, bottom = 16.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Heading(stringResource(Res.string.progression_level))
            ChoiceChips(
                labels = listOf(
                    stringResource(Res.string.progression_level_beginner),
                    stringResource(Res.string.progression_level_intermediate),
                    stringResource(Res.string.progression_level_advanced),
                ),
                selected = options.level.ordinal,
                onSelected = { options = options.copy(level = ProgressionLevel.entries[it]) },
            )
            Heading(stringResource(Res.string.progression_style))
            ChoiceChips(
                labels = listOf(stringResource(Res.string.progression_any_style)) + ProgressionStyle.entries.map { stringResource(it.label) },
                selected = options.style?.let { it.ordinal + 1 } ?: 0,
                // Another style brings its own tempo with it.
                onSelected = { options = options.copy(style = ProgressionStyle.entries.getOrNull(it - 1), tempo = null) },
            )
            Heading(stringResource(Res.string.progression_key))
            ChoiceChips(
                labels = listOf(stringResource(Res.string.progression_any_key), stringResource(Res.string.progression_chosen_key)),
                selected = if (options.keyIndex == null) 0 else 1,
                onSelected = { options = options.copy(keyIndex = if (it == 0) null else viewModel.progression.keyIndex) },
            )
            AnimatedVisibility(visible = options.keyIndex != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                LibraryKeyStepper(
                    keys = remember(spelling.accidentals) { libraryKeys(spelling.accidentals) },
                    selectedIndex = options.keyIndex ?: viewModel.progression.keyIndex,
                    notation = notation,
                    onSelected = { options = options.copy(keyIndex = it) },
                )
            }
            Heading(stringResource(Res.string.progression_tempo))
            TempoStepper(tempo = options.tempo ?: options.style?.tempo ?: ANY_STYLE_TEMPO, onTempoChanged = { options = options.copy(tempo = it) })
            Heading(stringResource(Res.string.progression_structure))
            ChoiceChips(
                labels = listOf(stringResource(Res.string.progression_form_full), stringResource(Res.string.progression_form_essential)),
                selected = options.form.ordinal,
                onSelected = { options = options.copy(form = ProgressionForm.entries[it]) },
            )
        }
    }
}

@Composable
private fun Heading(text: String) = Text(
    modifier = Modifier.fillMaxWidth(),
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
)

/** What the tempo stepper starts from while the style is left to chance. */
private const val ANY_STYLE_TEMPO = 90
