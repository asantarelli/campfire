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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.score_note_names
import com.pandulapeter.campfire.presentation.resources.score_rhythm
import com.pandulapeter.campfire.presentation.resources.score_staff
import com.pandulapeter.campfire.presentation.resources.score_tablature
import com.pandulapeter.campfire.presentation.resources.score_track
import com.pandulapeter.campfire.presentation.resources.score_track_unnamed
import com.pandulapeter.campfire.presentation.ui.components.controls.SelectableChip
import com.pandulapeter.campfire.presentation.ui.components.menu.ChoiceMenu

/**
 * The track of a score, what is shown of it, and how big it is set. A narrow sheet keeps the last two in a menu
 * ([ScoreViewMenu]): laid out on the sheet they would take half of a phone from the score.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScoreControls(
    score: Score,
    track: Int,
    showNotation: Boolean,
    showTab: Boolean,
    showRhythm: Boolean,
    showNoteNames: Boolean,
    space: Int,
    onTrackSelected: (Int) -> Unit,
    onNotationToggled: () -> Unit,
    onTabToggled: () -> Unit,
    onRhythmToggled: () -> Unit,
    onNoteNamesToggled: () -> Unit,
    onSpaceChanged: (Int) -> Unit,
) {
    val toggles = listOf(
        ScoreToggle(label = stringResource(Res.string.score_staff), isOn = showNotation, onToggled = onNotationToggled),
        ScoreToggle(label = stringResource(Res.string.score_tablature), isOn = showTab, onToggled = onTabToggled),
        ScoreToggle(label = stringResource(Res.string.score_rhythm), isOn = showRhythm && showTab, isEnabled = showTab, onToggled = onRhythmToggled),
        ScoreToggle(
            label = stringResource(Res.string.score_note_names),
            isOn = showNoteNames && showNotation,
            isEnabled = showNotation,
            onToggled = onNoteNamesToggled,
        ),
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(CHIP_GAP),
        verticalArrangement = Arrangement.spacedBy(CHIP_GAP),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (score.tracks.size > 1) {
            ChoiceMenu(
                title = stringResource(Res.string.score_track),
                options = score.tracks.mapIndexed { index, item -> item.name.trim().ifEmpty { stringResource(Res.string.score_track_unnamed, index + 1) } },
                selectedIndex = track,
                onSelected = onTrackSelected,
            )
        }
        if (LocalWindowInfo.current.containerDpSize.width < SCORE_WIDE_WIDTH) {
            ScoreViewMenu(toggles = toggles, space = space, onSpaceChanged = onSpaceChanged)
        } else {
            toggles.forEach { toggle ->
                ScoreChip(label = toggle.label, isSelected = toggle.isOn, isEnabled = toggle.isEnabled, role = Role.Checkbox, onClick = toggle.onToggled)
            }
            ScoreSizeSlider(space = space, onSpaceChanged = onSpaceChanged)
        }
    }
}

@Composable
private fun ScoreChip(
    label: String,
    isSelected: Boolean,
    role: Role,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) = SelectableChip(isSelected = isSelected, isEnabled = isEnabled, role = role, onClick = onClick) { contentColor ->
    Text(text = label, style = MaterialTheme.typography.labelLarge, color = contentColor)
}

private val CHIP_GAP = 8.dp
private val SCORE_WIDE_WIDTH = 600.dp
