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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_more
import com.pandulapeter.campfire.presentation.resources.ic_pause
import com.pandulapeter.campfire.presentation.resources.ic_play
import com.pandulapeter.campfire.presentation.resources.practice_play
import com.pandulapeter.campfire.presentation.resources.practice_stop
import com.pandulapeter.campfire.presentation.resources.song_editor_menu_more
import com.pandulapeter.campfire.presentation.resources.tab_editor_click
import com.pandulapeter.campfire.presentation.resources.tab_editor_from_here
import com.pandulapeter.campfire.presentation.resources.tab_editor_loop
import com.pandulapeter.campfire.presentation.resources.tab_editor_speed
import com.pandulapeter.campfire.presentation.resources.tab_editor_speed_value
import com.pandulapeter.campfire.presentation.ui.components.controls.SelectableChip
import com.pandulapeter.campfire.presentation.ui.components.menu.ChoiceMenu
import com.pandulapeter.campfire.presentation.ui.components.menu.OverflowMenu
import org.jetbrains.compose.resources.painterResource

/**
 * What hears the score: play and pause, from the cursor, the measure over and over, the click, and how fast. A narrow window keeps
 * the two switches in a menu, so that the bar stays one line.
 */
@Composable
internal fun TabPlayBar(
    modifier: Modifier = Modifier,
    player: TabPlayer,
    controller: TabEditorController,
    isNarrow: Boolean,
) = FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalArrangement = Arrangement.spacedBy(4.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    FilledIconButton(onClick = player::toggle, enabled = player.canPlay) {
        Icon(
            painter = painterResource(if (player.isPlaying) Res.drawable.ic_pause else Res.drawable.ic_play),
            contentDescription = stringResource(if (player.isPlaying) Res.string.practice_stop else Res.string.practice_play),
        )
    }
    PlayChip(label = stringResource(Res.string.tab_editor_from_here), isSelected = false, isEnabled = player.canPlay, onClick = player::playFromCursor)
    if (!isNarrow) {
        PlayChip(label = stringResource(Res.string.tab_editor_loop), isSelected = controller.isMeasureLooped) {
            controller.isMeasureLooped = !controller.isMeasureLooped
        }
        PlayChip(label = stringResource(Res.string.tab_editor_click), isSelected = controller.isClickEnabled) {
            controller.isClickEnabled = !controller.isClickEnabled
        }
    }
    ChoiceMenu(
        title = stringResource(Res.string.tab_editor_speed),
        options = SPEEDS.map { stringResource(Res.string.tab_editor_speed_value, it) },
        selectedIndex = SPEEDS.indexOf(controller.speedPercent),
        onSelected = { controller.speedPercent = SPEEDS[it] },
    )
    if (isNarrow) {
        PlaySwitchesMenu(controller)
    }
}

@Composable
private fun PlaySwitchesMenu(controller: TabEditorController) = OverflowMenu(
    button = { open ->
        IconButton(onClick = open) {
            Icon(painter = painterResource(Res.drawable.ic_more), contentDescription = stringResource(Res.string.song_editor_menu_more))
        }
    },
) { select ->
    PlaySwitch(label = stringResource(Res.string.tab_editor_loop), isChecked = controller.isMeasureLooped) {
        select { controller.isMeasureLooped = !controller.isMeasureLooped }
    }
    PlaySwitch(label = stringResource(Res.string.tab_editor_click), isChecked = controller.isClickEnabled) {
        select { controller.isClickEnabled = !controller.isClickEnabled }
    }
}

@Composable
private fun PlaySwitch(label: String, isChecked: Boolean, onClick: () -> Unit) = DropdownMenuItem(
    modifier = Modifier.semantics { selected = isChecked },
    text = { Text(label) },
    trailingIcon = { Checkbox(checked = isChecked, onCheckedChange = null) },
    onClick = onClick,
)

@Composable
private fun PlayChip(label: String, isSelected: Boolean, isEnabled: Boolean = true, onClick: () -> Unit) = SelectableChip(
    isSelected = isSelected,
    isEnabled = isEnabled,
    role = Role.Button,
    onClick = onClick,
) { color -> Text(text = label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1) }

private val SPEEDS = listOf(40, 50, 60, 70, 80, 90, 100, 110, 125, 150)
