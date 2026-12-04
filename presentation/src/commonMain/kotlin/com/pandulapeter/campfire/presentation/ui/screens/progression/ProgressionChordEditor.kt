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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.progression_bass
import com.pandulapeter.campfire.presentation.resources.progression_extension
import com.pandulapeter.campfire.presentation.resources.progression_major
import com.pandulapeter.campfire.presentation.resources.progression_minor
import com.pandulapeter.campfire.presentation.resources.progression_no_bass
import com.pandulapeter.campfire.presentation.resources.progression_root
import com.pandulapeter.campfire.presentation.ui.chords.shownChordName
import com.pandulapeter.campfire.presentation.ui.practice.ChoiceChips

/**
 * A chord changed by hand: its root, whether it is major or minor, its extension, and the bass of a slash chord.
 *
 * @param keys The twelve notes as the player reads them, by pitch class from C.
 */
@Composable
internal fun ProgressionChordEditor(
    chord: ProgressionChord,
    chords: ProgressionChords,
    keys: List<String>,
    onChanged: (ProgressionChord) -> Unit,
) = Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    val noteNames = keys.map { shownChordName(it, chords.notation) }
    val qualities = if (chord.isMinor) ProgressionChord.MINOR_QUALITIES else ProgressionChord.MAJOR_QUALITIES
    Heading(stringResource(Res.string.progression_root))
    ChoiceChips(labels = noteNames, selected = chord.root, onSelected = { onChanged(chord.copy(root = it)) })
    ChoiceChips(
        labels = listOf(stringResource(Res.string.progression_major), stringResource(Res.string.progression_minor)),
        selected = if (chord.isMinor) 1 else 0,
        onSelected = { onChanged(chord.copy(quality = if (it == 1) ProgressionChord.MINOR_QUALITIES.first() else ProgressionChord.MAJOR_QUALITIES.first())) },
    )
    Heading(stringResource(Res.string.progression_extension))
    ChoiceChips(
        labels = qualities.map { chords.shownName(chord.copy(quality = it, bass = null)) },
        selected = qualities.indexOf(chord.quality),
        onSelected = { onChanged(chord.copy(quality = qualities[it])) },
    )
    Heading(stringResource(Res.string.progression_bass))
    ChoiceChips(
        labels = listOf(stringResource(Res.string.progression_no_bass)) + noteNames,
        selected = chord.bass?.let { it + 1 } ?: 0,
        onSelected = { onChanged(chord.copy(bass = if (it == 0) null else it - 1)) },
    )
}

@Composable
private fun Heading(text: String) = Text(
    modifier = Modifier.fillMaxWidth(),
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
)
