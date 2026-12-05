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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.chordpro.progression.ProgressionSection
import com.pandulapeter.campfire.presentation.localization.pluralStringResource
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.progression_bars
import com.pandulapeter.campfire.presentation.resources.progression_closed
import com.pandulapeter.campfire.presentation.resources.progression_repeats
import com.pandulapeter.campfire.presentation.resources.progression_silence_name

/**
 * A section of the song: its chain of chords and, while it is the one looked at, what can follow them. Selecting a chord
 * shows it in the inspector and sounds it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProgressionSectionCard(
    state: ProgressionState,
    index: Int,
    section: ProgressionSection,
    name: String,
    chords: ProgressionChords,
    keys: List<String>,
    playback: ProgressionPlayback?,
) {
    val isSelected = index == state.sectionIndex
    val outline by animateColorAsState(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = { state.selectSection(index) },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(2.dp, outline),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp).animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionHeader(name = name, section = section)
            if (section.steps.isNotEmpty()) {
                val heard = playback?.bar?.takeIf { it.section == index }?.step
                val selected = if (isSelected) state.selectedStep ?: section.steps.lastIndex else null
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val silence = stringResource(Res.string.progression_silence_name)
                    section.steps.forEachIndexed { at, step ->
                        ProgressionChordCard(
                            chord = step.chord,
                            chords = chords,
                            caption = pluralStringResource(Res.plurals.progression_bars, step.bars, step.bars),
                            silence = silence,
                            isMarked = at == (heard ?: selected),
                            playedStrings = if (at == heard) {
                                step.chord?.let { soundingStrings(chords.strikesOf(section.rhythm, it), playback?.eighth ?: 0) }.orEmpty()
                            } else {
                                emptySet()
                            },
                            onClick = {
                                state.selectSection(index)
                                state.selectedStep = at
                                step.chord?.let { playback?.audition(it) }
                            },
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = isSelected && section.steps.isNotEmpty() && chords.frettedTuning != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                val heardBar = playback?.bar?.takeIf { it.section == index }
                ProgressionSectionTab(
                    section = section,
                    chords = chords,
                    isShown = state.isTabShown,
                    onShownChanged = { state.isTabShown = it },
                    heardStep = heardBar?.step,
                    heardEighth = if (heardBar == null) null else playback.eighth,
                )
            }
            AnimatedVisibility(visible = isSelected, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (section.steps.isEmpty()) {
                        ProgressionStart(state = state, keys = keys, chords = chords)
                    } else if (!section.isClosed) {
                        ProgressionBranches(section = section, chords = chords) { chord ->
                            state.changeSection { adding(chord) }
                            playback?.audition(chord)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    name: String,
    section: ProgressionSection,
) {
    val parts = listOfNotNull(
        stringResource(section.rhythm.label),
        stringResource(Res.string.progression_repeats, section.repeats),
        if (section.isClosed) stringResource(Res.string.progression_closed) else null,
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(modifier = Modifier.semantics { heading() }, text = name, style = MaterialTheme.typography.titleMedium)
        Text(text = parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
