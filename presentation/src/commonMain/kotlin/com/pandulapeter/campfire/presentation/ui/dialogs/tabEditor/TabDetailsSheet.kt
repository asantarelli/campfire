/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.dialogs.tabEditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.done
import com.pandulapeter.campfire.presentation.resources.save
import com.pandulapeter.campfire.presentation.resources.songs_new_song_artist
import com.pandulapeter.campfire.presentation.resources.songs_new_song_title
import com.pandulapeter.campfire.presentation.resources.tab_editor_details
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.dialogs.DialogType
import com.pandulapeter.campfire.presentation.ui.dialogs.sheet.BottomSheetConfirmButton
import com.pandulapeter.campfire.presentation.ui.dialogs.sheet.TextFieldBottomSheet
import com.pandulapeter.campfire.presentation.ui.dialogs.sheet.rememberFirstFieldFocusRequester

/** The title and the artist of the score being written. A score is named before its first save, which this then makes. */
@Composable
internal fun TabDetailsSheet(
    viewModel: CampfireViewModel,
    dialog: DialogType.TabDetails,
) {
    val document = viewModel.tabEditor.document ?: return
    var title by rememberSaveable { mutableStateOf(document.title) }
    var artist by rememberSaveable { mutableStateOf(document.artist) }
    val canConfirm = !dialog.isSaving || title.isNotBlank()
    val confirm = { close: () -> Unit ->
        if (canConfirm) {
            viewModel.tabEditor.details(title = title.trim(), artist = artist.trim())
            if (dialog.isSaving) viewModel.tabEditor.save()
            close()
        }
    }
    val focusRequester = rememberFirstFieldFocusRequester()
    TextFieldBottomSheet(
        onDismissRequest = { viewModel.dialogHost.dismissSheet(dialog) },
        title = stringResource(Res.string.tab_editor_details),
        text = { contentPadding ->
            val closeSheet = { close() }
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(contentPadding).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(Res.string.songs_new_song_title)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text(stringResource(Res.string.songs_new_song_artist)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { confirm(closeSheet) }),
                )
            }
        },
        confirmButton = { close ->
            BottomSheetConfirmButton(onClick = { confirm(close) }, enabled = canConfirm) {
                Text(stringResource(if (dialog.isSaving) Res.string.save else Res.string.done))
            }
        },
    )
}
