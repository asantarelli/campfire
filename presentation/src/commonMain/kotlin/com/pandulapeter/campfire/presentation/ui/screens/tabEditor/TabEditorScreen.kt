/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.tabEditor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.components.only
import com.pandulapeter.campfire.presentation.ui.dialogs.DialogType
import com.pandulapeter.campfire.presentation.ui.instrument.instrumentLabel
import com.pandulapeter.campfire.presentation.ui.platform.LocalFilePicker

/**
 * The tablature editor: the score being written as tablature over the neck its notes are put on, with what is written with above
 * it and what hears it below. A wide window keeps the track's settings beside them; one without the height for all of it scrolls.
 */
@Composable
internal fun TabEditorScreen(
    modifier: Modifier = Modifier,
    viewModel: CampfireViewModel,
    contentPadding: PaddingValues,
) {
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val preferences = userPreferences ?: return
    val controller = viewModel.tabEditor
    val trackName = instrumentLabel(preferences.instrument)
    val strings = tabStringsOf(preferences)
    val template = remember(trackName, strings) { TabTemplate(trackName = trackName, strings = strings) }
    LaunchedEffect(template) { controller.start(template) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { controller.flushDraft() }
    val document = controller.document ?: return
    val player = rememberTabPlayer(editing = document.editing, controller = controller)
    val save = { if (!controller.save()) viewModel.dialogHost.showDialog(DialogType.TabDetails(isSaving = true)) }
    val focusRequester = remember { FocusRequester() }
    val visibleDialog by viewModel.dialogHost.visibleDialog.collectAsStateWithLifecycle()
    // Taken back as a sheet closes, so that the keyboard goes on writing.
    LaunchedEffect(visibleDialog) { if (visibleDialog == null) focusRequester.requestFocus() }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .tabEditorKeys(controller = controller, onPlay = { player?.toggle() }, onSave = { save() })
            .focusRequester(focusRequester)
            .focusable()
            // A press anywhere on the screen, a button's included, leaves the keys with the editor.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        if (event.type == PointerEventType.Release && viewModel.dialogHost.visibleDialog.value == null) focusRequester.requestFocus()
                    }
                }
            },
    ) {
        val isWide = maxWidth >= WIDE_EDITOR_WIDTH
        val padding = contentPadding.only(start = true, end = true, bottom = true, extraStart = 16.dp, extraEnd = 16.dp, extraBottom = 8.dp)
        Row(modifier = Modifier.fillMaxSize().padding(padding), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TabEditorPage(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                viewModel = viewModel,
                document = document,
                player = player,
                hasTrackPanel = isWide,
                onSave = { save() },
            )
            if (isWide) {
                TabTrackPanel(modifier = Modifier.width(TRACK_PANEL_WIDTH).verticalScroll(rememberScrollState()), viewModel = viewModel)
            }
        }
    }
}

/** The score and what is done with it, from the title to the play bar; the tablature takes the height left over. */
@Composable
private fun TabEditorPage(
    modifier: Modifier = Modifier,
    viewModel: CampfireViewModel,
    document: TabDocument,
    player: TabPlayer?,
    hasTrackPanel: Boolean,
    onSave: () -> Unit,
) = BoxWithConstraints(modifier = modifier) {
    val controller = viewModel.tabEditor
    val isNarrow = maxWidth < NARROW_PAGE_WIDTH
    val isScrolling = maxHeight < PINNED_PAGE_HEIGHT
    val filePicker = LocalFilePicker.current
    val songs by viewModel.libraryState.songsByFileName.collectAsStateWithLifecycle()
    val editableSongs = remember(songs) { songs.values.filter { it.isScore }.sortedBy { it.title.lowercase() } }
    Column(
        modifier = Modifier.fillMaxSize().then(if (isScrolling) Modifier.verticalScroll(rememberScrollState()) else Modifier),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TabEditorHeader(
            title = document.title,
            artist = document.artist,
            isDirty = document.isDirty,
            canUndo = document.editing.canUndo,
            canRedo = document.editing.canRedo,
            editableSongs = editableSongs,
            isNarrow = isNarrow,
            onDetails = { viewModel.dialogHost.showDialog(DialogType.TabDetails(isSaving = false)) },
            onNew = { controller.request(null) },
            onOpen = controller::request,
            onUndo = { controller.edit { it.undo() } },
            onRedo = { controller.edit { it.redo() } },
            onSave = onSave,
            onExportMidi = { controller.exportMidi(filePicker) },
            onTrack = if (hasTrackPanel) null else ({ viewModel.dialogHost.showDialog(DialogType.TabTrack) }),
            repeatButton = { TabRepeatMenu(editing = document.editing, controller = controller, isIcon = true) },
        )
        // Where the track's settings are beside the page the tracks are listed there; elsewhere a score of several has them here.
        AnimatedVisibility(visible = !hasTrackPanel && document.editing.score.tracks.size > 1) {
            TabTrackBar(editing = document.editing, controller = controller)
        }
        TabEditorTools(
            editing = document.editing,
            controller = controller,
            isNarrow = isNarrow,
            onChord = { viewModel.dialogHost.showDialog(DialogType.TabChord) },
            onWords = { viewModel.dialogHost.showDialog(DialogType.TabText) },
        )
        TabSheet(
            modifier = if (isScrolling) Modifier.height(SCROLLED_SHEET_HEIGHT) else Modifier.weight(1f),
            score = document.editing.score,
            trackIndex = document.editing.track,
            cursor = document.editing.cursor,
            heard = { player?.cursor },
            heardMeasure = if (player?.isPlaying == true) player.cursor?.measure else null,
            onSelected = { target -> controller.edit { it.at(target) } },
        )
        TabNeck(
            strings = document.editing.score.tracks[document.editing.track].strings.size,
            selectedString = document.editing.cursor.string,
            notes = document.editing.beat.notes,
            onNote = controller::toggleNote,
        )
        if (player != null) {
            TabPlayBar(player = player, controller = controller)
        }
    }
}

private val WIDE_EDITOR_WIDTH = 900.dp
private val NARROW_PAGE_WIDTH = 520.dp
private val TRACK_PANEL_WIDTH = 280.dp

/** Under this the tablature would be left less than a line of itself between the header, the tools, the neck, and the play bar. */
private val PINNED_PAGE_HEIGHT = 560.dp
private val SCROLLED_SHEET_HEIGHT = 160.dp
