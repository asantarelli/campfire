/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.progression

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.presentation.ui.practice.SequencePlayer
import com.pandulapeter.campfire.presentation.ui.practice.rememberSequencePlayer
import com.pandulapeter.campfire.presentation.ui.practice.sequenceTimeline

/** What of the progression tree is being played, and the ways to play it. */
internal class ProgressionPlayback(
    private val state: ProgressionState,
    val player: SequencePlayer,
    private val chords: () -> ProgressionChords,
) {

    private var bars by mutableStateOf<List<ProgressionBar>>(emptyList())

    /** Whether it is the whole song that was last asked for, rather than one section. */
    var isSong by mutableStateOf(false)
        private set

    val isPlaying: Boolean get() = player.isPlaying

    /** The bar heard now, or null while nothing plays. */
    val bar: ProgressionBar? get() = if (player.isPlaying) bars.getOrNull(player.step) else null

    /** The eighth of [bar] heard now, or null while nothing plays. */
    val eighth: Int? get() = if (player.isPlaying) player.eighth else null

    /** The bar after the one heard now, the first again after the last, or null while nothing plays. */
    val nextBar: ProgressionBar? get() = if (player.isPlaying && bars.isNotEmpty()) bars[(player.step + 1) % bars.size] else null

    fun playSection() = play(listOf(state.sectionIndex), isSong = false)

    fun playSong() = play(state.progression.sections.indices.toList(), isSong = true)

    /** Sounds [chord] once, unless something longer is playing. */
    fun audition(chord: ProgressionChord) {
        if (!player.isPlaying) player.audition(chords().pitchesOf(chord))
    }

    /** Goes on from the bar reached, at the tempo set now. */
    fun followTempo() {
        if (player.isPlaying) player.play(timeline(), player.step)
    }

    fun stop() = player.stop()

    private fun play(sections: List<Int>, isSong: Boolean) {
        this.isSong = isSong
        bars = progressionBars(state.progression, sections, withRepeats = isSong, sound = chords()::soundOf)
        player.play(timeline())
    }

    private fun timeline() = sequenceTimeline(bars.map { it.sound }, state.tempo, PASSES)

    private companion object {
        /** How many times over what was asked for is laid out to be played. */
        const val PASSES = 20
    }
}

/**
 * The playback of the tree, or null where the device has no sound output. A change to the song, or to the shapes it is
 * played on, stops it.
 */
@Composable
internal fun rememberProgressionPlayback(state: ProgressionState, chords: ProgressionChords): ProgressionPlayback? {
    val player = rememberSequencePlayer()
    val latestChords = rememberUpdatedState(chords)
    val playback = remember(state, player) { player?.let { ProgressionPlayback(state, it) { latestChords.value } } }
    LaunchedEffect(playback, state.progression, chords.tuning, chords.storedShapes) { playback?.stop() }
    // The tree shows the section that is heard while the whole song plays.
    val heard = playback?.takeIf { it.isSong }?.bar?.section
    LaunchedEffect(heard) { if (heard != null) state.selectSection(heard) }
    return playback
}
