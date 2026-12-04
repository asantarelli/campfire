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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.score_size
import kotlin.math.roundToInt

/** How big the score is set, with its name before it, kept together on whatever line they land on. */
@Composable
internal fun ScoreSizeSlider(
    modifier: Modifier = Modifier,
    space: Int,
    onSpaceChanged: (Int) -> Unit,
) = Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val sizeDescription = stringResource(Res.string.score_size)
    Text(text = sizeDescription, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(
        modifier = Modifier.width(SIZE_SLIDER_WIDTH).semantics { contentDescription = sizeDescription },
        value = space.toFloat(),
        onValueChange = { value -> value.roundToInt().let { if (it != space) onSpaceChanged(it) } },
        valueRange = ScoreSizes.MIN.toFloat()..ScoreSizes.MAX.toFloat(),
        steps = ScoreSizes.MAX - ScoreSizes.MIN - 1,
    )
}

private val SIZE_SLIDER_WIDTH = 160.dp
