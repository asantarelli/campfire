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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_add
import com.pandulapeter.campfire.presentation.resources.ic_delete
import com.pandulapeter.campfire.presentation.resources.ic_next
import com.pandulapeter.campfire.presentation.resources.ic_previous
import com.pandulapeter.campfire.presentation.resources.tab_editor_add_measure
import com.pandulapeter.campfire.presentation.resources.tab_editor_chord
import com.pandulapeter.campfire.presentation.resources.tab_editor_dot
import com.pandulapeter.campfire.presentation.resources.tab_editor_duplicate_measure
import com.pandulapeter.campfire.presentation.resources.tab_editor_erase
import com.pandulapeter.campfire.presentation.resources.tab_editor_figure
import com.pandulapeter.campfire.presentation.resources.tab_editor_figure_eighth
import com.pandulapeter.campfire.presentation.resources.tab_editor_figure_half
import com.pandulapeter.campfire.presentation.resources.tab_editor_figure_quarter
import com.pandulapeter.campfire.presentation.resources.tab_editor_figure_sixteenth
import com.pandulapeter.campfire.presentation.resources.tab_editor_figure_thirty_second
import com.pandulapeter.campfire.presentation.resources.tab_editor_figure_whole
import com.pandulapeter.campfire.presentation.resources.tab_editor_insert
import com.pandulapeter.campfire.presentation.resources.tab_editor_measure
import com.pandulapeter.campfire.presentation.resources.tab_editor_next
import com.pandulapeter.campfire.presentation.resources.tab_editor_previous
import com.pandulapeter.campfire.presentation.resources.tab_editor_remove_measure
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat_close
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat_close_remove
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat_open
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat_open_remove
import com.pandulapeter.campfire.presentation.resources.tab_editor_rest
import com.pandulapeter.campfire.presentation.ui.components.controls.PickerChip
import com.pandulapeter.campfire.presentation.ui.components.controls.SelectableChip
import com.pandulapeter.campfire.presentation.ui.components.menu.ChoiceMenu
import com.pandulapeter.campfire.presentation.ui.components.menu.OverflowMenu
import org.jetbrains.compose.resources.painterResource

/** What is written with: the way along the score, the figure of the beat and what else it holds, and its measure. */
@Composable
internal fun TabEditorTools(
    modifier: Modifier = Modifier,
    editing: ScoreEditing,
    controller: TabEditorController,
    isNarrow: Boolean,
    onChord: () -> Unit,
) = FlowRow(
    modifier = modifier.fillMaxWidth(),
    // Closer together on a narrow page, where the second row would otherwise break into a third.
    horizontalArrangement = Arrangement.spacedBy(if (isNarrow) 4.dp else 8.dp, Alignment.CenterHorizontally),
    verticalArrangement = Arrangement.spacedBy(4.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    IconButton(onClick = { controller.edit { it.left() } }) {
        Icon(painter = painterResource(Res.drawable.ic_previous), contentDescription = stringResource(Res.string.tab_editor_previous))
    }
    IconButton(onClick = { controller.edit { it.right() } }) {
        Icon(painter = painterResource(Res.drawable.ic_next), contentDescription = stringResource(Res.string.tab_editor_next))
    }
    val duration = editing.beat.duration
    ChoiceMenu(
        title = stringResource(Res.string.tab_editor_figure),
        options = TabEditorController.FIGURE_VALUES.map { figureName(it) },
        selectedIndex = TabEditorController.FIGURE_VALUES.indexOf(duration.value),
        onSelected = { controller.figure(TabEditorController.FIGURE_VALUES[it]) },
    )
    ToolChip(label = stringResource(Res.string.tab_editor_dot), isSelected = duration.isDotted) {
        controller.figure(duration.value, isDotted = !duration.isDotted)
    }
    ToolChip(label = stringResource(Res.string.tab_editor_rest), isSelected = editing.beat.status == BeatStatus.REST) {
        controller.edit { it.rest() }
    }
    IconButton(onClick = { controller.edit { it.insert() } }) {
        Icon(painter = painterResource(Res.drawable.ic_add), contentDescription = stringResource(Res.string.tab_editor_insert))
    }
    ToolChip(label = editing.beat.chord ?: stringResource(Res.string.tab_editor_chord), isSelected = editing.beat.chord != null, onClick = onChord)
    IconButton(onClick = { controller.edit { it.erase() } }, enabled = editing.beat.notes.any { it.string == editing.cursor.string }) {
        Icon(painter = painterResource(Res.drawable.ic_delete), contentDescription = stringResource(Res.string.tab_editor_erase))
    }
    MeasureMenu(editing, controller, isNarrow)
}

@Composable
private fun MeasureMenu(editing: ScoreEditing, controller: TabEditorController, isNarrow: Boolean) {
    val number = editing.cursor.measure + 1
    val count = editing.score.headers.size
    val label = stringResource(Res.string.tab_editor_measure, number, count)
    OverflowMenu(button = { open -> PickerChip(text = if (isNarrow) "$number/$count" else label, onClickLabel = label, onClick = open) }) { select ->
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.tab_editor_add_measure)) },
            onClick = { select { controller.edit { it.addMeasure() } } },
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.tab_editor_duplicate_measure)) },
            onClick = { select { controller.edit { it.duplicateMeasure() } } },
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.tab_editor_remove_measure)) },
            onClick = { select { controller.edit { it.removeMeasure() } } },
        )
        HorizontalDivider()
        val header = editing.score.headers[editing.cursor.measure]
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

@Composable
private fun ToolChip(label: String, isSelected: Boolean, onClick: () -> Unit) = SelectableChip(
    isSelected = isSelected,
    role = Role.Button,
    onClick = onClick,
) { color -> Text(text = label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1) }

@Composable
private fun figureName(value: Int) = stringResource(
    when (value) {
        1 -> Res.string.tab_editor_figure_whole
        2 -> Res.string.tab_editor_figure_half
        4 -> Res.string.tab_editor_figure_quarter
        8 -> Res.string.tab_editor_figure_eighth
        16 -> Res.string.tab_editor_figure_sixteenth
        else -> Res.string.tab_editor_figure_thirty_second
    },
)
