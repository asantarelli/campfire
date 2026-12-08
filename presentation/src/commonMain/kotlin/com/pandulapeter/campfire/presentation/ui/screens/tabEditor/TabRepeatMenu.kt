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

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_repeat_sign
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat_close
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat_close_remove
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat_open
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat_open_remove
import com.pandulapeter.campfire.presentation.ui.components.controls.PickerChip
import com.pandulapeter.campfire.presentation.ui.components.menu.OverflowMenu
import org.jetbrains.compose.resources.painterResource

/**
 * The repeat signs of the cursor's measure, behind a button of their own so that they are found without opening the measure's
 * menu: a chip that names them, or where there is no room for it ([isIcon]) the sign itself.
 */
@Composable
internal fun TabRepeatMenu(editing: ScoreEditing, controller: TabEditorController, isIcon: Boolean) {
    val header = editing.score.headers[editing.cursor.measure]
    val label = stringResource(Res.string.tab_editor_repeat)
    OverflowMenu(
        button = { open ->
            if (isIcon) {
                IconButton(onClick = open) { Icon(painter = painterResource(Res.drawable.ic_repeat_sign), contentDescription = label) }
            } else {
                PickerChip(text = label, onClickLabel = label, onClick = open)
            }
        },
    ) { select ->
        DropdownMenuItem(
            text = { Text(stringResource(if (header.isRepeatOpen) Res.string.tab_editor_repeat_open_remove else Res.string.tab_editor_repeat_open)) },
            onClick = { select { controller.edit { it.toggleRepeatOpen() } } },
        )
        REPEAT_CHOICES.forEach { times ->
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.tab_editor_repeat_close, times)) },
                enabled = header.repeatClose != times,
                onClick = { select { controller.edit { it.repeatClose(times) } } },
            )
        }
        if (header.repeatClose > -1) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.tab_editor_repeat_close_remove)) },
                onClick = { select { controller.edit { it.repeatClose(0) } } },
            )
        }
    }
}

/** The numbers of times a repeat is offered to be played. */
private val REPEAT_CHOICES = listOf(2, 3, 4)
