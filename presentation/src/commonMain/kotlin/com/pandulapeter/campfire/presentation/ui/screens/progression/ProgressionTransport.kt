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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.practice_stop
import com.pandulapeter.campfire.presentation.resources.progression_play_section
import com.pandulapeter.campfire.presentation.resources.progression_now_next
import com.pandulapeter.campfire.presentation.resources.progression_play_song
import com.pandulapeter.campfire.presentation.resources.progression_silence_name
import com.pandulapeter.campfire.presentation.ui.practice.TempoControls

/** Playing the section or the whole song, the chord heard and the one coming, and the tempo it goes at. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProgressionTransport(
    state: ProgressionState,
    playback: ProgressionPlayback,
    chords: ProgressionChords,
) = FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    if (playback.isPlaying) {
        Button(onClick = playback::stop) { Text(stringResource(Res.string.practice_stop)) }
    } else {
        Button(enabled = state.section.steps.isNotEmpty(), onClick = playback::playSection) {
            Text(stringResource(Res.string.progression_play_section))
        }
        OutlinedButton(enabled = !state.progression.isEmpty, onClick = playback::playSong) {
            Text(stringResource(Res.string.progression_play_song))
        }
    }
    NowAndNext(state = state, playback = playback, chords = chords)
    TempoControls(
        tempo = state.tempo,
        onTempoChanged = {
            state.tempo = it
            playback.followTempo()
        },
        player = playback.player,
    )
}

@Composable
private fun NowAndNext(
    state: ProgressionState,
    playback: ProgressionPlayback,
    chords: ProgressionChords,
) {
    val silence = stringResource(Res.string.progression_silence_name)
    fun nameOf(bar: ProgressionBar) = state.progression.sections.getOrNull(bar.section)?.steps?.getOrNull(bar.step)?.chord?.let(chords::shownName) ?: silence
    val now = playback.bar
    val next = playback.nextBar
    if (now != null && next != null) {
        Text(
            modifier = Modifier.fillMaxWidth(),
            text = stringResource(Res.string.progression_now_next, nameOf(now), nameOf(next)),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}
