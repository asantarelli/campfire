/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.settings

import androidx.compose.runtime.Composable
import com.pandulapeter.campfire.presentation.localization.pluralStringResource
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.backing_track_no_vlc
import com.pandulapeter.campfire.presentation.resources.ic_music_note
import com.pandulapeter.campfire.presentation.resources.ic_subtract
import com.pandulapeter.campfire.presentation.resources.settings_audio_folder
import com.pandulapeter.campfire.presentation.resources.settings_audio_folder_choose
import com.pandulapeter.campfire.presentation.resources.settings_audio_folder_count
import com.pandulapeter.campfire.presentation.resources.settings_audio_folder_description
import com.pandulapeter.campfire.presentation.resources.settings_audio_folder_remove
import com.pandulapeter.campfire.presentation.ui.backingTrack.rememberAudioFiles
import com.pandulapeter.campfire.presentation.ui.components.ActionListItem
import com.pandulapeter.campfire.presentation.ui.platform.rememberAudioFolderAccess
import com.pandulapeter.campfire.presentation.ui.platform.rememberBackingTrackPlayer
import com.pandulapeter.campfire.presentation.ui.settingsPage.SettingsSubsection
import org.jetbrains.compose.resources.painterResource

/** The folder of this device whose files the songs are played along with, shown only where the app plays audio files. */
@Composable
internal fun AudioFolderSettings(
    folder: String,
    onFolderChanged: (String) -> Unit,
) {
    val access = rememberAudioFolderAccess(onPicked = onFolderChanged) ?: return
    val player = rememberBackingTrackPlayer() ?: return
    val files = rememberAudioFiles(folder)
    SettingsSubsection(
        title = stringResource(Res.string.settings_audio_folder),
        description = stringResource(Res.string.settings_audio_folder_description),
    ) {
        ActionListItem(
            title = if (folder.isEmpty()) stringResource(Res.string.settings_audio_folder_choose) else access.nameOf(folder),
            description = when {
                folder.isEmpty() -> null
                !player.isAvailable -> stringResource(Res.string.backing_track_no_vlc)
                else -> pluralStringResource(Res.plurals.settings_audio_folder_count, files.size, files.size)
            },
            icon = painterResource(Res.drawable.ic_music_note),
            isEmphasized = false,
            onClick = access::pick,
        )
        if (folder.isNotEmpty()) {
            ActionListItem(
                title = stringResource(Res.string.settings_audio_folder_remove),
                icon = painterResource(Res.drawable.ic_subtract),
                isEmphasized = false,
                onClick = { onFolderChanged("") },
            )
        }
    }
}
