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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.playback.DrumRhythm
import com.pandulapeter.campfire.guitarpro.playback.PlaybackCursor
import com.pandulapeter.campfire.guitarpro.playback.PlaybackTimeline
import com.pandulapeter.campfire.guitarpro.playback.ScorePlayback
import com.pandulapeter.campfire.guitarpro.playback.ScoreSynth
import com.pandulapeter.campfire.presentation.ui.platform.ScoreSoundOutput
import com.pandulapeter.campfire.presentation.ui.platform.scoreSoundOutput

/**
 * Plays one track of a score: play, pause and the speed it is played at. [positionMs] is where the score is in its own time, at
 * the tempo it was written in, whatever the speed: it is what the device is heard to have played, moved on by [synchronize] a frame
 * at a time while playing, and is kept by a pause for the next play to go on from.
 */
internal class ScorePlayer(
    private val output: ScoreSoundOutput,
    val playback: ScorePlayback,
) {

    var isPlaying by mutableStateOf(false)
        private set

    var speedPercent by mutableIntStateOf(SPEED_DEFAULT)
        private set

    var positionMs by mutableDoubleStateOf(0.0)
        private set

    /** Whether a click counts the beats along with the score, at its tempo and in its time signature whatever they change to. */
    var isClickEnabled by mutableStateOf(false)
        private set

    private var synth: ScoreSynth? = null

    /** Whether there is anything to hear: a track with no notes plays nothing, unless the drum machine goes under it. */
    val canPlay: Boolean get() = playback.notes.isNotEmpty() || playback.hits.isNotEmpty()

    /** Where the cursor is, or null before the first play and after the last note. */
    val cursor: PlaybackCursor? get() = if (isPlaying || positionMs > 0.0) playback.cursorAt(positionMs) else null

    fun play() {
        if (isPlaying || !canPlay) return
        val synth = ScoreSynth(playback, output.sampleRate, speedPercent / PERCENT)
        synth.seek((positionMs * framesPerMs()).toLong())
        synth.isClickEnabled = isClickEnabled
        this.synth = synth
        isPlaying = true
        output.start(synth) {
            // Off the main thread, and only when the score played out or the device went: a pause stops the output first.
            isPlaying = false
            if (synth.isFinished) positionMs = 0.0
        }
    }

    fun pause() {
        if (!isPlaying) return
        synchronize()
        output.stop()
        isPlaying = false
    }

    /** Moves to [ms] of the score's own time, going on playing from there where it was playing. */
    fun seek(ms: Double) {
        val wasPlaying = isPlaying
        pause()
        positionMs = ms.coerceIn(0.0, playback.durationMs)
        if (wasPlaying) play()
    }

    fun toggleClick() {
        isClickEnabled = !isClickEnabled
        synth?.isClickEnabled = isClickEnabled
    }

    fun changeSpeed(percent: Int) {
        val wasPlaying = isPlaying
        pause()
        speedPercent = percent.coerceIn(SPEED_MIN, SPEED_MAX)
        if (wasPlaying) play()
    }

    /** Takes the position from what the device has played. */
    fun synchronize() {
        val frame = output.heardFrame()
        if (frame >= 0L) positionMs = frame / framesPerMs()
    }

    fun release() = output.stop()

    private fun framesPerMs() = output.sampleRate / MILLIS_PER_SECOND / (speedPercent / PERCENT)

    companion object {
        const val SPEED_MIN = 25
        const val SPEED_MAX = 150
        const val SPEED_STEP = 5
        const val SPEED_DEFAULT = 100
        private const val PERCENT = 100.0
        private const val MILLIS_PER_SECOND = 1000.0
    }
}

/**
 * The player of a track of a score, or null where the device has no sound output for it. It stops with the sheet, and its position is
 * taken from the device a frame at a time while it plays.
 *
 * @param heard the tracks that sound; the cursor follows [track].
 * @param rhythm what the drum machine plays under the score, null for none.
 */
@Composable
internal fun rememberScorePlayer(score: Score, track: Int, heard: List<Int> = listOf(track), rhythm: DrumRhythm? = null): ScorePlayer? {
    val player = remember(score, track, heard, rhythm) {
        scoreSoundOutput()?.let { ScorePlayer(it, PlaybackTimeline.build(score, track, heard, rhythm)) }
    }
    DisposableEffect(player) { onDispose { player?.release() } }
    val isPlaying = player?.isPlaying == true
    LaunchedEffect(player, isPlaying) {
        if (player != null && isPlaying) {
            while (true) {
                withFrameNanos { }
                player.synchronize()
            }
        }
    }
    return player
}
