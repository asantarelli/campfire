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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_edit
import com.pandulapeter.campfire.presentation.resources.tab_editor_edit
import com.pandulapeter.campfire.data.model.preferences.UserPreferences
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.reader.GuitarProException.Reason
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.mapper.toChordNotation
import com.pandulapeter.campfire.presentation.resources.score_error_corrupt
import com.pandulapeter.campfire.presentation.resources.score_error_not_guitar_pro
import com.pandulapeter.campfire.presentation.resources.score_error_unexpected_end
import com.pandulapeter.campfire.presentation.resources.score_error_unsupported
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.chords.shownChordName
import com.pandulapeter.campfire.presentation.ui.dialogs.DialogType
import com.pandulapeter.campfire.presentation.ui.dialogs.sheet.CampfireBottomSheet
import org.jetbrains.compose.resources.painterResource

/**
 * The staff and the tablature of the Guitar Pro score a song holds, read as the sheet opens: the sheet is a viewer, which sends a
 * score the tablature editor wrote back to it and changes none. It is as wide as the window lets it be (a score is read in lines, and a longer line is a smaller
 * page of them), and a file that cannot be read says why in place of the score.
 */
@Composable
internal fun ScoreSheet(
    viewModel: CampfireViewModel,
    dialog: DialogType.GuitarProScore,
) {
    val reading = remember(dialog.bytes) { readScore(dialog.bytes) }
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    // Only what the editor wrote opens in it: writing over an imported score would lose what the editor does not keep.
    val isEditable = dialog.song.isEditableScore && userPreferences?.isTabEditorEnabled != false && userPreferences?.isPerformanceModeEnabled != true
    CampfireBottomSheet(
        title = dialog.song.title,
        subtitle = dialog.song.artist,
        sheetMaxWidth = SCORE_SHEET_MAX_WIDTH,
        actions = if (isEditable) {
            { close ->
                IconButton(
                    onClick = {
                        close()
                        viewModel.openInTabEditor(dialog.song.fileName)
                    },
                ) {
                    Icon(painter = painterResource(Res.drawable.ic_edit), contentDescription = stringResource(Res.string.tab_editor_edit))
                }
            }
        } else {
            null
        },
        onDismiss = { viewModel.dialogHost.dismissSheet(dialog) },
    ) { contentPadding ->
        when (reading) {
            is ScoreReading.Read -> ScoreContent(viewModel = viewModel, score = reading.score, contentPadding = contentPadding)
            is ScoreReading.Failed -> Text(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                text = stringResource(reading.reason.message()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ColumnScope.ScoreContent(
    viewModel: CampfireViewModel,
    score: Score,
    contentPadding: PaddingValues,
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
    val listState = rememberLazyListState()
    val player = rememberScorePlayer(score = score, track = track)
    // The click a score plays at is its own, and stops with the sheet: a click is never left with nothing on screen to stop it.
    DisposableEffect(Unit) { onDispose { viewModel.metronomeController.stopMetronome() } }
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
    ScorePlaybackBar(viewModel = viewModel, score = score, listState = listState, space = space, player = player)
    ScorePage(
        score = score,
        view = ScoreView(
            track = track,
            showNotation = showNotation,
            showTab = showTab,
            showRhythm = showRhythm,
            space = space,
            noteNames = noteNames.takeIf { showNoteNames && showNotation },
        ),
        contentPadding = contentPadding,
        listState = listState,
        player = player,
    )
}

private fun Reason.message() = when (this) {
    Reason.NOT_GUITAR_PRO -> Res.string.score_error_not_guitar_pro
    Reason.UNSUPPORTED_VERSION -> Res.string.score_error_unsupported
    Reason.UNEXPECTED_END -> Res.string.score_error_unexpected_end
    Reason.CORRUPT -> Res.string.score_error_corrupt
}

private val SCORE_SHEET_MAX_WIDTH = 10_000.dp
