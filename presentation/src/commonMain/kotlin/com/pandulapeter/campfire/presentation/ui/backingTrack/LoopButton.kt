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
import androidx.compose.material3.FilledTonalButton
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
import com.pandulapeter.campfire.presentation.resources.backing_track_loop_end
import com.pandulapeter.campfire.presentation.resources.backing_track_loop_label
import com.pandulapeter.campfire.presentation.resources.backing_track_loop_label_waiting
import com.pandulapeter.campfire.presentation.resources.backing_track_loop_off
import com.pandulapeter.campfire.presentation.resources.backing_track_loop_start

/**
 * The one button of the repeated stretch: it marks the start, then the end, then forgets them. It is filled while a stretch
 * is being repeated, and reads "A…" while the end is still to be marked.
 */
@Composable
internal fun LoopButton(
    loop: TrackLoop,
    isEnabled: Boolean,
    onClick: () -> Unit,
) {
    val description = stringResource(
        when {
            loop.startMillis == null -> Res.string.backing_track_loop_start
            loop.isComplete -> Res.string.backing_track_loop_off
            else -> Res.string.backing_track_loop_end
        },
    )
    val label = stringResource(
        if (loop.startMillis != null && !loop.isComplete) Res.string.backing_track_loop_label_waiting else Res.string.backing_track_loop_label,
    )
    val modifier = Modifier.focusProperties { canFocus = false }.semantics { contentDescription = description }
    if (loop.isComplete) {
        FilledTonalButton(modifier = modifier, enabled = isEnabled, contentPadding = PaddingValues(horizontal = 8.dp), onClick = onClick) {
            Text(label)
        }
    } else {
        TextButton(modifier = modifier, enabled = isEnabled, contentPadding = PaddingValues(horizontal = 8.dp), onClick = onClick) {
            Text(label)
        }
    }
}
