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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.tab_editor_track
import com.pandulapeter.campfire.presentation.ui.components.menu.ChoiceMenu

/** The track written in, picked out of the score's, and how it is listened to. */
@Composable
internal fun TabTrackBar(
    modifier: Modifier = Modifier,
    editing: ScoreEditing,
    controller: TabEditorController,
) = Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
) {
    ChoiceMenu(
        modifier = Modifier.weight(1f, fill = false),
        title = stringResource(Res.string.tab_editor_track),
        options = editing.score.tracks.map { it.name },
        selectedIndex = editing.track,
        onSelected = controller::selectTrack,
    )
    TabTrackToggles(index = editing.track, controller = controller)
}
