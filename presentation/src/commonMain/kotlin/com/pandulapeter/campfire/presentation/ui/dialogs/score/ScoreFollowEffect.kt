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

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.pandulapeter.campfire.guitarpro.layout.ScoreLayout
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Brings the line the playing score has reached to the top of the page, each time it moves on to another. It reads the player's
 * position outside the composition, so that a cursor moving every frame recomposes nothing.
 */
@Composable
internal fun ScoreFollowEffect(
    layout: ScoreLayout,
    player: ScorePlayer?,
    listState: LazyListState,
) {
    if (player == null) return
    LaunchedEffect(layout, player) {
        snapshotFlow {
            val measure = player.takeIf { it.isPlaying }?.cursor?.measure
            measure?.let { index -> layout.systems.indexOfFirst { system -> system.spans.any { it.index == index } } }
        }.distinctUntilChanged().collectLatest { system ->
            if (system != null && system >= 0) listState.animateScrollToItem(system)
        }
    }
}
