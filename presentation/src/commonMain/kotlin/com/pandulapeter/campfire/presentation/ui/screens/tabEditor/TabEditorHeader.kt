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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.data.model.song.Song
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.ic_add
import com.pandulapeter.campfire.presentation.resources.ic_export
import com.pandulapeter.campfire.presentation.resources.ic_more
import com.pandulapeter.campfire.presentation.resources.ic_redo
import com.pandulapeter.campfire.presentation.resources.ic_save
import com.pandulapeter.campfire.presentation.resources.ic_songs
import com.pandulapeter.campfire.presentation.resources.ic_tune
import com.pandulapeter.campfire.presentation.resources.ic_undo
import com.pandulapeter.campfire.presentation.resources.save
import com.pandulapeter.campfire.presentation.resources.song_editor_menu_more
import com.pandulapeter.campfire.presentation.resources.song_editor_redo
import com.pandulapeter.campfire.presentation.resources.song_editor_undo
import com.pandulapeter.campfire.presentation.resources.tab_editor_details
import com.pandulapeter.campfire.presentation.resources.tab_editor_export_midi
import com.pandulapeter.campfire.presentation.resources.tab_editor_new
import com.pandulapeter.campfire.presentation.resources.tab_editor_nothing_to_open
import com.pandulapeter.campfire.presentation.resources.tab_editor_open
import com.pandulapeter.campfire.presentation.resources.tab_editor_track
import com.pandulapeter.campfire.presentation.resources.tab_editor_unsaved
import com.pandulapeter.campfire.presentation.resources.tab_editor_untitled
import com.pandulapeter.campfire.presentation.ui.components.menu.OverflowMenu
import org.jetbrains.compose.resources.painterResource

/**
 * The line over the score: its title and artist, which a tap changes, and what is done with the whole of it. A narrow window keeps
 * Repeat, Undo and Save beside the title and the rest in a menu.
 *
 * @param repeatButton The repeat signs, which a wide window has among its tools.
 * @param onTrack Opens the track's settings, null where they are on the screen already.
 */
@Composable
internal fun TabEditorHeader(
    modifier: Modifier = Modifier,
    title: String,
    artist: String,
    isDirty: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    editableSongs: List<Song>,
    isNarrow: Boolean,
    onDetails: () -> Unit,
    onNew: () -> Unit,
    onOpen: (fileName: String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onExportMidi: () -> Unit,
    onTrack: (() -> Unit)?,
    repeatButton: @Composable () -> Unit,
) = Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    ScoreName(
        modifier = Modifier.weight(1f),
        title = title,
        artist = artist,
        isDirty = isDirty,
        onClick = onDetails,
    )
    if (!isNarrow) {
        IconButton(onClick = onNew) {
            Icon(painter = painterResource(Res.drawable.ic_add), contentDescription = stringResource(Res.string.tab_editor_new))
        }
        OverflowMenu(
            button = { open ->
                IconButton(onClick = open) {
                    Icon(painter = painterResource(Res.drawable.ic_songs), contentDescription = stringResource(Res.string.tab_editor_open))
                }
            },
        ) { select -> SongsToOpen(editableSongs) { song -> select { onOpen(song.fileName) } } }
        IconButton(onClick = onExportMidi) {
            Icon(painter = painterResource(Res.drawable.ic_export), contentDescription = stringResource(Res.string.tab_editor_export_midi))
        }
    }
    if (isNarrow) repeatButton()
    IconButton(onClick = onUndo, enabled = canUndo) {
        Icon(painter = painterResource(Res.drawable.ic_undo), contentDescription = stringResource(Res.string.song_editor_undo))
    }
    if (isNarrow) {
        MoreMenu(
            canRedo = canRedo,
            editableSongs = editableSongs,
            onNew = onNew,
            onOpen = onOpen,
            onRedo = onRedo,
            onExportMidi = onExportMidi,
            onTrack = onTrack,
        )
    } else {
        IconButton(onClick = onRedo, enabled = canRedo) {
            Icon(painter = painterResource(Res.drawable.ic_redo), contentDescription = stringResource(Res.string.song_editor_redo))
        }
        if (onTrack != null) {
            IconButton(onClick = onTrack) {
                Icon(painter = painterResource(Res.drawable.ic_tune), contentDescription = stringResource(Res.string.tab_editor_track))
            }
        }
    }
    FilledIconButton(onClick = onSave) {
        Icon(painter = painterResource(Res.drawable.ic_save), contentDescription = stringResource(Res.string.save))
    }
}

@Composable
private fun ScoreName(
    modifier: Modifier = Modifier,
    title: String,
    artist: String,
    isDirty: Boolean,
    onClick: () -> Unit,
) = Column(
    modifier = modifier
        .clickable(onClickLabel = stringResource(Res.string.tab_editor_details), role = Role.Button, onClick = onClick)
        .padding(vertical = 4.dp),
) {
    Text(
        text = title.ifBlank { stringResource(Res.string.tab_editor_untitled) },
        style = MaterialTheme.typography.titleLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    val unsaved = if (isDirty) stringResource(Res.string.tab_editor_unsaved) else ""
    Text(
        text = listOf(artist, unsaved).filter { it.isNotBlank() }.joinToString(" · "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** What a narrow window has no room for beside the title. */
@Composable
private fun MoreMenu(
    canRedo: Boolean,
    editableSongs: List<Song>,
    onNew: () -> Unit,
    onOpen: (fileName: String) -> Unit,
    onRedo: () -> Unit,
    onExportMidi: () -> Unit,
    onTrack: (() -> Unit)?,
) = OverflowMenu(
    button = { open ->
        IconButton(onClick = open) {
            Icon(painter = painterResource(Res.drawable.ic_more), contentDescription = stringResource(Res.string.song_editor_menu_more))
        }
    },
) { select ->
    DropdownMenuItem(
        text = { Text(stringResource(Res.string.song_editor_redo)) },
        leadingIcon = { Icon(painter = painterResource(Res.drawable.ic_redo), contentDescription = null) },
        enabled = canRedo,
        onClick = { select(onRedo) },
    )
    DropdownMenuItem(
        text = { Text(stringResource(Res.string.tab_editor_new)) },
        leadingIcon = { Icon(painter = painterResource(Res.drawable.ic_add), contentDescription = null) },
        onClick = { select(onNew) },
    )
    if (onTrack != null) {
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.tab_editor_track)) },
            leadingIcon = { Icon(painter = painterResource(Res.drawable.ic_tune), contentDescription = null) },
            onClick = { select(onTrack) },
        )
    }
    DropdownMenuItem(
        text = { Text(stringResource(Res.string.tab_editor_export_midi)) },
        leadingIcon = { Icon(painter = painterResource(Res.drawable.ic_export), contentDescription = null) },
        onClick = { select(onExportMidi) },
    )
    HorizontalDivider()
    SongsToOpen(editableSongs) { song -> select { onOpen(song.fileName) } }
}

/** The songs of the library that hold a score, under the heading that opens one. */
@Composable
private fun SongsToOpen(songs: List<Song>, onSelected: (Song) -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                text = stringResource(if (songs.isEmpty()) Res.string.tab_editor_nothing_to_open else Res.string.tab_editor_open),
                style = MaterialTheme.typography.titleSmall,
            )
        },
        enabled = false,
        onClick = {},
    )
    songs.forEach { song ->
        DropdownMenuItem(
            text = { Text(text = song.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(painter = painterResource(Res.drawable.ic_songs), contentDescription = null) },
            onClick = { onSelected(song) },
        )
    }
}
