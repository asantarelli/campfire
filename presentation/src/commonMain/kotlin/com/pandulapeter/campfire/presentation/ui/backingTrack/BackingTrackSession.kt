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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pandulapeter.campfire.presentation.ui.platform.BackingTrackPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * One song's track as it is being played: where it stands, its speed, and the stretch being repeated. None of it outlives the
 * song being on screen.
 */
internal class BackingTrackSession(
    private val player: BackingTrackPlayer,
    private val location: String,
    private val scope: CoroutineScope,
) {
    var isPlaying by mutableStateOf(false)
        private set
    var positionMillis by mutableLongStateOf(0L)
        private set

    /** 0 until the track has been loaded, which the first play does. */
    var durationMillis by mutableLongStateOf(0L)
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    var loop by mutableStateOf(TrackLoop())
        private set
    var hasFailed by mutableStateOf(false)
        private set
    private var isLoaded = false

    fun playPause() {
        scope.launch {
            if (isPlaying) {
                pausePlayer()
            } else {
                play()
            }
        }
    }

    fun pause() {
        scope.launch { if (isPlaying) pausePlayer() }
    }

    /** Plays from the start of the repeated stretch, or of the track where none is marked. */
    fun restart() {
        scope.launch {
            if (play()) seek(loop.startMillis ?: 0L)
        }
    }

    fun seekTo(positionMillis: Long) {
        scope.launch { seek(positionMillis) }
    }

    fun changeSpeed(speed: Float) {
        this.speed = speed
        scope.launch { player.setSpeed(speed) }
    }

    /** Marks the start of a stretch to repeat where the track stands, then its end, then forgets both. */
    fun markLoop() {
        if (durationMillis > 0L) loop = loop.marked(positionMillis = positionMillis, durationMillis = durationMillis)
    }

    /** Reads where the track stands, and takes it back to the start of the repeated stretch once it is past the end of it. */
    suspend fun refresh() {
        if (!isLoaded) return
        val status = player.status() ?: return
        isPlaying = status.isPlaying
        positionMillis = status.positionMillis
        if (status.durationMillis > 0L) durationMillis = status.durationMillis
        val end = loop.endMillis
        if (status.isPlaying && end != null && status.positionMillis >= end) seek(loop.startMillis ?: 0L)
    }

    private suspend fun play(): Boolean {
        val hasStarted = player.play(location, speed)
        hasFailed = !hasStarted
        isLoaded = isLoaded || hasStarted
        isPlaying = hasStarted
        if (hasStarted) refresh()
        return hasStarted
    }

    private suspend fun pausePlayer() {
        player.pause()
        isPlaying = false
    }

    private suspend fun seek(positionMillis: Long) {
        this.positionMillis = positionMillis
        player.seekTo(positionMillis)
    }
}
