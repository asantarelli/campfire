/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.platform

import androidx.compose.runtime.Composable
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberBackingTrackPlayer(): BackingTrackPlayer? = VlcBackingTrackPlayer

/**
 * VLC in the background. It is started by the first play and kept for the app's lifetime, since starting it takes a moment; every
 * call to it runs one after the other. It forgets two things the app keeps for it: the speed, which it puts back to normal when a
 * track ends, and the place asked for in an ended track, which it does not jump in.
 */
internal object VlcBackingTrackPlayer : BackingTrackPlayer {

    override val isAvailable get() = VlcConnection.findExecutable() != null
    override val pausesInBackground = false

    private val dispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var connection: VlcConnection? = null
    private var loadedLocation: String? = null
    private var speed = 1f
    private var pendingPositionMillis: Long? = null
    private var lengthSeconds = 0L

    override suspend fun play(location: String, speed: Float) = withContext(dispatcher) {
        this@VlcBackingTrackPlayer.speed = speed
        val vlc = connect() ?: return@withContext false
        val state = vlc.request()?.state
        if (loadedLocation != location || state != STATE_PAUSED && state != STATE_PLAYING) {
            if (loadedLocation != location) {
                pendingPositionMillis = null
                lengthSeconds = 0L
            }
            if (!start(vlc, location)) return@withContext false
        } else if (state == STATE_PAUSED) {
            vlc.request("pl_forceresume")
        }
        vlc.request("rate", "val" to speed.toString())
        pendingPositionMillis?.let { jump(vlc, it) }
        pendingPositionMillis = null
        true
    }

    /** Loads [location] and waits for it to sound, so that what follows - a jump, the speed - has a track to act on. */
    private suspend fun start(vlc: VlcConnection, location: String): Boolean {
        vlc.request("pl_empty")
        vlc.request("in_play", "input" to File(location).toPath().toUri().toASCIIString())
        loadedLocation = location
        repeat(PLAY_ATTEMPTS) {
            val status = vlc.request() ?: return false
            if (status.state == STATE_PLAYING && status.lengthSeconds > 0) {
                lengthSeconds = status.lengthSeconds
                return true
            }
            delay(PLAY_POLL_MILLIS)
        }
        return vlc.request()?.state == STATE_PLAYING
    }

    override suspend fun pause() = withContext(dispatcher) {
        connection?.request("pl_forcepause")
        Unit
    }

    override suspend fun seekTo(positionMillis: Long) = withContext(dispatcher) {
        val vlc = connection ?: return@withContext
        val state = vlc.request()?.state
        if (state == STATE_PAUSED || state == STATE_PLAYING) {
            jump(vlc, positionMillis)
        } else {
            pendingPositionMillis = positionMillis
        }
    }

    /** By percentage of the length, the one way VLC takes a place finer than a whole second. */
    private fun jump(vlc: VlcConnection, positionMillis: Long) {
        if (lengthSeconds <= 0L) return
        val percent = (positionMillis / (lengthSeconds * 10.0)).coerceIn(0.0, 100.0)
        vlc.request("seek", "val" to String.format(Locale.ROOT, "%.3f%%", percent))
    }

    override suspend fun setSpeed(speed: Float) = withContext(dispatcher) {
        this@VlcBackingTrackPlayer.speed = speed
        connection?.request("rate", "val" to speed.toString())
        Unit
    }

    override suspend fun status() = withContext(dispatcher) {
        if (loadedLocation == null) return@withContext null
        val status = connection?.request() ?: return@withContext null
        if (status.state == STATE_PLAYING && abs(status.rate - speed) > RATE_TOLERANCE) {
            connection?.request("rate", "val" to speed.toString())
        }
        if (status.lengthSeconds > 0) lengthSeconds = status.lengthSeconds
        val isLoaded = status.state == STATE_PAUSED || status.state == STATE_PLAYING
        TrackStatus(
            isPlaying = status.state == STATE_PLAYING,
            positionMillis = pendingPositionMillis.takeUnless { isLoaded } ?: (status.position * lengthSeconds * 1000).toLong(),
            durationMillis = lengthSeconds * 1000,
        )
    }

    override fun stop() {
        scope.launch {
            loadedLocation = null
            pendingPositionMillis = null
            lengthSeconds = 0L
            connection?.request("pl_stop")
            connection?.request("pl_empty")
        }
    }

    private suspend fun connect(): VlcConnection? {
        connection?.takeIf { it.isAlive }?.let { return it }
        loadedLocation = null
        connection = VlcConnection.findExecutable()?.let { VlcConnection.start(it) }
        return connection
    }

    private const val STATE_PLAYING = "playing"
    private const val STATE_PAUSED = "paused"
    private const val RATE_TOLERANCE = 0.001
    private const val PLAY_ATTEMPTS = 40
    private const val PLAY_POLL_MILLIS = 50L
}
