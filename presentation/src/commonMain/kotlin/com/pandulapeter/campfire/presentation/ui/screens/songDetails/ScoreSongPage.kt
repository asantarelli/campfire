/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.songDetails

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.chordpro.ChordProParser
import com.pandulapeter.campfire.guitarpro.song.ScoreSongText
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.score_unreadable
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.components.DelayedLoadingIndicator
import com.pandulapeter.campfire.presentation.ui.dialogs.score.ScoreContent
import com.pandulapeter.campfire.presentation.ui.dialogs.score.ScoreReading
import com.pandulapeter.campfire.presentation.ui.dialogs.score.message
import com.pandulapeter.campfire.presentation.ui.dialogs.score.readScore
import com.pandulapeter.campfire.presentation.ui.platform.rememberExternalPlayerControl

/**
 * The page of a song that holds a score, in a pager of songs: the score and its controls, read out of the song's text.
 *
 * @param isShown Whether this is the page being read.
 */
@Composable
internal fun ScoreSongPage(
    viewModel: CampfireViewModel,
    text: String?,
    hasFailed: Boolean,
    isShown: Boolean,
    listState: LazyListState,
    contentPadding: PaddingValues,
) {
    val metadata = remember(text) { text?.let { ChordProParser.parseMetadata(it).custom } }
    val bytes = remember(metadata) { metadata?.let(ScoreSongText::bytesOf) }
    val reading = remember(bytes) { bytes?.let(::readScore) }
    val layoutDirection = LocalLayoutDirection.current
    // The buttons of the player the musician plays along with stand at the end of the screen, which the score then leaves to them.
    val buttonStrip = if (rememberExternalPlayerControl() == null) 0.dp else STEP_BUTTON_SIZE + PAGE_HORIZONTAL_PADDING
    val sides = Modifier.fillMaxSize().padding(
        start = contentPadding.calculateStartPadding(layoutDirection),
        end = contentPadding.calculateEndPadding(layoutDirection) + buttonStrip,
    )
    when (reading) {
        is ScoreReading.Read -> Column(modifier = sides) {
            ScoreContent(
                viewModel = viewModel,
                score = reading.score,
                isTextBelow = metadata?.let(ScoreSongText::isEditorMade) == true,
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                listState = listState,
                background = MaterialTheme.colorScheme.surface,
                isShown = isShown,
            )
        }
        else -> Box(modifier = sides, contentAlignment = Alignment.Center) {
            val message = when {
                reading is ScoreReading.Failed -> reading.reason.message()
                text != null || hasFailed -> Res.string.score_unreadable
                else -> null
            }
            if (message == null) {
                DelayedLoadingIndicator()
            } else {
                Text(
                    modifier = Modifier.padding(16.dp),
                    text = stringResource(message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** One press of a step key or pedal on a score, most of what is on screen, so that every line of it can be reached that way. */
internal suspend fun LazyListState.stepScore(direction: Int) {
    animateScrollBy(layoutInfo.viewportSize.height * SCORE_STEP_FRACTION * direction)
}

private const val SCORE_STEP_FRACTION = 0.8f // Of the height of the score's viewport, which keeps a line in sight.
