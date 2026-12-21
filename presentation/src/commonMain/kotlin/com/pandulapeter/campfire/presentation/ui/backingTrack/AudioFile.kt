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

/** A file of the audio folder: the name songs are matched by, and the address the device's player opens it at. */
internal data class AudioFile(
    val name: String,
    val location: String,
)

/** Whether [name] is one of the audio formats the folder is listed for. */
internal fun isAudioFileName(name: String) = name.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS

private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac", "wma")
