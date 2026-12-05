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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.presentation.ui.chords.LocalChordDiagramStyle
import com.pandulapeter.campfire.presentation.ui.practice.PracticeChordCell

/**
 * A chord of the tree with a [caption] under it: how long it is held, or why it is offered.
 *
 * @param chord Null for a silence.
 * @param playedStrings The strings of its diagram that are being played now.
 */
@Composable
internal fun ProgressionChordCard(
    modifier: Modifier = Modifier,
    chord: ProgressionChord?,
    chords: ProgressionChords,
    caption: String,
    silence: String,
    isMarked: Boolean = false,
    playedStrings: Set<Int> = emptySet(),
    scale: Float = CARD_SCALE,
    onClick: () -> Unit,
) = Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp),
) {
    CompositionLocalProvider(LocalChordDiagramStyle provides LocalChordDiagramStyle.current.copy(playedStrings = playedStrings)) {
        PracticeChordCell(
            name = chord?.let(chords::standardName) ?: silence,
            notation = chords.notation,
            tuning = chords.tuning,
            storedShapes = chords.storedShapes,
            isMarked = isMarked,
            scale = scale,
            onClick = onClick,
        )
    }
    if (caption.isNotEmpty()) {
        Text(
            text = caption,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val CARD_SCALE = 0.75f
