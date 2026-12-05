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

import com.pandulapeter.campfire.chordpro.progression.RhythmStrike
import kotlin.test.Test
import kotlin.test.assertEquals

class SequenceTimelineTest {

    private val steps = listOf(
        SequenceStep(4, listOf(RhythmStrike(0.0, 1.0, listOf(60, 64)))),
        SequenceStep(4, emptyList()),
    )

    @Test
    fun `a step is found at its time in every pass`() {
        val timeline = sequenceTimeline(steps, tempo = 60, passes = 2)

        assertEquals(0, timeline.stepAt(0.0))
        assertEquals(1, timeline.stepAt(4_000.0))
        assertEquals(0, timeline.stepAt(8_000.0))
        assertEquals(1, timeline.stepAt(13_500.0))
    }

    @Test
    fun `every pass sounds its strikes and counts every beat`() {
        val playback = sequenceTimeline(steps, tempo = 120, passes = 3).playback

        assertEquals(listOf(0.0, 0.0, 4_000.0, 4_000.0, 8_000.0, 8_000.0), playback.notes.map { it.startMs })
        assertEquals(24, playback.clicks.size)
        assertEquals(6, playback.clicks.count { it.isAccent })
    }

    @Test
    fun `the eighth of a step is counted from where the step begins`() {
        val timeline = sequenceTimeline(steps, tempo = 60, passes = 2)

        assertEquals(0, timeline.eighthAt(0.0))
        assertEquals(3, timeline.eighthAt(1_600.0))
        assertEquals(1, timeline.eighthAt(4_500.0))
        assertEquals(7, timeline.eighthAt(11_900.0 - 4_000.0))
    }
}
