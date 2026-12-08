/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.layout

import com.pandulapeter.campfire.guitarpro.draw.Draw
import com.pandulapeter.campfire.guitarpro.editing.NewScore
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import kotlin.test.Test
import kotlin.test.assertTrue

class TextBelowTest {

    private val blank = ScoreEditing(NewScore.of("Guitar", listOf(64, 59, 55, 50, 45, 40))).write(3)
    private val worded = blank.text(WORDS)

    private fun systemOf(editing: ScoreEditing, isTextBelow: Boolean) = ScoreLayouter.layout(
        score = editing.score,
        trackIndex = 0,
        options = LayoutOptions(width = 80f, showNotation = false, isTextBelow = isTextBelow),
    ).systems.first()

    private fun ScoreSystem.words() = draws.filterIsInstance<Draw.Text>().single { it.text == WORDS }

    @Test
    fun `the words of a beat are under the strings where asked for, and over them otherwise`() {
        val below = systemOf(worded, isTextBelow = true)
        val above = systemOf(worded, isTextBelow = false)
        assertTrue(below.words().y > below.stringYs.last())
        assertTrue(above.words().y < above.stringYs.first())
    }

    @Test
    fun `a line with words under it takes room for them`() {
        val below = systemOf(worded, isTextBelow = true)
        assertTrue(below.height > systemOf(blank, isTextBelow = true).height)
        assertTrue(below.words().y < below.top + below.height)
    }

    private companion object {
        const val WORDS = "Hay una casa"
    }
}
