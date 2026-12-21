/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.platform

import androidx.compose.runtime.Composable
import com.pandulapeter.campfire.presentation.ui.backingTrack.AudioFile

/** The folder of the device the audio files are in, which is read and never written. */
internal interface AudioFolderAccess {

    /** The audio files of [folder] and of the folders in it, sorted by name; empty where it cannot be read. */
    suspend fun list(folder: String): List<AudioFile>

    /** What [folder] is called where it is shown. */
    fun nameOf(folder: String): String

    /** Asks for a folder with the system's own picker, and hands the chosen one to the callback the access was built with. */
    fun pick()
}

/** The access to an audio folder, or null on a platform the app plays no audio files on. */
@Composable
internal expect fun rememberAudioFolderAccess(onPicked: (String) -> Unit): AudioFolderAccess?
