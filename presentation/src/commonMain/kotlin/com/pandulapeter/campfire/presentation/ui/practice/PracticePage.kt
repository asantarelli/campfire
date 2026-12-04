/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.practice

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.presentation.ui.chrome.TOOL_GROUP_GAP
import com.pandulapeter.campfire.presentation.ui.chrome.TOOL_PAGE_PADDING
import com.pandulapeter.campfire.presentation.ui.components.bounceVerticalScroll
import com.pandulapeter.campfire.presentation.ui.components.fadingTopEdge
import com.pandulapeter.campfire.presentation.ui.components.only

/**
 * The page of a practice screen, over the whole of it: [main] and [side] next to each other, each scrolling on its own, where
 * the window has room for both, and otherwise one under the other in a single scroll.
 *
 * @param scrollState The scroll of the page, or of [main] while the two stand side by side.
 */
@Composable
internal fun PracticePage(
    modifier: Modifier = Modifier,
    scrollState: ScrollState,
    contentPadding: PaddingValues,
    main: @Composable ColumnScope.() -> Unit,
    side: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val isWide = maxWidth >= WIDE_PAGE_WIDTH
    val background = MaterialTheme.colorScheme.background
    // Moved rather than composed anew as the window crosses the width, so that what plays goes on playing.
    val currentMain = rememberUpdatedState(main)
    val currentSide = rememberUpdatedState(side)
    val mainContent = remember { movableContentOf { scope: ColumnScope -> currentMain.value(scope) } }
    val sideContent = remember { movableContentOf { scope: ColumnScope -> currentSide.value(scope) } }
    val padding = contentPadding.only(
        start = true,
        end = true,
        bottom = true,
        extraStart = TOOL_PAGE_PADDING,
        extraEnd = TOOL_PAGE_PADDING,
        extraBottom = TOOL_PAGE_PADDING,
    )
    if (isWide) {
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(TOOL_GROUP_GAP)) {
            PracticeColumn(
                modifier = Modifier.weight(MAIN_WEIGHT).fillMaxHeight().fadingTopEdge(scrollState, background).bounceVerticalScroll(scrollState),
                contentPadding = contentPadding.only(start = true, bottom = true, extraStart = TOOL_PAGE_PADDING, extraBottom = TOOL_PAGE_PADDING),
                content = { mainContent(this) },
            )
            val sideScrollState = rememberScrollState()
            PracticeColumn(
                modifier = Modifier.weight(1f).fillMaxHeight().fadingTopEdge(sideScrollState, background).bounceVerticalScroll(sideScrollState),
                // Down from the top as far as the instrument of the column beside it stands.
                contentPadding = contentPadding.only(end = true, bottom = true, extraTop = TOOL_PAGE_PADDING, extraEnd = TOOL_PAGE_PADDING, extraBottom = TOOL_PAGE_PADDING),
                content = { sideContent(this) },
            )
        }
    } else {
        PracticeColumn(
            modifier = Modifier.fillMaxSize().fadingTopEdge(scrollState, background).bounceVerticalScroll(scrollState),
            contentPadding = padding,
            content = {
                mainContent(this)
                sideContent(this)
            },
        )
    }
}

@Composable
private fun PracticeColumn(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier = modifier.fillMaxWidth().padding(contentPadding),
    verticalArrangement = Arrangement.spacedBy(TOOL_GROUP_GAP),
    content = content,
)

private val WIDE_PAGE_WIDTH = 840.dp
private const val MAIN_WEIGHT = 1.6f
