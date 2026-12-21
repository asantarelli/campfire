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

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberBackingTrackPlayer(): BackingTrackPlayer? {
    val context = LocalContext.current.applicationContext
    return remember(context) { AndroidBackingTrackPlayer(context) }
}

/** Android's own [MediaPlayer], which changes the speed without changing the pitch. Every call to it runs on one thread. */
private class AndroidBackingTrackPlayer(private val context: Context) : BackingTrackPlayer {

    override val isAvailable = true
    override val pausesInBackground = true

    private val dispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    // Asks whatever else is playing to stop, and stops this track when something else (a call) asks in turn.
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change -> if (change < 0) scope.launch { pausePlayer() } }
        .build()
    private var mediaPlayer: MediaPlayer? = null
    private var loadedLocation: String? = null
    private var speed = 1f

    override suspend fun play(location: String, speed: Float) = withContext(dispatcher) {
        this@AndroidBackingTrackPlayer.speed = speed
        try {
            val player = mediaPlayer.takeIf { loadedLocation == location } ?: load(location)
            audioManager?.requestAudioFocus(focusRequest)
            if (player.duration > 0 && player.currentPosition >= player.duration - END_TOLERANCE_MILLIS) player.seekTo(0)
            player.start()
            applySpeed(player)
            true
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            println("Could not play the audio file: ${exception.message}")
            release()
            false
        }
    }

    private fun load(location: String): MediaPlayer {
        release()
        val player = MediaPlayer()
        mediaPlayer = player
        player.setAudioAttributes(attributes)
        player.setDataSource(context, Uri.parse(location))
        player.prepare()
        loadedLocation = location
        return player
    }

    override suspend fun pause() = withContext(dispatcher) { pausePlayer() }

    override suspend fun seekTo(positionMillis: Long) = withContext(dispatcher) {
        mediaPlayer?.seekTo(positionMillis, MediaPlayer.SEEK_CLOSEST) ?: Unit
    }

    override suspend fun setSpeed(speed: Float) = withContext(dispatcher) {
        this@AndroidBackingTrackPlayer.speed = speed
        // Setting the parameters of a paused player starts it, so they wait for the next play.
        mediaPlayer?.takeIf { it.isPlaying }?.let(::applySpeed) ?: Unit
    }

    override suspend fun status() = withContext(dispatcher) {
        mediaPlayer?.let { player ->
            TrackStatus(
                isPlaying = player.isPlaying,
                positionMillis = player.currentPosition.toLong(),
                durationMillis = player.duration.toLong().coerceAtLeast(0L),
            )
        }
    }

    override fun stop() {
        scope.launch { release() }
    }

    private fun applySpeed(player: MediaPlayer) {
        player.playbackParams = PlaybackParams().setSpeed(speed).setPitch(1f)
    }

    private fun pausePlayer() {
        mediaPlayer?.takeIf { it.isPlaying }?.pause()
    }

    private fun release() {
        mediaPlayer?.release()
        mediaPlayer = null
        loadedLocation = null
        audioManager?.abandonAudioFocusRequest(focusRequest)
    }

    private companion object {
        const val END_TOLERANCE_MILLIS = 250
    }
}
