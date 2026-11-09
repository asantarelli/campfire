/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.dialogs.score

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_add
import com.pandulapeter.campfire.presentation.resources.ic_metronome_body
import com.pandulapeter.campfire.presentation.resources.ic_pause
import com.pandulapeter.campfire.presentation.resources.ic_play
import com.pandulapeter.campfire.presentation.resources.ic_subtract
import com.pandulapeter.campfire.presentation.resources.score_play_click_off
import com.pandulapeter.campfire.presentation.resources.score_play_click_on
import com.pandulapeter.campfire.presentation.resources.score_play_faster
import com.pandulapeter.campfire.presentation.resources.score_play_slower
import com.pandulapeter.campfire.presentation.resources.score_play_speed
import com.pandulapeter.campfire.presentation.resources.score_play_start
import com.pandulapeter.campfire.presentation.resources.score_play_stop
import org.jetbrains.compose.resources.painterResource

/** Play and pause the score with its own sound, and the speed it is played at, which the cursor on the page follows. */
@Composable
internal fun ScorePlayControls(player: ScorePlayer) {
    IconButton(enabled = player.canPlay, onClick = { if (player.isPlaying) player.pause() else player.play() }) {
        Icon(
            painter = painterResource(if (player.isPlaying) Res.drawable.ic_pause else Res.drawable.ic_play),
            contentDescription = stringResource(if (player.isPlaying) Res.string.score_play_stop else Res.string.score_play_start),
        )
    }
    IconButton(
        modifier = Modifier.size(PLAY_STEP_SIZE),
        enabled = player.canPlay,
        onClick = { player.changeSpeed(player.speedPercent - ScorePlayer.SPEED_STEP) },
    ) {
        Icon(painter = painterResource(Res.drawable.ic_subtract), contentDescription = stringResource(Res.string.score_play_slower))
    }
    Text(
        text = stringResource(Res.string.score_play_speed, player.speedPercent),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    IconButton(
        modifier = Modifier.size(PLAY_STEP_SIZE),
        enabled = player.canPlay,
        onClick = { player.changeSpeed(player.speedPercent + ScorePlayer.SPEED_STEP) },
    ) {
        Icon(painter = painterResource(Res.drawable.ic_add), contentDescription = stringResource(Res.string.score_play_faster))
    }
    IconToggleButton(enabled = player.canPlay, checked = player.isClickEnabled, onCheckedChange = { player.toggleClick() }) {
        Icon(
            painter = painterResource(Res.drawable.ic_metronome_body),
            contentDescription = stringResource(if (player.isClickEnabled) Res.string.score_play_click_off else Res.string.score_play_click_on),
        )
    }
}

private val PLAY_STEP_SIZE = 36.dp
