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
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.guitarpro.playback.DrumRhythm
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_pause
import com.pandulapeter.campfire.presentation.resources.ic_play
import com.pandulapeter.campfire.presentation.resources.practice_play
import com.pandulapeter.campfire.presentation.resources.practice_stop
import com.pandulapeter.campfire.presentation.resources.tab_editor_click
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_ballad
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_bossa
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_cumbia
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_funk
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_off
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_pop
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_reggae
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_rock
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_shuffle
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_six_eight
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_waltz
import com.pandulapeter.campfire.presentation.resources.tab_editor_from_here
import com.pandulapeter.campfire.presentation.resources.tab_editor_loop
import com.pandulapeter.campfire.presentation.resources.tab_editor_speed
import com.pandulapeter.campfire.presentation.resources.tab_editor_speed_value
import com.pandulapeter.campfire.presentation.ui.components.controls.SelectableChip
import com.pandulapeter.campfire.presentation.ui.components.menu.ChoiceMenu
import org.jetbrains.compose.resources.painterResource

/**
 * What hears the score: play and pause, from the cursor, the measure over and over, the click, the drum machine, and how fast.
 * Every one is in sight, on as many lines as the window takes.
 */
@Composable
internal fun TabPlayBar(
    modifier: Modifier = Modifier,
    player: TabPlayer,
    controller: TabEditorController,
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
    PlayChip(label = stringResource(Res.string.tab_editor_loop), isSelected = controller.isMeasureLooped) {
        controller.isMeasureLooped = !controller.isMeasureLooped
    }
    PlayChip(label = stringResource(Res.string.tab_editor_click), isSelected = controller.isClickEnabled) {
        controller.isClickEnabled = !controller.isClickEnabled
    }
    DrumMenu(controller)
    ChoiceMenu(
        title = stringResource(Res.string.tab_editor_speed),
        options = SPEEDS.map { stringResource(Res.string.tab_editor_speed_value, it) },
        selectedIndex = SPEEDS.indexOf(controller.speedPercent),
        onSelected = { controller.speedPercent = SPEEDS[it] },
    )
}

@Composable
private fun DrumMenu(controller: TabEditorController) {
    val rhythms = listOf<DrumRhythm?>(null) + DrumRhythm.entries
    val names = rhythms.map { stringResource(it?.nameResource ?: Res.string.tab_editor_drums_off) }
    val selectedIndex = rhythms.indexOf(controller.rhythm)
    ChoiceMenu(
        title = stringResource(Res.string.tab_editor_drums),
        options = names,
        selectedIndex = selectedIndex,
        buttonText = if (controller.rhythm == null) stringResource(Res.string.tab_editor_drums) else names[selectedIndex],
        onSelected = { controller.rhythm = rhythms[it] },
    )
}

private val DrumRhythm.nameResource
    get() = when (this) {
        DrumRhythm.ROCK -> Res.string.tab_editor_drums_rock
        DrumRhythm.BALLAD -> Res.string.tab_editor_drums_ballad
        DrumRhythm.POP -> Res.string.tab_editor_drums_pop
        DrumRhythm.SHUFFLE -> Res.string.tab_editor_drums_shuffle
        DrumRhythm.FUNK -> Res.string.tab_editor_drums_funk
        DrumRhythm.REGGAE -> Res.string.tab_editor_drums_reggae
        DrumRhythm.BOSSA -> Res.string.tab_editor_drums_bossa
        DrumRhythm.CUMBIA -> Res.string.tab_editor_drums_cumbia
        DrumRhythm.WALTZ -> Res.string.tab_editor_drums_waltz
        DrumRhythm.SIX_EIGHT -> Res.string.tab_editor_drums_six_eight
    }

@Composable
private fun PlayChip(label: String, isSelected: Boolean, isEnabled: Boolean = true, onClick: () -> Unit) = SelectableChip(
    isSelected = isSelected,
    isEnabled = isEnabled,
    role = Role.Button,
    onClick = onClick,
) { color -> Text(text = label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1) }

private val SPEEDS = listOf(40, 50, 60, 70, 80, 90, 100, 110, 125, 150)
