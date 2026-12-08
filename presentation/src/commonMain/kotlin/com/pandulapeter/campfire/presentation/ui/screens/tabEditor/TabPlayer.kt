/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.tabEditor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.guitarpro.editing.measureLoop
import com.pandulapeter.campfire.guitarpro.playback.PlaybackCursor
import com.pandulapeter.campfire.presentation.ui.dialogs.score.ScorePlayer
import com.pandulapeter.campfire.presentation.ui.dialogs.score.rememberScorePlayer

/** The player of the score being written, or of the measure of the cursor over and over. */
internal class TabPlayer(
    private val player: ScorePlayer,
    private val editing: ScoreEditing,
    /** The measure played on its own, null where the whole score is. */
    private val loopedMeasure: Int?,
) {

    val isPlaying get() = player.isPlaying

    val canPlay get() = player.canPlay

    /** Where in the score being written the sound is, null where there is none to show. */
    val cursor: PlaybackCursor? get() = player.cursor?.let { if (loopedMeasure == null) it else it.copy(measure = loopedMeasure) }

    fun toggle() = if (player.isPlaying) player.pause() else player.play()

    fun playFromCursor() {
        val measure = editing.cursor.measure
        val tick = editing.beat.start - editing.score.headers[measure].start
        player.pause()
        player.seek(player.playback.millisOf(index = if (loopedMeasure == null) measure else 0, tick = tick))
        player.play()
    }
}

/**
 * The player of [editing], with the tracks, the speed, the click and the drums the editor keeps; its cursor follows the track
 * written in. It is made anew, and so stops, as the score or what is heard of it changes.
 * Null where the device has no sound output.
 */
@Composable
internal fun rememberTabPlayer(editing: ScoreEditing, controller: TabEditorController): TabPlayer? {
    val loopedMeasure = editing.cursor.measure.takeIf { controller.isMeasureLooped }
    val heard = remember(editing.score, loopedMeasure) {
        if (loopedMeasure == null) editing.score else editing.score.measureLoop(index = loopedMeasure, times = LOOP_PASSES)
    }
    val tracks = heardTracks(count = editing.score.tracks.size, muted = controller.mutedTracks, soloed = controller.soloTracks)
    val player = rememberScorePlayer(score = heard, track = editing.track, heard = tracks, rhythm = controller.rhythm) ?: return null
    LaunchedEffect(player, controller.speedPercent, controller.isClickEnabled) {
        if (player.speedPercent != controller.speedPercent) player.changeSpeed(controller.speedPercent)
        if (player.isClickEnabled != controller.isClickEnabled) player.toggleClick()
    }
    return TabPlayer(player = player, editing = editing, loopedMeasure = loopedMeasure)
}

/** As many passes over a looped measure as nobody sits through. */
private const val LOOP_PASSES = 100
