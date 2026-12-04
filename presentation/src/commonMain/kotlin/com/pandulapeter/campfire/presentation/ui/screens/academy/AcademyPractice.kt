/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.academy

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.chordpro.chords.ChordNotation
import com.pandulapeter.campfire.chordpro.training.ExerciseNote
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.academy_listen
import com.pandulapeter.campfire.presentation.resources.academy_neck_description
import com.pandulapeter.campfire.presentation.resources.academy_next
import com.pandulapeter.campfire.presentation.resources.academy_note
import com.pandulapeter.campfire.presentation.resources.academy_note_open
import com.pandulapeter.campfire.presentation.resources.academy_previous
import com.pandulapeter.campfire.presentation.resources.academy_progress
import com.pandulapeter.campfire.presentation.resources.ic_next
import com.pandulapeter.campfire.presentation.resources.ic_pause
import com.pandulapeter.campfire.presentation.resources.ic_play
import com.pandulapeter.campfire.presentation.resources.ic_previous
import com.pandulapeter.campfire.presentation.resources.practice_play
import com.pandulapeter.campfire.presentation.resources.practice_stop
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.components.controls.SelectableChip
import com.pandulapeter.campfire.presentation.ui.practice.TempoControls
import com.pandulapeter.campfire.presentation.ui.practice.rememberSequencePlayer
import com.pandulapeter.campfire.presentation.ui.practice.sequenceTimeline
import com.pandulapeter.campfire.presentation.ui.scales.ScaleDiagram
import com.pandulapeter.campfire.presentation.ui.scales.ScaleDiagramGeometry
import com.pandulapeter.campfire.presentation.ui.tuner.shownNoteName
import org.jetbrains.compose.resources.painterResource

/**
 * The exercise being played: its note on the neck, with the one after it, and the ways through it, by hand, at a tempo with
 * the notes sounding, or as the player's own instrument is heard. The last two never run together, since the microphone
 * would hear the speaker.
 */
@Composable
internal fun AcademyPractice(
    viewModel: CampfireViewModel,
    state: AcademyState,
    notes: List<ExerciseNote>,
    neck: ScaleDiagramGeometry.Fretboard,
    notation: ChordNotation,
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val player = rememberSequencePlayer()
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    // With the tuner switched off there is no way to ask for the microphone anywhere.
    val canUseMicrophone = userPreferences?.isTunerEnabled != false
    var isListeningAsked by remember { mutableStateOf(false) }
    val isListening = isListeningAsked && canUseMicrophone
    val index = state.step.mod(notes.size)
    val note = notes[index]
    val timeline = remember(notes, state.tempo) { sequenceTimeline(academySteps(notes), state.tempo, PASSES) }
    // Another exercise or tempo while playing goes on playing, from the note reached.
    LaunchedEffect(timeline) { if (player?.isPlaying == true) player.play(timeline, state.step.mod(notes.size)) }
    val playedStep = player?.step
    LaunchedEffect(playedStep) { if (player?.isPlaying == true && playedStep != null) state.step = playedStep }

    fun move(by: Int) {
        player?.stop()
        state.step = (index + by).mod(notes.size)
        if (!isListening) player?.audition(listOf(notes[state.step].pitch))
    }
    AcademyNote(neck = neck, note = note, next = notes[(index + 1).mod(notes.size)], index = index, count = notes.size, notation = notation)
    AcademyNoteStrip(notes = notes, index = index, notation = notation) { move(it - index) }
    AcademyTransport(
        isPlaying = player?.isPlaying == true,
        canPlay = player != null,
        onPrevious = { move(-1) },
        onPlayToggled = {
            if (player?.isPlaying == true) {
                player.stop()
            } else {
                isListeningAsked = false
                player?.play(timeline, index)
            }
        },
        onNext = { move(1) },
    )
    if (player != null) {
        AcademyTempo { TempoControls(tempo = state.tempo, onTempoChanged = { state.tempo = it }, player = player) }
    }
    AnimatedVisibility(visible = canUseMicrophone, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        SelectableChip(
            isSelected = isListening,
            role = Role.Checkbox,
            onClick = {
                player?.stop()
                isListeningAsked = !isListening
            },
        ) { color -> Text(text = stringResource(Res.string.academy_listen), style = MaterialTheme.typography.labelLarge, color = color) }
    }
    AnimatedVisibility(visible = isListening, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        AcademyListening(viewModel = viewModel, target = note.pitch, notation = notation, onPlayed = { state.step = (state.step + 1).mod(notes.size) })
    }
}

@Composable
private fun AcademyNote(
    neck: ScaleDiagramGeometry.Fretboard,
    note: ExerciseNote,
    next: ExerciseNote,
    index: Int,
    count: Int,
    notation: ChordNotation,
) {
    ScaleDiagram(
        modifier = Modifier.fillMaxWidth().height((24 + 28 * neck.strings).dp),
        geometry = remember(neck, note, next) { academyNeck(neck, note, next) },
        labels = listOf(note.finger.toString(), next.finger.toString()),
        description = stringResource(Res.string.academy_neck_description),
    )
    val name = shownNoteName(note.pitch, notation)
    Text(
        modifier = Modifier.fillMaxWidth(),
        text = if (note.fret == 0) {
            stringResource(Res.string.academy_note_open, note.row + 1, name)
        } else {
            stringResource(Res.string.academy_note, note.row + 1, note.fret, note.finger, name)
        },
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
    )
    Text(
        text = stringResource(Res.string.academy_progress, index + 1, count),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AcademyTempo(content: @Composable () -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    itemVerticalAlignment = Alignment.CenterVertically,
) { content() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AcademyTransport(
    isPlaying: Boolean,
    canPlay: Boolean,
    onPrevious: () -> Unit,
    onPlayToggled: () -> Unit,
    onNext: () -> Unit,
) = FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), itemVerticalAlignment = Alignment.CenterVertically) {
    IconButton(onClick = onPrevious) {
        Icon(painter = painterResource(Res.drawable.ic_previous), contentDescription = stringResource(Res.string.academy_previous))
    }
    if (canPlay) {
        IconButton(onClick = onPlayToggled) {
            Icon(
                painter = painterResource(if (isPlaying) Res.drawable.ic_pause else Res.drawable.ic_play),
                contentDescription = stringResource(if (isPlaying) Res.string.practice_stop else Res.string.practice_play),
            )
        }
    }
    IconButton(onClick = onNext) {
        Icon(painter = painterResource(Res.drawable.ic_next), contentDescription = stringResource(Res.string.academy_next))
    }
}

/** How many times over an exercise is laid out to be played, which is longer than anyone practices without a pause. */
private const val PASSES = 40
