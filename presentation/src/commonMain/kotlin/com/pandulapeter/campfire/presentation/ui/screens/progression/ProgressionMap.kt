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

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.chordpro.progression.Progression
import com.pandulapeter.campfire.chordpro.progression.SectionKind
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.progression_add
import com.pandulapeter.campfire.presentation.ui.chrome.TOOL_GROUP_GAP

/** The whole song, a card for each section in the order they are played, and the ways to add another. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProgressionMap(
    state: ProgressionState,
    names: List<String>,
    chords: ProgressionChords,
    keys: List<String>,
    playback: ProgressionPlayback?,
) = Column(
    modifier = Modifier.fillMaxWidth().animateContentSize(),
    verticalArrangement = Arrangement.spacedBy(TOOL_GROUP_GAP),
) {
    state.progression.sections.forEachIndexed { index, section ->
        ProgressionSectionCard(
            state = state,
            index = index,
            section = section,
            name = names[index],
            chords = chords,
            keys = keys,
            playback = playback,
        )
    }
    if (state.progression.sections.size < Progression.MAX_SECTIONS) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            SectionKind.entries.forEach { kind ->
                OutlinedButton(onClick = { state.addSection(kind) }) { Text(stringResource(Res.string.progression_add, stringResource(kind.label))) }
            }
        }
    }
}
