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

import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.runtime.Composable
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_metronome_body
import com.pandulapeter.campfire.presentation.resources.score_play_click_off
import com.pandulapeter.campfire.presentation.resources.score_play_click_on
import org.jetbrains.compose.resources.painterResource

/** The tempo something is practiced at, and whether [player] clicks its beats. */
@Composable
internal fun TempoControls(
    tempo: Int,
    onTempoChanged: (Int) -> Unit,
    player: SequencePlayer,
) {
    TempoStepper(tempo = tempo, onTempoChanged = onTempoChanged)
    IconToggleButton(checked = player.isClickEnabled, onCheckedChange = { player.toggleClick() }) {
        Icon(
            painter = painterResource(Res.drawable.ic_metronome_body),
            contentDescription = stringResource(if (player.isClickEnabled) Res.string.score_play_click_off else Res.string.score_play_click_on),
        )
    }
}
