/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.songDetails

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.score_scroll_start
import com.pandulapeter.campfire.presentation.resources.setlists
import com.pandulapeter.campfire.presentation.resources.song_details_next_song
import com.pandulapeter.campfire.presentation.resources.tab_editor_edit
import com.pandulapeter.campfire.screenshots.AppTestScope
import com.pandulapeter.campfire.screenshots.RISING_SUN_TITLE
import com.pandulapeter.campfire.screenshots.runAppTest
import com.pandulapeter.campfire.screenshots.tap
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
internal class ScoreInSetlistTest {

    @Test
    fun `a score is a page of its setlist, between the songs around it`() = runAppTest(songs = SONGS, setlists = listOf(SETLIST)) {
        tap(hasText(string(Res.string.setlists)) and hasClickAction())
        tap(hasText(RISING_SUN_TITLE, substring = true) and hasClickAction())
        tap(hasContentDescription(string(Res.string.song_details_next_song)))
        // The text of the page beside the one being read arrives from another thread.
        waitUntil { onAllNodes(hasContentDescription(string(Res.string.score_scroll_start))).fetchSemanticsNodes().isNotEmpty() }
        score().assertIsDisplayed()
        tap(hasContentDescription(string(Res.string.song_details_next_song)))
        score().assertIsNotDisplayed()
    }

    @Test
    fun `a score picked in a setlist opens with the setlist around it, and goes to the editor from there`() =
        runAppTest(songs = SONGS, setlists = listOf(SETLIST)) {
            tap(hasText(string(Res.string.setlists)) and hasClickAction())
            tap(hasText(RIFF_TITLE, substring = true) and hasClickAction())
            waitUntil { onAllNodes(hasContentDescription(string(Res.string.score_scroll_start))).fetchSemanticsNodes().isNotEmpty() }
            score().assertIsDisplayed()
            onNode(hasContentDescription(string(Res.string.song_details_next_song))).assertIsDisplayed()
            tap(hasContentDescription(string(Res.string.tab_editor_edit)))
            onNode(hasTestTag("tabSheet")).assertIsDisplayed()
        }

    /** The button that scrolls the score by itself, which only a score has. */
    private fun AppTestScope.score() = onNode(hasContentDescription(string(Res.string.score_scroll_start)))

    private companion object {
        const val SETLIST = "campfire_tests-a_riff_between_songs.setlist.json"
        const val RIFF_TITLE = "My first riff"
        val SONGS = listOf("campfire_tests-a_riff.cho", "campfire_tests-the_long_road_north.cho")
    }
}
