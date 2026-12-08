/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.dialogs.score

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.data.model.preferences.UserPreferences
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.presentation.mapper.toChordNotation
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.chords.shownChordName

/**
 * A score with the controls over it, as its sheet and a setlist's page show it.
 *
 * @param background The color right behind the score, which the page fades into and the tablature's numbers mask their lines with.
 * @param isShown Whether this is the score being read: a page composed beside it is silent and still.
 * @param isTextBelow Whether the texts of its beats are words written under the staves.
 */
@Composable
internal fun ColumnScope.ScoreContent(
    viewModel: CampfireViewModel,
    score: Score,
    isTextBelow: Boolean,
    contentPadding: PaddingValues,
    listState: LazyListState,
    background: Color,
    isShown: Boolean,
) {
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val notation = (userPreferences?.chordSpelling ?: UserPreferences.ChordSpelling.Default).notation.toChordNotation()
    val noteNames = remember(notation) { listOf("C", "D", "E", "F", "G", "A", "B").map { shownChordName(it, notation) } }
    var track by remember(score) { mutableIntStateOf(score.firstReadableTrack()) }
    var showNotation by remember { mutableStateOf(true) }
    var showTab by remember { mutableStateOf(true) }
    var showRhythm by remember { mutableStateOf(true) }
    var space by remember { mutableIntStateOf(ScoreSizes.DEFAULT) }
    val showNoteNames = userPreferences?.areScoreNoteNamesShown == true
    val player = rememberScorePlayer(score = score, track = track)
    // The click a score plays at and its sound are its own, and stop as it leaves the screen: neither is ever left with nothing
    // on screen to stop it. Not on a page that was never shown, which would stop the click of the song being read.
    if (isShown) {
        DisposableEffect(player) {
            onDispose {
                viewModel.metronomeController.stopMetronome()
                player?.pause()
            }
        }
    }
    ScoreControls(
        score = score,
        track = track,
        showNotation = showNotation,
        showTab = showTab,
        showRhythm = showRhythm,
        showNoteNames = showNoteNames,
        space = space,
        onTrackSelected = { track = it },
        // One of the two staves is always shown: a page with neither has nothing on it.
        onNotationToggled = { if (!showNotation || showTab) showNotation = !showNotation },
        onTabToggled = { if (!showTab || showNotation) showTab = !showTab },
        onRhythmToggled = { showRhythm = !showRhythm },
        onNoteNamesToggled = {
            viewModel.preferencesController.setScoreNoteNamesShown(!showNoteNames)
            // A name needs a head it fits in: the score grows to the least size the letters read at.
            if (!showNoteNames && space < ScoreSizes.NOTE_NAMES_MIN) space = ScoreSizes.NOTE_NAMES_MIN
        },
        onSpaceChanged = { space = it },
    )
    ScorePlaybackBar(viewModel = viewModel, score = score, listState = listState, space = space, player = player, isShown = isShown)
    ScorePage(
        score = score,
        view = ScoreView(
            track = track,
            showNotation = showNotation,
            showTab = showTab,
            showRhythm = showRhythm,
            space = space,
            noteNames = noteNames.takeIf { showNoteNames && showNotation },
            isTextBelow = isTextBelow,
        ),
        contentPadding = contentPadding,
        listState = listState,
        player = player,
        background = background,
    )
}
