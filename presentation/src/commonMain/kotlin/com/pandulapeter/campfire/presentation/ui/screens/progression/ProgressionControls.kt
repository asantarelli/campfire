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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.chordpro.progression.Progression
import com.pandulapeter.campfire.chordpro.progression.ProgressionRhythm
import com.pandulapeter.campfire.chordpro.progression.ProgressionSection
import com.pandulapeter.campfire.presentation.localization.pluralStringResource
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_add
import com.pandulapeter.campfire.presentation.resources.ic_subtract
import com.pandulapeter.campfire.presentation.resources.progression_bars
import com.pandulapeter.campfire.presentation.resources.progression_close
import com.pandulapeter.campfire.presentation.resources.progression_cut
import com.pandulapeter.campfire.presentation.resources.progression_duplicate
import com.pandulapeter.campfire.presentation.resources.progression_fewer_bars
import com.pandulapeter.campfire.presentation.resources.progression_fewer_repeats
import com.pandulapeter.campfire.presentation.resources.progression_more_bars
import com.pandulapeter.campfire.presentation.resources.progression_more_repeats
import com.pandulapeter.campfire.presentation.resources.progression_remove_section
import com.pandulapeter.campfire.presentation.resources.progression_repeats
import com.pandulapeter.campfire.presentation.resources.progression_silence
import com.pandulapeter.campfire.presentation.ui.components.controls.Stepper
import com.pandulapeter.campfire.presentation.ui.practice.ChoiceChips
import org.jetbrains.compose.resources.painterResource

/**
 * What can be done to the step selected and to its section: how long it is held, cutting the chain, closing the loop, how the
 * section is played, and copying or removing it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProgressionControls(
    state: ProgressionState,
    section: ProgressionSection,
    selected: Int,
) = Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val step = section.steps.getOrNull(selected) ?: return@Column
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        CountStepper(
            value = pluralStringResource(Res.plurals.progression_bars, step.bars, step.bars),
            count = step.bars,
            maximum = ProgressionSection.MAX_BARS,
            fewer = stringResource(Res.string.progression_fewer_bars),
            more = stringResource(Res.string.progression_more_bars),
            onChanged = { bars -> state.changeSection { holding(selected, bars) } },
        )
        CountStepper(
            value = stringResource(Res.string.progression_repeats, section.repeats),
            count = section.repeats,
            maximum = ProgressionSection.MAX_REPEATS,
            fewer = stringResource(Res.string.progression_fewer_repeats),
            more = stringResource(Res.string.progression_more_repeats),
            onChanged = { repeats -> state.changeSection { copy(repeats = repeats) } },
        )
    }
    AnimatedVisibility(visible = section.canClose, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Button(onClick = { state.changeSection { copy(isClosed = true) } }) { Text(stringResource(Res.string.progression_close)) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        OutlinedButton(
            enabled = !section.isClosed && section.steps.size < ProgressionSection.MAX_STEPS,
            onClick = { state.changeSection { adding(null) } },
        ) { Text(stringResource(Res.string.progression_silence)) }
        OutlinedButton(onClick = { state.changeSection { cutAt(selected) } }) { Text(stringResource(Res.string.progression_cut)) }
        OutlinedButton(
            enabled = state.progression.sections.size < Progression.MAX_SECTIONS,
            onClick = { state.replace(state.progression.duplicating(state.sectionIndex), state.sectionIndex + 1) },
        ) { Text(stringResource(Res.string.progression_duplicate)) }
        TextButton(onClick = state::removeSection) { Text(stringResource(Res.string.progression_remove_section)) }
    }
    ChoiceChips(
        labels = ProgressionRhythm.entries.map { stringResource(it.label) },
        selected = section.rhythm.ordinal,
        onSelected = { rhythm -> state.changeSection { copy(rhythm = ProgressionRhythm.entries[rhythm]) } },
    )
}

/** A count from one up to [maximum]. */
@Composable
private fun CountStepper(
    value: String,
    count: Int,
    maximum: Int,
    fewer: String,
    more: String,
    onChanged: (Int) -> Unit,
) = Stepper(
    value = value,
    valueKey = Unit,
    isDefault = true,
    decreaseIcon = painterResource(Res.drawable.ic_subtract),
    decreaseLabel = fewer,
    canDecrease = count > 1,
    onDecrease = { onChanged(count - 1) },
    increaseIcon = painterResource(Res.drawable.ic_add),
    increaseLabel = more,
    canIncrease = count < maximum,
    onIncrease = { onChanged(count + 1) },
    resetLabel = null,
    onReset = null,
)
