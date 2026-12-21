/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.backingTrack

import androidx.compose.runtime.Composable
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_music_note
import com.pandulapeter.campfire.presentation.resources.song_audio_choose
import com.pandulapeter.campfire.presentation.ui.components.menu.ActionsMenuItem
import org.jetbrains.compose.resources.painterResource

/** The song menu's entry for picking its audio, offered once there is an audio folder. */
@Composable
internal fun chooseAudioAction(onClick: () -> Unit) = ActionsMenuItem(
    title = stringResource(Res.string.song_audio_choose),
    icon = painterResource(Res.drawable.ic_music_note),
    isAlwaysInMenu = true,
    key = CHOOSE_AUDIO_ACTION_KEY,
    onClick = onClick,
)

private const val CHOOSE_AUDIO_ACTION_KEY = "choose_audio"
