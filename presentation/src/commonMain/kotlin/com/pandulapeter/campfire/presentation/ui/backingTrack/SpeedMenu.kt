/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.backingTrack

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.backing_track_speed
import com.pandulapeter.campfire.presentation.resources.tab_editor_speed_value
import com.pandulapeter.campfire.presentation.ui.components.menu.OverflowMenu
import kotlin.math.roundToInt

/** How fast the track plays, which keeps its pitch: a button saying it, opening the speeds offered. */
@Composable
internal fun SpeedMenu(
    speed: Float,
    onSelected: (Float) -> Unit,
) {
    val description = stringResource(Res.string.backing_track_speed)
    OverflowMenu(
        button = { open ->
            TextButton(
                modifier = Modifier.focusProperties { canFocus = false }.semantics { contentDescription = description },
                contentPadding = PaddingValues(horizontal = 8.dp),
                onClick = open,
            ) {
                Text(speedLabel(speed))
            }
        },
    ) { select ->
        SPEEDS.forEach { option ->
            DropdownMenuItem(
                text = { Text(speedLabel(option)) },
                onClick = { select { onSelected(option) } },
            )
        }
    }
}

@Composable
private fun speedLabel(speed: Float) = stringResource(Res.string.tab_editor_speed_value, (speed * 100).roundToInt())

private val SPEEDS = listOf(1.25f, 1.1f, 1f, 0.9f, 0.8f, 0.75f, 0.7f, 0.6f, 0.5f)
