/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.progression

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.academy_arpeggios
import com.pandulapeter.campfire.presentation.resources.progression_create
import com.pandulapeter.campfire.presentation.resources.progression_credit
import com.pandulapeter.campfire.presentation.resources.progression_generate
import com.pandulapeter.campfire.presentation.resources.progression_random
import com.pandulapeter.campfire.presentation.resources.progression_style_pop
import com.pandulapeter.campfire.screenshots.openAcademy
import com.pandulapeter.campfire.screenshots.openProgression
import com.pandulapeter.campfire.screenshots.runAppTest
import com.pandulapeter.campfire.screenshots.tap
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
internal class PracticeScreensTest {

    @Test
    fun `the practice academy is a tool of its own and goes over to the arpeggios`() = runAppTest {
        openAcademy()
        tap(hasText(string(Res.string.academy_arpeggios)) and hasClickAction())
    }

    @Test
    fun `a random song drawn up in the progression tree opens in the editor`() = runAppTest {
        openProgression()
        onNodeWithText(string(Res.string.progression_credit)).assertExists()
        tap(hasText(string(Res.string.progression_random)) and hasClickAction())
        tap(hasText(string(Res.string.progression_style_pop)) and hasClickAction())
        tap(hasText(string(Res.string.progression_generate)) and hasClickAction())
        tap(hasText(string(Res.string.progression_create)) and hasClickAction())
        waitUntil { onAllNodes(hasText("{start_of_chorus", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        waitUntil { onAllNodes(hasText("{start_of_tab-guitar}", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }
}
