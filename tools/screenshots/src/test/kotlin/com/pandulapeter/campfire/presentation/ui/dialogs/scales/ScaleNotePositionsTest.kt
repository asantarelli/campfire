/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.dialogs.scales

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTouchInput
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.scale_major
import com.pandulapeter.campfire.presentation.resources.scales_diagram
import com.pandulapeter.campfire.presentation.resources.scales_note_hint
import com.pandulapeter.campfire.presentation.resources.scales_note_positions
import com.pandulapeter.campfire.presentation.resources.scales_sheet_title
import com.pandulapeter.campfire.screenshots.openScales
import com.pandulapeter.campfire.screenshots.runAppTest
import com.pandulapeter.campfire.screenshots.tap
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
internal class ScaleNotePositionsTest {

    @Test
    fun `a note pressed on a scale's neck is shown in every place it has there, until it is pressed again`() = runAppTest {
        openScales()
        val title = string(Res.string.scales_sheet_title, "C", string(Res.string.scale_major))
        val diagram = hasContentDescription(string(Res.string.scales_diagram, title, ""), substring = true)
        tap(diagram)
        onNode(hasText(string(Res.string.scales_note_hint))).assertIsDisplayed()
        // The open first string of a guitar, an E: the sheet's diagram is the one drawn over the screen's.
        fun pressOpenString() {
            onAllNodes(diagram).run { this[fetchSemanticsNodes().lastIndex] }.performTouchInput {
                val fretGap = width / 12.62f
                click(Offset(x = fretGap * 0.31f, y = (height - fretGap * 0.62f) / 12f))
            }
            waitForIdle()
        }
        pressOpenString()
        // Six strings, twelve frets and the open note of each: an E is in eight places.
        onNode(hasText(string(Res.string.scales_note_positions, "E", 8))).assertIsDisplayed()
        pressOpenString()
        onNode(hasText(string(Res.string.scales_note_hint))).assertIsDisplayed()
    }
}
