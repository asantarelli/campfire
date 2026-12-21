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

import com.pandulapeter.campfire.data.model.library.LibraryFiles

/** What the audio folder has for a song. */
internal sealed interface BackingTrackMatch {

    data class Found(val file: AudioFile) : BackingTrackMatch

    /** The song names a file ([declared]) the folder does not have, which is said rather than answered with another one. */
    data class Missing(val declared: String) : BackingTrackMatch
}

/**
 * The audio of a song. The file it declares ([declared], `{meta: audio}`) comes first, its extension optional. A song that
 * declares none takes the file named `Artist - Title`, else the one named after the song's own file, else the one named by the
 * title alone; names are compared the way song files are named ([LibraryFiles.normalizedName]), so case, accents and punctuation
 * do not matter. Null where the song declares nothing and nothing is named after it.
 */
internal fun findBackingTrack(
    files: List<AudioFile>,
    declared: String?,
    title: String,
    artist: String,
    songFileName: String,
): BackingTrackMatch? {
    if (declared != null) {
        val exact = files.firstOrNull { LibraryFiles.identityKey(it.name) == LibraryFiles.identityKey(declared) }
        val stem = LibraryFiles.identityKey(declared)
        return (exact ?: files.firstOrNull { LibraryFiles.identityKey(it.name.withoutAudioExtension()) == stem })
            ?.let(BackingTrackMatch::Found)
            ?: BackingTrackMatch.Missing(declared)
    }
    val expected = LibraryFiles.songBaseName(title = title, artist = artist)
    val songStem = LibraryFiles.identityKey(songFileName.substringBeforeLast('.'))
    val titleOnly = LibraryFiles.normalizedName(title)
    val match = files.firstOrNull { file -> artist.isNotBlank() && file.artistAndTitleName() == expected }
        ?: files.firstOrNull { LibraryFiles.identityKey(it.name.withoutAudioExtension()) == songStem }
        ?: files.firstOrNull { LibraryFiles.normalizedName(it.name.withoutAudioExtension()) == titleOnly }
    return match?.let(BackingTrackMatch::Found)
}

/** `Artist - Title.mp3` as the name a song of that artist and title is filed under, null where it is not written that way. */
private fun AudioFile.artistAndTitleName(): String? {
    val parts = name.withoutAudioExtension().split(ARTIST_TITLE_DASH, limit = 2)
    return parts.takeIf { it.size == 2 }?.let { (artist, title) -> LibraryFiles.songBaseName(title = title, artist = artist) }
}

private fun String.withoutAudioExtension() = if (isAudioFileName(this)) substringBeforeLast('.') else this

/** A dash with a space on either side, so that a hyphenated name stays whole. */
private val ARTIST_TITLE_DASH = Regex(" +[-–—] +")
