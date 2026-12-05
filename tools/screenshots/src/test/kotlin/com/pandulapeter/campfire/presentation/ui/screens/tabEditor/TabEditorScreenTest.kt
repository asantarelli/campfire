/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.tabEditor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.instrument_bass
import com.pandulapeter.campfire.presentation.resources.instrument_guitar
import com.pandulapeter.campfire.presentation.resources.progression_generate
import com.pandulapeter.campfire.presentation.resources.progression_random
import com.pandulapeter.campfire.presentation.resources.progression_style_pop
import com.pandulapeter.campfire.presentation.resources.progression_to_tab
import com.pandulapeter.campfire.presentation.resources.progression_to_tab_bass
import com.pandulapeter.campfire.presentation.resources.save
import com.pandulapeter.campfire.presentation.resources.tab_editor_saved
import com.pandulapeter.campfire.screenshots.TestWindow
import com.pandulapeter.campfire.screenshots.openProgression
import com.pandulapeter.campfire.screenshots.openTabEditor
import com.pandulapeter.campfire.screenshots.runAppTest
import com.pandulapeter.campfire.screenshots.tap
import java.io.File
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
internal class TabEditorScreenTest {

    @Test
    fun `a note put on the neck is saved as a song of the library once it is named`() = runAppTest {
        openTabEditor()
        onNode(hasTestTag("tabSheet")).assertIsDisplayed()
        onNode(hasTestTag("tabNeck")).performScrollTo().performTouchInput { click(Offset(x = 100f, y = 30f)) }
        waitForIdle()
        tap(hasContentDescription(string(Res.string.save)) and hasClickAction())
        onAllNodes(hasSetTextAction())[0].performTextInput(TITLE)
        waitForIdle()
        tap(hasText(string(Res.string.save)) and hasClickAction())
        waitForLibrary { savedScores().any { TITLE in it.readText() } }
        waitUntil { onAllNodes(hasText(string(Res.string.tab_editor_saved))).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `a song of the progression tree is brought into the editor with a bass track and saved`() = runAppTest {
        openProgression()
        tap(hasText(string(Res.string.progression_random)) and hasClickAction())
        tap(hasText(string(Res.string.progression_style_pop)) and hasClickAction())
        tap(hasText(string(Res.string.progression_generate)) and hasClickAction())
        tap(hasText(string(Res.string.progression_to_tab)) and hasClickAction())
        tap(hasText(string(Res.string.progression_to_tab_bass)) and hasClickAction())
        onNode(hasTestTag("tabSheet")).assertIsDisplayed()
        tap(hasText(string(Res.string.instrument_guitar)) and hasClickAction())
        tap(hasText(string(Res.string.instrument_bass)) and hasClickAction())
        tap(hasContentDescription(string(Res.string.save)) and hasClickAction())
        onAllNodes(hasSetTextAction())[0].performTextInput(TITLE)
        waitForIdle()
        tap(hasText(string(Res.string.save)) and hasClickAction())
        waitForLibrary { savedScores().any { TITLE in it.readText() } }
    }

    @Test
    fun `the neck and the play bar are on a phone held on its side`() = runAppTest(window = TestWindow.PHONE_ON_ITS_SIDE) {
        openTabEditor()
        onNode(hasTestTag("tabSheet")).assertIsDisplayed()
        onNode(hasTestTag("tabNeck")).performScrollTo().assertIsDisplayed()
    }

    private fun com.pandulapeter.campfire.screenshots.AppTestScope.savedScores(): List<File> =
        songsFolder.listFiles().orEmpty().filter { "{meta: score-editor" in it.readText() }

    private companion object {
        const val TITLE = "My first riff"
    }
}
