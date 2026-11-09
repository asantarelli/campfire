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

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.data.model.preferences.UserPreferences

/**
 * Scrolls the score's [listState] on its own while [isRunning], at [dpPerSecond], a frame at a time: what a song's auto scroll does to
 * its page (`AutoScrollEffect`), for the lines of a score. It lets go the moment anything else holds the list, a drag or the wheel, and
 * at the end of the score, calling [onFinished] either way so that the button that started it goes back to saying play. The pixels a
 * frame moves are counted whole and the rest carried to the next one, since a slow speed moves less than a pixel in a frame.
 */
@Composable
internal fun ScoreAutoScrollEffect(
    isRunning: Boolean,
    listState: LazyListState,
    dpPerSecond: Float,
    onFinished: () -> Unit,
) {
    val density = LocalDensity.current
    val pixelsPerSecond by rememberUpdatedState(with(density) { dpPerSecond.dp.toPx() })
    val currentOnFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(isRunning, listState) {
        if (!isRunning) return@LaunchedEffect
        var previousFrame = withFrameNanos { it }
        var carried = 0f
        while (true) {
            val frame = withFrameNanos { it }
            carried += pixelsPerSecond * (frame - previousFrame) / NANOS_PER_SECOND
            previousFrame = frame
            if (listState.isScrollInProgress) {
                currentOnFinished()
                return@LaunchedEffect
            }
            val whole = carried.toInt()
            if (whole == 0) continue
            carried -= whole
            if (listState.scrollBy(whole.toFloat()) < whole - HALF_A_PIXEL) {
                currentOnFinished()
                return@LaunchedEffect
            }
        }
    }
}

/**
 * How fast a score scrolls at [speed] (the one a song's auto scroll keeps, see `UserPreferences.autoScrollSpeed`), in dp a second: a
 * step moves it by a staff space a second at the size the score is set at, so that a score set larger goes by as fast in lines.
 */
internal fun scoreScrollDpPerSecond(speed: Int, space: Int): Float =
    speed.coerceIn(UserPreferences.MIN_AUTO_SCROLL_SPEED, UserPreferences.MAX_AUTO_SCROLL_SPEED) * space * SPACES_PER_SPEED_STEP

private const val SPACES_PER_SPEED_STEP = 0.35f
private const val NANOS_PER_SECOND = 1_000_000_000f
private const val HALF_A_PIXEL = 0.5f
