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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.presentation.localization.textResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.backing_track_missing
import com.pandulapeter.campfire.presentation.ui.platform.rememberBackingTrackPlayer

/**
 * The bar under the pages of a song that has audio in the audio folder, or that names a file the folder does not have. It
 * leaves with the screen, and what it plays with it.
 *
 * [isAboveOtherBar] is whether the bar that pages a setlist is under it, which then takes the bottom inset.
 */
@Composable
internal fun BackingTrackBar(
    modifier: Modifier = Modifier,
    match: BackingTrackMatch?,
    contentPadding: PaddingValues,
    isAboveOtherBar: Boolean,
) {
    val player = rememberBackingTrackPlayer() ?: return
    // Kept while the bar slides out, which would otherwise be empty for the length of it.
    var shownMatch by remember { mutableStateOf(match) }
    if (match != null) shownMatch = match
    AnimatedVisibility(
        modifier = modifier,
        visible = match != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            val layoutDirection = LocalLayoutDirection.current
            AnimatedContent(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = contentPadding.calculateStartPadding(layoutDirection) + 4.dp,
                        end = contentPadding.calculateEndPadding(layoutDirection) + 4.dp,
                        bottom = if (isAboveOtherBar) 0.dp else contentPadding.calculateBottomPadding(),
                    )
                    .height(BAR_HEIGHT),
                targetState = shownMatch,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
            ) { shown ->
                when (shown) {
                    is BackingTrackMatch.Found -> TrackControls(player = player, file = shown.file)

                    is BackingTrackMatch.Missing -> Box(contentAlignment = Alignment.Center) {
                        Text(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            text = textResource(Res.string.backing_track_missing, shown.declared),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    null -> Unit
                }
            }
        }
    }
}

private val BAR_HEIGHT = 56.dp
