/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.dialogs.pickers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pandulapeter.campfire.data.model.library.LibraryFiles
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.song_audio_automatic
import com.pandulapeter.campfire.presentation.resources.song_audio_automatic_description
import com.pandulapeter.campfire.presentation.resources.song_audio_none
import com.pandulapeter.campfire.presentation.resources.song_audio_search
import com.pandulapeter.campfire.presentation.resources.song_audio_title
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.backingTrack.rememberAudioFiles
import com.pandulapeter.campfire.presentation.ui.components.RadioListItem
import com.pandulapeter.campfire.presentation.ui.components.SearchField
import com.pandulapeter.campfire.presentation.ui.components.checklist.rememberChecklistOrder
import com.pandulapeter.campfire.presentation.ui.dialogs.DialogType
import com.pandulapeter.campfire.presentation.ui.dialogs.songLabel
import com.pandulapeter.campfire.presentation.ui.dialogs.sheet.CampfireBottomSheet

/**
 * The files of the audio folder, to pick the one a song is played along with where its name does not say so. A choice is
 * written into the song (`{meta: audio}`) and closes the sheet; the first row takes it out again.
 */
@Composable
internal fun SongAudioPicker(
    viewModel: CampfireViewModel,
    dialog: DialogType.SongAudio,
) {
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val songs by viewModel.libraryState.songsByFileName.collectAsStateWithLifecycle()
    val declared = (songs[dialog.song.fileName] ?: dialog.song).audio
    val files = rememberAudioFiles(userPreferences?.audioFolder.orEmpty())
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(files, query) {
        val normalizedQuery = viewModel.songRenderer.normalizeForSearch(query)
        files.filter { normalizedQuery in viewModel.songRenderer.normalizeForSearch(it.name) }
    }
    val order = rememberChecklistOrder(emptySet(), query)
    val choose = { fileName: String? ->
        viewModel.songMetadataEditing.setSongAudio(songFileName = dialog.song.fileName, fileName = fileName)
        viewModel.dialogHost.dismissSheet(dialog)
    }
    CampfireBottomSheet(
        title = stringResource(Res.string.song_audio_title),
        subtitle = songLabel(dialog.song),
        onDismiss = { viewModel.dialogHost.dismissSheet(dialog) },
    ) { contentPadding ->
        SearchField(
            query = query,
            placeholder = stringResource(Res.string.song_audio_search),
            onQueryChange = { query = it },
        )
        PickerList(
            contentPadding = contentPadding,
            refreshKey = query,
            contents = matches,
            checklistLayout = remember(matches, order) { order.layout(matches) { it.location } },
            noResultsText = if (matches.isEmpty()) stringResource(Res.string.song_audio_none) else null,
        ) { _ ->
            item(key = "automatic") {
                RadioListItem(
                    title = stringResource(Res.string.song_audio_automatic),
                    description = stringResource(Res.string.song_audio_automatic_description),
                    isSelected = declared == null,
                    onSelected = { choose(null) },
                )
            }
            items(count = matches.size, key = { matches[it].location }) { index ->
                val file = matches[index]
                RadioListItem(
                    title = file.name,
                    isSelected = declared != null && LibraryFiles.identityKey(declared) == LibraryFiles.identityKey(file.name),
                    onSelected = { choose(file.name) },
                )
            }
        }
    }
}
