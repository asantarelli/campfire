/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.backingTrack

import com.pandulapeter.campfire.presentation.ui.platform.BackingTrackPlayer
import com.pandulapeter.campfire.presentation.ui.platform.TrackStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class BackingTrackSessionTest {

    private class FakePlayer(var canPlay: Boolean = true) : BackingTrackPlayer {
        override val isAvailable = true
        override val pausesInBackground = false
        var isPlaying = false
        var position = 0L
        var speed = 1f

        override suspend fun play(location: String, speed: Float): Boolean {
            isPlaying = canPlay
            this.speed = speed
            return canPlay
        }

        override suspend fun pause() {
            isPlaying = false
        }

        override suspend fun seekTo(positionMillis: Long) {
            position = positionMillis
        }

        override suspend fun setSpeed(speed: Float) {
            this.speed = speed
        }

        override suspend fun status() = TrackStatus(isPlaying = isPlaying, positionMillis = position, durationMillis = 60_000L)

        override fun stop() = Unit
    }

    private fun TestScope.session(player: FakePlayer) = BackingTrackSession(player = player, location = "a.mp3", scope = this)

    @Test
    fun `play and pause alternate and the speed set before playing is used`() = runTest {
        val player = FakePlayer()
        val session = session(player)

        session.changeSpeed(0.75f)
        session.playPause()
        advanceUntilIdle()
        assertTrue(session.isPlaying)
        assertEquals(0.75f, player.speed)
        assertEquals(60_000L, session.durationMillis)

        session.playPause()
        advanceUntilIdle()
        assertFalse(player.isPlaying)
    }

    @Test
    fun `a track that cannot be played is said so`() = runTest {
        val session = session(FakePlayer(canPlay = false))

        session.playPause()
        advanceUntilIdle()

        assertTrue(session.hasFailed)
        assertFalse(session.isPlaying)
    }

    @Test
    fun `past the end of the repeated stretch the track goes back to its start`() = runTest {
        val player = FakePlayer()
        val session = session(player)
        session.playPause()
        advanceUntilIdle()
        player.position = 10_000L
        session.refresh()
        session.markLoop()
        player.position = 20_000L
        session.refresh()
        session.markLoop()

        player.position = 20_100L
        session.refresh()

        assertEquals(10_000L, player.position)
    }

    @Test
    fun `from the start means the start of the repeated stretch`() = runTest {
        val player = FakePlayer()
        val session = session(player)
        session.playPause()
        advanceUntilIdle()
        player.position = 12_000L
        session.refresh()
        session.markLoop()
        player.position = 30_000L

        session.restart()
        advanceUntilIdle()

        assertEquals(12_000L, player.position)
    }

    @Test
    fun `the loop button marks a start, then an end, then forgets them`() {
        val start = TrackLoop().marked(positionMillis = 5_000L, durationMillis = 60_000L)
        assertEquals(TrackLoop(startMillis = 5_000L), start)
        assertEquals(TrackLoop(startMillis = 3_000L), start.marked(positionMillis = 3_000L, durationMillis = 60_000L))
        val whole = start.marked(positionMillis = 60_000L, durationMillis = 60_000L)
        assertEquals(TrackLoop(startMillis = 5_000L, endMillis = 59_300L), whole)
        assertEquals(TrackLoop(), whole.marked(positionMillis = 10_000L, durationMillis = 60_000L))
    }

    @Test
    fun `times are read as minutes and seconds`() {
        assertEquals("0:00", formatTrackTime(0L))
        assertEquals("3:07", formatTrackTime(187_900L))
    }
}
