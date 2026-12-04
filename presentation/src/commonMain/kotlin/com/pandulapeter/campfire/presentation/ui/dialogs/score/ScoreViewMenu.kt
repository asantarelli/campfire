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

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.score_view
import com.pandulapeter.campfire.presentation.ui.components.controls.PickerChip
import com.pandulapeter.campfire.presentation.ui.components.list.LIST_ITEM_KEYLINE
import com.pandulapeter.campfire.presentation.ui.components.menu.OverflowMenu

/** What is shown of a score and how big, behind one chip. The menu stays open while they are switched, over the page they change. */
@Composable
internal fun ScoreViewMenu(
    modifier: Modifier = Modifier,
    toggles: List<ScoreToggle>,
    space: Int,
    onSpaceChanged: (Int) -> Unit,
) = OverflowMenu(
    modifier = modifier,
    button = { open ->
        val title = stringResource(Res.string.score_view)
        PickerChip(text = title, onClickLabel = title, onClick = open)
    },
) { _ ->
    toggles.forEach { toggle -> ScoreToggleItem(toggle) }
    ScoreSizeSlider(
        modifier = Modifier.padding(horizontal = LIST_ITEM_KEYLINE),
        space = space,
        onSpaceChanged = onSpaceChanged,
    )
}

@Composable
private fun ScoreToggleItem(toggle: ScoreToggle) = ListItem(
    modifier = Modifier
        .width(VIEW_MENU_WIDTH)
        .toggleable(value = toggle.isOn, enabled = toggle.isEnabled, role = Role.Checkbox, onValueChange = { toggle.onToggled() })
        .alpha(if (toggle.isEnabled) 1f else 0.5f),
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    headlineContent = { Text(toggle.label) },
    leadingContent = { Checkbox(checked = toggle.isOn, enabled = toggle.isEnabled, onCheckedChange = null) },
)

private val VIEW_MENU_WIDTH = 280.dp
