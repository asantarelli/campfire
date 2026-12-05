/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.tabEditor

import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_mute
import com.pandulapeter.campfire.presentation.resources.ic_solo
import com.pandulapeter.campfire.presentation.resources.tab_editor_mute
import com.pandulapeter.campfire.presentation.resources.tab_editor_solo
import org.jetbrains.compose.resources.painterResource

/** The two switches of how the track at [index] is listened to: silenced, and heard alone. */
@Composable
internal fun TabTrackToggles(
    index: Int,
    controller: TabEditorController,
) {
    FilledTonalIconToggleButton(checked = index in controller.mutedTracks, onCheckedChange = { controller.toggleMute(index) }) {
        Icon(painter = painterResource(Res.drawable.ic_mute), contentDescription = stringResource(Res.string.tab_editor_mute))
    }
    FilledTonalIconToggleButton(checked = index in controller.soloTracks, onCheckedChange = { controller.toggleSolo(index) }) {
        Icon(painter = painterResource(Res.drawable.ic_solo), contentDescription = stringResource(Res.string.tab_editor_solo))
    }
}
