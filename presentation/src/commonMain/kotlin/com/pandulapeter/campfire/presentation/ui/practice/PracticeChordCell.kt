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

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.chordpro.chords.ChordNotation
import com.pandulapeter.campfire.chordpro.model.ChordTuning
import com.pandulapeter.campfire.presentation.ui.chords.ChordLibraryCell
import com.pandulapeter.campfire.presentation.ui.chords.chordCellMinWidth
import com.pandulapeter.campfire.presentation.ui.chords.selectShape
import com.pandulapeter.campfire.presentation.ui.chords.shownChordName

/**
 * A chord of a practice screen with its diagram on the player's instrument, in the shape the songs draw it with; on an
 * instrument without diagrams, its name alone on a card.
 *
 * @param name The chord in the standard notation.
 * @param isMarked Whether it is framed in the accent color, as the chord looked at or heard is.
 */
@Composable
internal fun PracticeChordCell(
    modifier: Modifier = Modifier,
    name: String,
    notation: ChordNotation,
    tuning: ChordTuning?,
    storedShapes: Map<String, String>,
    isMarked: Boolean = false,
    scale: Float = 1f,
    onClick: () -> Unit,
) {
    val frame by animateColorAsState(if (isMarked) MaterialTheme.colorScheme.primary else Color.Transparent)
    Box(modifier = modifier.border(width = 3.dp, color = frame, shape = MaterialTheme.shapes.medium)) {
        val chord = remember(name, notation, tuning) { tuning?.let { practiceChord(name, notation, it) } }
        if (chord != null && tuning != null) {
            ChordLibraryCell(
                modifier = Modifier.width(chordCellMinWidth(tuning.instrument, scale)),
                chord = chord,
                tuning = tuning,
                selection = remember(chord, tuning, storedShapes) { selectShape(chord, tuning, storedShapes) },
                scale = scale,
                onClick = onClick,
            )
        } else {
            Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Text(
                    modifier = Modifier.width(NAME_WIDTH).padding(vertical = 20.dp, horizontal = 4.dp),
                    text = shownChordName(name, notation),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

private val NAME_WIDTH = 88.dp
