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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.chordpro.chords.ChordNotation
import com.pandulapeter.campfire.chordpro.training.FingerPattern
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.academy_alternate
import com.pandulapeter.campfire.presentation.resources.academy_diagonal
import com.pandulapeter.campfire.presentation.resources.academy_diminished
import com.pandulapeter.campfire.presentation.resources.academy_fret
import com.pandulapeter.campfire.presentation.resources.academy_fret_down
import com.pandulapeter.campfire.presentation.resources.academy_fret_up
import com.pandulapeter.campfire.presentation.resources.academy_little_finger
import com.pandulapeter.campfire.presentation.resources.academy_major
import com.pandulapeter.campfire.presentation.resources.academy_major_seventh
import com.pandulapeter.campfire.presentation.resources.academy_minor
import com.pandulapeter.campfire.presentation.resources.academy_minor_seventh
import com.pandulapeter.campfire.presentation.resources.academy_pedal
import com.pandulapeter.campfire.presentation.resources.academy_seventh
import com.pandulapeter.campfire.presentation.resources.academy_skipping
import com.pandulapeter.campfire.presentation.resources.academy_spider
import com.pandulapeter.campfire.presentation.resources.ic_add
import com.pandulapeter.campfire.presentation.resources.ic_subtract
import com.pandulapeter.campfire.presentation.ui.chords.LibraryKeyStepper
import com.pandulapeter.campfire.presentation.ui.components.controls.Stepper
import com.pandulapeter.campfire.presentation.ui.practice.ChoiceChips
import com.pandulapeter.campfire.presentation.ui.scales.scaleName
import org.jetbrains.compose.resources.painterResource

/** What is practiced: the kind of exercise, which one of it, and, below, its key and the fret it starts at. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AcademyPicker(
    state: AcademyState,
    keys: List<String>,
    notation: ChordNotation,
    strings: Int,
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val choice = state.choice
    AnimatedContent(
        targetState = choice.category,
        transitionSpec = { (fadeIn() togetherWith fadeOut()) using SizeTransform(clip = false) },
    ) { category ->
        when (category) {
            AcademyCategory.FINGERS -> ChoiceChips(
                labels = FingerPattern.entries.map { stringResource(it.label) },
                selected = choice.pattern.ordinal,
                onSelected = { state.choose { copy(pattern = FingerPattern.entries[it]) } },
            )

            AcademyCategory.SCALES -> ChoiceChips(
                labels = academyScales.map { scaleName(it) },
                selected = choice.scaleIndex,
                onSelected = { state.choose { copy(scaleIndex = it) } },
            )

            AcademyCategory.ARPEGGIOS -> ChoiceChips(
                labels = AcademyArpeggio.entries.map { stringResource(it.label) },
                selected = choice.arpeggio.ordinal,
                onSelected = { state.choose { copy(arpeggio = AcademyArpeggio.entries[it]) } },
            )
        }
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (choice.category != AcademyCategory.FINGERS) {
            LibraryKeyStepper(keys = keys, selectedIndex = choice.keyIndex, notation = notation, onSelected = { state.choose { copy(keyIndex = it) } })
        }
        val frets = academyFrets(choice, strings)
        val fret = choice.fret.coerceIn(frets)
        Stepper(
            value = stringResource(Res.string.academy_fret, fret),
            widestValues = listOf(stringResource(Res.string.academy_fret, frets.last)),
            isDefault = true,
            decreaseIcon = painterResource(Res.drawable.ic_subtract),
            decreaseLabel = stringResource(Res.string.academy_fret_down),
            canDecrease = fret > frets.first,
            onDecrease = { state.choose { copy(fret = fret - 1) } },
            increaseIcon = painterResource(Res.drawable.ic_add),
            increaseLabel = stringResource(Res.string.academy_fret_up),
            canIncrease = fret < frets.last,
            onIncrease = { state.choose { copy(fret = fret + 1) } },
            resetLabel = null,
            onReset = null,
        )
    }
}

private val FingerPattern.label
    get() = when (this) {
        FingerPattern.SPIDER -> Res.string.academy_spider
        FingerPattern.ALTERNATE -> Res.string.academy_alternate
        FingerPattern.LITTLE_FINGER -> Res.string.academy_little_finger
        FingerPattern.DIAGONAL -> Res.string.academy_diagonal
        FingerPattern.SKIPPING -> Res.string.academy_skipping
        FingerPattern.PEDAL -> Res.string.academy_pedal
    }

private val AcademyArpeggio.label
    get() = when (this) {
        AcademyArpeggio.MAJOR -> Res.string.academy_major
        AcademyArpeggio.MINOR -> Res.string.academy_minor
        AcademyArpeggio.SEVENTH -> Res.string.academy_seventh
        AcademyArpeggio.MAJOR_SEVENTH -> Res.string.academy_major_seventh
        AcademyArpeggio.MINOR_SEVENTH -> Res.string.academy_minor_seventh
        AcademyArpeggio.DIMINISHED -> Res.string.academy_diminished
    }
