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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.chordpro.progression.ProgressionSuggestions
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.progression_begin
import com.pandulapeter.campfire.presentation.resources.progression_link
import com.pandulapeter.campfire.presentation.resources.progression_major
import com.pandulapeter.campfire.presentation.resources.progression_minor
import com.pandulapeter.campfire.presentation.resources.progression_start
import com.pandulapeter.campfire.presentation.ui.chords.LibraryKeyStepper
import com.pandulapeter.campfire.presentation.ui.practice.ChoiceChips

/** What an empty section offers: a first chord in a key, and a way on from where the section before it ended. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProgressionStart(
    state: ProgressionState,
    keys: List<String>,
    chords: ProgressionChords,
) = Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Heading(stringResource(Res.string.progression_start))
    LibraryKeyStepper(keys = keys, selectedIndex = state.keyIndex, notation = chords.notation, onSelected = { state.keyIndex = it })
    ChoiceChips(
        labels = listOf(stringResource(Res.string.progression_major), stringResource(Res.string.progression_minor)),
        selected = if (state.isMinorStart) 1 else 0,
        onSelected = { state.isMinorStart = it == 1 },
    )
    val first = ProgressionChord(root = state.keyIndex, quality = if (state.isMinorStart) "m" else "")
    Button(onClick = { state.changeSection { adding(first) } }) {
        Text(stringResource(Res.string.progression_begin, chords.shownName(first)))
    }
    val previous = state.progression.sections.getOrNull(state.sectionIndex - 1)
    val ending = previous?.steps?.lastOrNull { it.chord != null }?.chord
    val tonic = previous?.tonic
    if (ending != null && tonic != null) {
        Heading(stringResource(Res.string.progression_link, chords.shownName(ending)))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProgressionSuggestions.after(ending, tonic).forEach { suggestion ->
                ProgressionChordCard(
                    chord = suggestion.chord,
                    chords = chords,
                    caption = stringResource(suggestion.role.label),
                    silence = "",
                    onClick = { state.changeSection { adding(suggestion.chord) } },
                )
            }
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
