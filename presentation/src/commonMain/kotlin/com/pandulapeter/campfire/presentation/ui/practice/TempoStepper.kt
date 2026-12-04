/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.practice

import androidx.compose.runtime.Composable
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_add
import com.pandulapeter.campfire.presentation.resources.ic_subtract
import com.pandulapeter.campfire.presentation.resources.practice_faster
import com.pandulapeter.campfire.presentation.resources.practice_slower
import com.pandulapeter.campfire.presentation.resources.practice_tempo
import com.pandulapeter.campfire.presentation.ui.components.controls.Stepper
import org.jetbrains.compose.resources.painterResource

/** The tempo something is practiced at, a step at a time within what can be practiced. */
@Composable
internal fun TempoStepper(
    tempo: Int,
    onTempoChanged: (Int) -> Unit,
) = Stepper(
    value = stringResource(Res.string.practice_tempo, tempo),
    widestValues = listOf(stringResource(Res.string.practice_tempo, TEMPO_MAX)),
    valueKey = Unit,
    isDefault = true,
    decreaseIcon = painterResource(Res.drawable.ic_subtract),
    decreaseLabel = stringResource(Res.string.practice_slower),
    canDecrease = tempo > TEMPO_MIN,
    onDecrease = { onTempoChanged((tempo - TEMPO_STEP).coerceAtLeast(TEMPO_MIN)) },
    increaseIcon = painterResource(Res.drawable.ic_add),
    increaseLabel = stringResource(Res.string.practice_faster),
    canIncrease = tempo < TEMPO_MAX,
    onIncrease = { onTempoChanged((tempo + TEMPO_STEP).coerceAtMost(TEMPO_MAX)) },
    resetLabel = null,
    onReset = null,
    repeatsOnHold = true,
)

internal const val TEMPO_MIN = 40
internal const val TEMPO_MAX = 220
private const val TEMPO_STEP = 5
