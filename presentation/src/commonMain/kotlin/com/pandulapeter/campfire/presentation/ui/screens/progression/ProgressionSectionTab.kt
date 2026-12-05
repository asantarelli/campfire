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
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.pandulapeter.campfire.chordpro.progression.ProgressionRhythm
import com.pandulapeter.campfire.chordpro.progression.ProgressionSection
import com.pandulapeter.campfire.chordpro.progression.ProgressionStep
import com.pandulapeter.campfire.chordpro.progression.ProgressionTab
import com.pandulapeter.campfire.chordpro.tabs.ChordProTabs
import com.pandulapeter.campfire.presentation.localization.pluralStringResource
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.progression_bars
import com.pandulapeter.campfire.presentation.resources.progression_silence_name
import com.pandulapeter.campfire.presentation.resources.progression_tab
import com.pandulapeter.campfire.presentation.resources.progression_tab_fingers
import com.pandulapeter.campfire.presentation.resources.progression_tab_strums
import com.pandulapeter.campfire.presentation.ui.components.animatePlacement
import com.pandulapeter.campfire.presentation.ui.tuner.noteName

/**
 * The tablature of a section under its chords, a bar for each step, with the chip that shows and hides it and a line
 * saying how to read it. The bars wrap, so none is ever past the edge.
 *
 * @param heardStep The step being played, null while the section is not heard.
 * @param heardEighth The eighth of its bar reached.
 */
@Composable
internal fun ProgressionSectionTab(
    section: ProgressionSection,
    chords: ProgressionChords,
    isShown: Boolean,
    onShownChanged: (Boolean) -> Unit,
    heardStep: Int?,
    heardEighth: Int?,
) = Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    FilterChip(
        selected = isShown,
        onClick = { onShownChanged(!isShown) },
        label = { Text(stringResource(Res.string.progression_tab)) },
    )
    AnimatedVisibility(visible = isShown, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TabBars(section = section, chords = chords, heardStep = heardStep, heardEighth = heardEighth)
            val isStrummed = section.rhythm == ProgressionRhythm.STRUM || section.rhythm == ProgressionRhythm.UP_AND_DOWN
            Crossfade(targetState = isStrummed, label = "progressionTabLegend") { strummed ->
                Text(
                    modifier = Modifier.fillMaxWidth(),
                    text = stringResource(if (strummed) Res.string.progression_tab_strums else Res.string.progression_tab_fingers),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TabBars(
    section: ProgressionSection,
    chords: ProgressionChords,
    heardStep: Int?,
    heardEighth: Int?,
) = BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val tuning = chords.frettedTuning ?: return@BoxWithConstraints
    // The columns follow the text size, and give way to it only where a bar would not fit the card.
    val fontScale = LocalDensity.current.fontScale
    val slotWidth = min(SLOT_WIDTH * fontScale, (maxWidth - NAME_WIDTH * fontScale) / ProgressionTab.SLOTS)
    // The top line first, named the way the tabs of a song name their strings.
    val stringNames = ChordProTabs.emptyStaff(tuning.strings) { noteName(it, chords.notation) }.map { it.substringBefore('|').trim() }
    val placement = Modifier.animatePlacement(MaterialTheme.motionScheme.defaultSpatialSpec())
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        section.steps.forEachIndexed { index, step ->
            ProgressionTabBar(
                modifier = placement,
                title = titleOf(step, chords),
                stringNames = stringNames,
                columns = ProgressionTab.columns(step.chord?.let { chords.strikesOf(section.rhythm, it) }.orEmpty()),
                cursor = if (index == heardStep) heardEighth else null,
                nameWidth = NAME_WIDTH * fontScale,
                slotWidth = slotWidth,
            )
        }
    }
}

/** What a bar of tablature is headed with: its chord, and for how many bars where that is more than the one drawn. */
@Composable
private fun titleOf(step: ProgressionStep, chords: ProgressionChords): String {
    val name = step.chord?.let(chords::shownName) ?: stringResource(Res.string.progression_silence_name)
    return if (step.bars == 1) name else listOf(name, pluralStringResource(Res.plurals.progression_bars, step.bars, step.bars)).joinToString(" · ")
}

private val SLOT_WIDTH = 28.dp
private val NAME_WIDTH = 22.dp
