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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.pandulapeter.campfire.guitarpro.editing.NoteTechnique
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.guitarpro.editing.canApply
import com.pandulapeter.campfire.guitarpro.editing.has
import com.pandulapeter.campfire.guitarpro.editing.note
import com.pandulapeter.campfire.guitarpro.editing.toggle
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_check
import com.pandulapeter.campfire.presentation.resources.tab_editor_chord
import com.pandulapeter.campfire.presentation.resources.tab_editor_erase
import com.pandulapeter.campfire.presentation.resources.tab_editor_lyrics
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique_accent
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique_dead
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique_ghost
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique_hammer
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique_let_ring
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique_palm_mute
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique_slide
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique_tie
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique_vibrato
import com.pandulapeter.campfire.presentation.ui.components.controls.PickerChip
import com.pandulapeter.campfire.presentation.ui.components.menu.OverflowMenu
import org.jetbrains.compose.resources.painterResource

/**
 * How the note under the cursor is played, each technique ticked where it has it and off where it cannot be given. Where there
 * is no room for buttons of their own, erasing the note and the chord ([onChord]) and the words ([onWords]) of the beat come
 * first in it.
 */
@Composable
internal fun TabTechniqueMenu(editing: ScoreEditing, controller: TabEditorController, onChord: (() -> Unit)?, onWords: (() -> Unit)?) {
    val label = stringResource(Res.string.tab_editor_technique)
    OverflowMenu(button = { open -> PickerChip(text = label, onClickLabel = label, onClick = open) }) { select ->
        if (onChord != null && onWords != null) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.tab_editor_erase)) },
                enabled = editing.note != null,
                onClick = { select { controller.edit { it.erase() } } },
            )
            DropdownMenuItem(
                text = { Text(editing.beat.chord?.let { "${stringResource(Res.string.tab_editor_chord)}: $it" } ?: stringResource(Res.string.tab_editor_chord)) },
                onClick = { select { onChord() } },
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.tab_editor_lyrics)) },
                onClick = { select { onWords() } },
            )
            HorizontalDivider()
        }
        NoteTechnique.entries.forEach { technique ->
            val isOn = editing.has(technique)
            DropdownMenuItem(
                modifier = Modifier.semantics { selected = isOn },
                text = { Text(techniqueName(technique)) },
                trailingIcon = if (isOn) {
                    { Icon(painter = painterResource(Res.drawable.ic_check), contentDescription = null) }
                } else {
                    null
                },
                enabled = editing.canApply(technique),
                onClick = { select { controller.edit { it.toggle(technique) } } },
            )
        }
    }
}

@Composable
private fun techniqueName(technique: NoteTechnique) = stringResource(
    when (technique) {
        NoteTechnique.TIE -> Res.string.tab_editor_technique_tie
        NoteTechnique.HAMMER -> Res.string.tab_editor_technique_hammer
        NoteTechnique.SLIDE -> Res.string.tab_editor_technique_slide
        NoteTechnique.VIBRATO -> Res.string.tab_editor_technique_vibrato
        NoteTechnique.PALM_MUTE -> Res.string.tab_editor_technique_palm_mute
        NoteTechnique.LET_RING -> Res.string.tab_editor_technique_let_ring
        NoteTechnique.DEAD -> Res.string.tab_editor_technique_dead
        NoteTechnique.GHOST -> Res.string.tab_editor_technique_ghost
        NoteTechnique.ACCENT -> Res.string.tab_editor_technique_accent
    },
)
