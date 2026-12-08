/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.components.menu

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.presentation.ui.components.RadioListItem
import com.pandulapeter.campfire.presentation.ui.components.controls.PickerChip
import com.pandulapeter.campfire.presentation.ui.components.list.LIST_ITEM_KEYLINE
import com.pandulapeter.campfire.presentation.ui.settingsPage.SettingsSectionTitle

/**
 * One choice out of a group too long for a line: a [PickerChip] naming what is chosen, which opens a menu of radio rows
 * headed by [title]. A line of chips scrolling sideways hides the choices past the edge, which a mouse has no easy way
 * to reach, and the same chips wrapped can take most of a phone.
 *
 * @param title What the menu decides, also what a screen reader says a tap on the chip does.
 * @param options The label of every choice, in the order they are offered.
 * @param markedIndex A choice holding something that waits for an answer, marked with a dot on its row and on the chip.
 * @param buttonText What the chip says, where the label of the choice alone would not tell what it is a choice of.
 */
@Composable
internal fun ChoiceMenu(
    modifier: Modifier = Modifier,
    title: String,
    options: List<String>,
    selectedIndex: Int,
    markedIndex: Int? = null,
    buttonText: String? = null,
    onSelected: (Int) -> Unit,
) = OverflowMenu(
    modifier = modifier,
    button = { open ->
        BadgedBox(badge = { if (markedIndex != null) Badge() }) {
            PickerChip(
                text = buttonText ?: options.getOrElse(selectedIndex) { "" },
                onClickLabel = title,
                onClick = open,
            )
        }
    },
) { select ->
    SettingsSectionTitle(
        modifier = Modifier.width(CHOICE_MENU_WIDTH),
        text = title,
        contentPadding = PaddingValues(start = LIST_ITEM_KEYLINE, end = LIST_ITEM_KEYLINE, top = 8.dp, bottom = 4.dp),
    )
    options.forEachIndexed { index, option ->
        RadioListItem(
            modifier = Modifier.width(CHOICE_MENU_WIDTH),
            title = option,
            isSelected = index == selectedIndex,
            isMarked = index == markedIndex,
            onSelected = { select { onSelected(index) } },
        )
    }
}

/** The widest a dropdown menu gets, which the longest names of the scale families need. */
private val CHOICE_MENU_WIDTH = 280.dp
