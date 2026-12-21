/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.chordpro.edit

import com.pandulapeter.campfire.chordpro.syntax.ChordProDirectives
import com.pandulapeter.campfire.chordpro.syntax.ChordProHeaderLayout
import com.pandulapeter.campfire.chordpro.syntax.ChordProLines
import com.pandulapeter.campfire.chordpro.syntax.ChordProMetaItems

/**
 * The audio file a song is played along with, `{meta: audio name.mp3}`: a file name and never a path, since every device keeps
 * its audio in a folder of its own. ChordPro has no directive for it, so any other program keeps it as custom metadata.
 */
public object ChordProAudio {

    /** The file name the custom metadata of a song declares (`ChordProMetadata.custom`), or null where it declares none. */
    public fun of(custom: Map<String, List<String>>): String? = custom.entries
        .firstOrNull { it.key.equals(ChordProMetaItems.AUDIO_NAME, ignoreCase = true) }
        ?.value
        ?.firstOrNull { it.isNotBlank() }

    /**
     * Makes [fileName] the song's audio: the first audio line the file has is rewritten in place and every other one dropped, or
     * a new one is written into the header. A null or blank [fileName] removes them all. Braces and line breaks, which would end
     * the directive early, are dropped from the name.
     */
    public fun set(text: String, fileName: String?): String {
        val name = fileName?.filterNot { it == '{' || it == '}' || it == '\n' || it == '\r' }?.trim()?.takeIf { it.isNotEmpty() }
        val newLine = name?.let { "{meta: ${ChordProMetaItems.AUDIO_NAME} $it}" }
        val lines = ChordProLines.splitLines(text)
        val kept = mutableListOf<String>()
        var hasWritten = false
        lines.forEach { line ->
            if (!line.isAudio()) {
                kept += line
            } else if (newLine != null && !hasWritten) {
                kept += newLine
                hasWritten = true
            }
        }
        if (newLine != null && !hasWritten) {
            kept.add(ChordProHeaderLayout.metadataInsertionIndex(kept, ChordProMetaItems.AUDIO_NAME), newLine)
        }
        return if (kept == lines) text else ChordProLines.joinLines(kept, text)
    }

    private fun String.isAudio() = ChordProDirectives.matchDirective(trim())?.let(ChordProMetaItems::isAudioMeta) == true
}
