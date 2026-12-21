/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.backingTrack

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pandulapeter.campfire.data.model.song.Song
import com.pandulapeter.campfire.presentation.ui.platform.rememberAudioFolderAccess

/**
 * The audio files of [folder], none for an empty one, listed again whenever the app comes back to the front, which is when
 * files may have been copied in. The last listing is kept, so that a screen opened again has it on its first frame.
 */
@Composable
internal fun rememberAudioFiles(folder: String): List<AudioFile> {
    val access = rememberAudioFolderAccess(onPicked = {}) ?: return emptyList()
    var files by remember(folder) { mutableStateOf(lastListings[folder].orEmpty()) }
    var resumeCount by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeCount++ }
    LaunchedEffect(folder, resumeCount) {
        if (folder.isNotEmpty()) files = access.list(folder).also { lastListings[folder] = it }
    }
    return files
}

/** What [folder] has for [song], null where there is no song, no folder, or nothing for it. */
@Composable
internal fun rememberBackingTrack(folder: String, song: Song?): BackingTrackMatch? {
    val files = rememberAudioFiles(folder)
    return remember(files, song?.fileName, song?.title, song?.artist, song?.audio) {
        song?.takeIf { files.isNotEmpty() }?.let {
            findBackingTrack(files = files, declared = it.audio, title = it.title, artist = it.artist, songFileName = it.fileName)
        }
    }
}

private val lastListings = mutableMapOf<String, List<AudioFile>>()
