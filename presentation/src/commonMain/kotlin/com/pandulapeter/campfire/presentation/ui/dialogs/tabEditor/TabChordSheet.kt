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

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import com.pandulapeter.campfire.presentation.resources.tab_editor_chord
import com.pandulapeter.campfire.presentation.resources.tab_editor_chord_hint
import com.pandulapeter.campfire.presentation.resources.tab_editor_chord_name
import com.pandulapeter.campfire.presentation.ui.CampfireViewModel
import com.pandulapeter.campfire.presentation.ui.dialogs.DialogType
import com.pandulapeter.campfire.presentation.ui.dialogs.sheet.BottomSheetConfirmButton
import com.pandulapeter.campfire.presentation.ui.dialogs.sheet.TextFieldBottomSheet
import com.pandulapeter.campfire.presentation.ui.dialogs.sheet.rememberFirstFieldFocusRequester

/** The name of the chord written over the beat of the cursor; left empty, there is none. */
@Composable
internal fun TabChordSheet(viewModel: CampfireViewModel) {
    val document = viewModel.tabEditor.document ?: return
    var name by rememberSaveable { mutableStateOf(document.editing.beat.chord.orEmpty()) }
    val confirm = { close: () -> Unit ->
        viewModel.tabEditor.edit { it.chord(name) }
        close()
    }
    val focusRequester = rememberFirstFieldFocusRequester()
    TextFieldBottomSheet(
        onDismissRequest = { viewModel.dialogHost.dismissSheet(DialogType.TabChord) },
        title = stringResource(Res.string.tab_editor_chord),
        text = { contentPadding ->
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth().padding(contentPadding).padding(bottom = 16.dp).focusRequester(focusRequester),
                value = name,
                onValueChange = { name = it.take(MAX_CHORD_NAME) },
                label = { Text(stringResource(Res.string.tab_editor_chord_name)) },
                supportingText = { Text(stringResource(Res.string.tab_editor_chord_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { confirm { close() } }),
            )
        },
        confirmButton = { close -> BottomSheetConfirmButton(onClick = { confirm(close) }) { Text(stringResource(Res.string.done)) } },
    )
}

private const val MAX_CHORD_NAME = 20
