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

/**
 * The player of the audio file a song is played along with, one track at a time: Android's own media player there, and a VLC
 * without a window on the desktop.
 */
internal interface BackingTrackPlayer {

    /** False where something the player needs is not installed, which only the desktop's VLC can be. */
    val isAvailable: Boolean

    /** Whether the track is paused when the app leaves the screen, as on a phone, where nothing of it would be left to stop it. */
    val pausesInBackground: Boolean

    /**
     * Plays the file at [location] at [speed] (1 is as recorded, with the pitch kept at any speed): from where it stands, or
     * from the start where it is not the loaded track or that has ended. Says whether it could.
     */
    suspend fun play(location: String, speed: Float): Boolean

    suspend fun pause()

    suspend fun seekTo(positionMillis: Long)

    suspend fun setSpeed(speed: Float)

    /** Where the loaded track stands, null where none is loaded. */
    suspend fun status(): TrackStatus?

    /** Stops and unloads. Returns at once, so that it can be called by a screen on its way out. */
    fun stop()
}

internal data class TrackStatus(
    val isPlaying: Boolean,
    val positionMillis: Long,
    /** 0 where the player does not know it, as once a track has ended. */
    val durationMillis: Long,
)

/** The device's player, or null on a platform the app plays no audio files on. */
@Composable
internal expect fun rememberBackingTrackPlayer(): BackingTrackPlayer?
