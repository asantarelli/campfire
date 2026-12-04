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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.chordpro.chords.ChordNotation
import com.pandulapeter.campfire.chordpro.training.ExerciseNote
import com.pandulapeter.campfire.presentation.ui.components.controls.SelectableChip
import com.pandulapeter.campfire.presentation.ui.tuner.shownNoteName

/** Every note of the exercise in order, the one to play filled and kept in view; selecting another goes to it. */
@Composable
internal fun AcademyNoteStrip(
    notes: List<ExerciseNote>,
    index: Int,
    notation: ChordNotation,
    onSelected: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(notes, index) { listState.animateScrollToItem((index - NOTES_BEFORE).coerceAtLeast(0)) }
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(notes) { at, note ->
            SelectableChip(isSelected = at == index, role = Role.RadioButton, onClick = { onSelected(at) }) { color ->
                Text(text = shownNoteName(note.pitch, notation), style = MaterialTheme.typography.labelLarge, color = color)
            }
        }
    }
}

/** How many of the notes already played stay in view before the one to play. */
private const val NOTES_BEFORE = 2
