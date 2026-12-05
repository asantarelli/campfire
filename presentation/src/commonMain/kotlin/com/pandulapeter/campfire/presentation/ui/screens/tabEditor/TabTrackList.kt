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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.instrument_bass
import com.pandulapeter.campfire.presentation.resources.instrument_guitar
import com.pandulapeter.campfire.presentation.resources.tab_editor_add_track
import com.pandulapeter.campfire.presentation.resources.tab_editor_remove_track
import com.pandulapeter.campfire.presentation.resources.tab_editor_rename_track
import com.pandulapeter.campfire.presentation.resources.tab_editor_tracks
import com.pandulapeter.campfire.presentation.ui.components.controls.SelectableChip
import com.pandulapeter.campfire.presentation.ui.components.menu.OverflowMenu

/**
 * The tracks of the score, the written one marked, each with how it is listened to, and under them what adds one, renames the
 * written one and takes it out, which Undo brings back.
 */
@Composable
internal fun TabTrackList(
    modifier: Modifier = Modifier,
    editing: ScoreEditing,
    controller: TabEditorController,
    onRename: () -> Unit,
) = Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val tracks = editing.score.tracks
    Text(text = stringResource(Res.string.tab_editor_tracks), style = MaterialTheme.typography.titleSmall)
    tracks.forEachIndexed { index, track ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(modifier = Modifier.weight(1f)) {
                SelectableChip(isSelected = index == editing.track, role = Role.RadioButton, onClick = { controller.selectTrack(index) }) { color ->
                    Text(text = track.name, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            TabTrackToggles(index = index, controller = controller)
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        AddTrackMenu(canAdd = tracks.size < ScoreEditing.MAX_TRACKS, controller = controller)
        TextButton(onClick = onRename) { Text(stringResource(Res.string.tab_editor_rename_track)) }
        TextButton(onClick = controller::removeTrack, enabled = tracks.size > 1) { Text(stringResource(Res.string.tab_editor_remove_track)) }
    }
}

@Composable
private fun AddTrackMenu(canAdd: Boolean, controller: TabEditorController) {
    val kinds = listOf(
        stringResource(Res.string.instrument_guitar) to GUITAR_STRINGS,
        stringResource(Res.string.instrument_bass) to BASS_STRINGS,
    )
    OverflowMenu(button = { open -> OutlinedButton(onClick = open, enabled = canAdd) { Text(stringResource(Res.string.tab_editor_add_track)) } }) { select ->
        kinds.forEach { (name, strings) ->
            DropdownMenuItem(text = { Text(name) }, onClick = { select { controller.addTrack(name, strings) } })
        }
    }
}
