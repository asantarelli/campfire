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

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.chordpro.chords.ChordProChords
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.progression_listen
import com.pandulapeter.campfire.presentation.resources.progression_notes
import com.pandulapeter.campfire.presentation.resources.progression_shapes
import com.pandulapeter.campfire.presentation.resources.progression_silence_name
import com.pandulapeter.campfire.presentation.ui.chords.SongChord
import com.pandulapeter.campfire.presentation.ui.chords.shownChordName
import com.pandulapeter.campfire.presentation.ui.practice.practiceChord

/**
 * The step looked at, up close: its chord drawn large, the notes it is made of and the other ways to play it, the editor
 * that changes it, and what can be done to it and to its section.
 *
 * @param onAllShapes Opens every shape of the chord.
 */
@Composable
internal fun ProgressionInspector(
    state: ProgressionState,
    chords: ProgressionChords,
    keys: List<String>,
    playback: ProgressionPlayback?,
    onAllShapes: (SongChord) -> Unit,
) = Column(
    modifier = Modifier.fillMaxWidth().animateContentSize(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val section = state.section
    if (section.steps.isEmpty()) return@Column
    val selected = (state.selectedStep ?: section.steps.lastIndex).coerceIn(section.steps.indices)
    val chord = section.steps[selected].chord
    if (chord != null) {
        ChordUpClose(chord = chord, chords = chords, playback = playback, onAllShapes = onAllShapes)
        ProgressionChordEditor(chord = chord, chords = chords, keys = keys) { changed ->
            state.changeSection { replacing(selected, changed) }
        }
    }
    ProgressionControls(state = state, section = section, selected = selected)
}

@Composable
private fun ChordUpClose(
    chord: ProgressionChord,
    chords: ProgressionChords,
    playback: ProgressionPlayback?,
    onAllShapes: (SongChord) -> Unit,
) {
    val name = chords.standardName(chord)
    val drawn = chords.tuning?.let { practiceChord(name, chords.notation, it) }
    ProgressionChordCard(
        chord = chord,
        chords = chords,
        caption = if (drawn != null) stringResource(Res.string.progression_shapes) else "",
        silence = stringResource(Res.string.progression_silence_name),
        scale = UP_CLOSE_SCALE,
        onClick = { drawn?.let(onAllShapes) },
    )
    val notes = ChordProChords.spelledNoteNames(name).orEmpty().map { shownChordName(it, chords.notation) }
    if (notes.isNotEmpty()) {
        Text(
            modifier = Modifier.fillMaxWidth(),
            text = stringResource(Res.string.progression_notes, notes.joinToString(" · ")),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
    if (playback != null) {
        OutlinedButton(enabled = !playback.isPlaying, onClick = { playback.audition(chord) }) {
            Text(stringResource(Res.string.progression_listen))
        }
    }
}

private const val UP_CLOSE_SCALE = 1.4f
