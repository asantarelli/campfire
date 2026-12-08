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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pandulapeter.campfire.chordpro.progression.RhythmStrike
import com.pandulapeter.campfire.guitarpro.playback.ScoreSynth
import com.pandulapeter.campfire.presentation.ui.platform.ScoreSoundOutput
import com.pandulapeter.campfire.presentation.ui.platform.scoreSoundOutput

/**
 * Plays a [SequenceTimeline] with the score's synthesizer and says which of its steps is heard, which is what a practice sheet
 * highlights.
 */
internal class SequencePlayer(private val output: ScoreSoundOutput) {

    var isPlaying by mutableStateOf(false)
        private set

    /** The step heard now, moved on by [synchronize] while playing. */
    var step by mutableIntStateOf(0)
        private set

    /** The eighth note of [step] heard now. */
    var eighth by mutableIntStateOf(0)
        private set

    var isClickEnabled by mutableStateOf(true)
        private set

    private var timeline: SequenceTimeline? = null
    private var synth: ScoreSynth? = null

    /** Plays [timeline] from its step [from], in place of whatever was playing. */
    fun play(timeline: SequenceTimeline, from: Int = 0) {
        stop()
        if (timeline.playback.notes.isEmpty()) return
        val synth = ScoreSynth(timeline.playback, output.sampleRate)
        synth.seek((timeline.startOf(from) * output.sampleRate / MILLIS_PER_SECOND).toLong())
        synth.isClickEnabled = isClickEnabled
        this.timeline = timeline
        this.synth = synth
        step = from
        eighth = 0
        isPlaying = true
        // Off the main thread, and only when the last pass played out or the device went: a stop stops the output first.
        output.start(synth) { isPlaying = false }
    }

    /** Sounds [pitches] once, which leaves nothing playing to follow. */
    fun audition(pitches: List<Int>) {
        stop()
        val once = sequenceTimeline(listOf(SequenceStep(1, listOf(RhythmStrike(0.0, 1.0, pitches)))), tempo = AUDITION_TEMPO, passes = 1)
        output.start(ScoreSynth(once.playback, output.sampleRate)) {}
    }

    /** Sounds [pitches] once as a hand strums them, the lowest first, one right after the other. */
    fun strum(pitches: List<Int>) {
        stop()
        val strikes = pitches.mapIndexed { index, pitch -> RhythmStrike(index * STRUM_STEP, STRUM_BEATS - index * STRUM_STEP, listOf(pitch)) }
        val once = sequenceTimeline(listOf(SequenceStep(STRUM_BEATS.toInt(), strikes)), tempo = AUDITION_TEMPO, passes = 1)
        if (once.playback.notes.isNotEmpty()) output.start(ScoreSynth(once.playback, output.sampleRate)) {}
    }

    fun toggleClick() {
        isClickEnabled = !isClickEnabled
        synth?.isClickEnabled = isClickEnabled
    }

    fun synchronize() {
        val frame = output.heardFrame()
        val playing = timeline ?: return
        if (isPlaying && frame >= 0L) {
            val millis = frame * MILLIS_PER_SECOND / output.sampleRate
            step = playing.stepAt(millis)
            eighth = playing.eighthAt(millis)
        }
    }

    fun stop() {
        output.stop()
        isPlaying = false
        timeline = null
        synth = null
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000.0
        const val AUDITION_TEMPO = 60
        const val STRUM_BEATS = 2.0
        const val STRUM_STEP = 0.035 // Of a beat, which is a second at the audition's tempo.
    }
}

/**
 * A player for a practice sheet, or null where the device has no sound output for it. It stops with the sheet and as the app
 * goes out of sight.
 */
@Composable
internal fun rememberSequencePlayer(): SequencePlayer? {
    val player = remember { scoreSoundOutput()?.let(::SequencePlayer) }
    DisposableEffect(player) { onDispose { player?.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player?.stop() }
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
