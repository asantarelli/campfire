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

import com.pandulapeter.campfire.guitarpro.playback.PlayedMeasure
import com.pandulapeter.campfire.guitarpro.playback.PlayedNote
import com.pandulapeter.campfire.guitarpro.playback.ScorePlayback
import com.pandulapeter.campfire.guitarpro.playback.ScoreSynth
import com.pandulapeter.campfire.presentation.ui.platform.ScoreSoundOutput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScorePlayerTest {

    private class FakeOutput : ScoreSoundOutput {
        override val sampleRate = 1_000
        var synth: ScoreSynth? = null
        var heard = -1L
        var onFinished: (() -> Unit)? = null

        override fun start(synth: ScoreSynth, onFinished: () -> Unit) {
            this.synth = synth
            this.onFinished = onFinished
            heard = synth.position
        }

        override fun heardFrame() = heard

        override fun stop() {
            heard = -1L
        }
    }

    private val playback = ScorePlayback(
        notes = listOf(PlayedNote(0.0, 500.0, 60, 1, 0)),
        measures = listOf(PlayedMeasure(0, 0.0, 2000.0, 120, 4, 4)),
        beats = emptyList(),
    )

    @Test
    fun `a score with no notes cannot be played`() {
        val output = FakeOutput()
        val player = ScorePlayer(output, ScorePlayback(emptyList(), playback.measures, emptyList()))
        player.play()
        assertFalse(player.isPlaying)
        assertNull(output.synth)
    }

    @Test
    fun `a pause keeps the place that was heard and the next play goes on from it`() {
        val output = FakeOutput()
        val player = ScorePlayer(output, playback)
        player.play()
        assertTrue(player.isPlaying)
        output.heard = 500L
        player.pause()
        assertFalse(player.isPlaying)
        assertEquals(500.0, player.positionMs, 0.001)
        assertEquals(0, checkNotNull(player.cursor).measure)
        player.play()
        assertEquals(500L, output.synth?.position)
    }

    @Test
    fun `at half the speed a frame heard is half as far through the score`() {
        val output = FakeOutput()
        val player = ScorePlayer(output, playback)
        player.changeSpeed(50)
        player.play()
        output.heard = 500L
        player.synchronize()
        assertEquals(250.0, player.positionMs, 0.001)
    }

    @Test
    fun `a score that plays out starts again from its beginning`() {
        val output = FakeOutput()
        val player = ScorePlayer(output, playback)
        player.play()
        output.synth?.seek(10_000L)
        output.synth?.render(FloatArray(8_000), 0, 8_000)
        output.onFinished?.invoke()
        assertFalse(player.isPlaying)
        assertEquals(0.0, player.positionMs, 0.001)
        assertNull(player.cursor)
    }

    @Test
    fun `the speed is kept between 25 and 150 percent and is changed while playing`() {
        val output = FakeOutput()
        val player = ScorePlayer(output, playback)
        player.changeSpeed(5)
        assertEquals(ScorePlayer.SPEED_MIN, player.speedPercent)
        player.changeSpeed(400)
        assertEquals(ScorePlayer.SPEED_MAX, player.speedPercent)
        player.play()
        player.changeSpeed(75)
        assertTrue(player.isPlaying)
        assertNotNull(output.synth)
    }
}
