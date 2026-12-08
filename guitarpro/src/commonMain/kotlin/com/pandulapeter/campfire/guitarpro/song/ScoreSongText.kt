/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.song

import com.pandulapeter.campfire.guitarpro.gpif.GpifReader
import com.pandulapeter.campfire.guitarpro.midi.MidiReader
import com.pandulapeter.campfire.guitarpro.reader.GuitarProReader
import com.pandulapeter.campfire.guitarpro.writer.GuitarProWriter
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * A Guitar Pro score as a ChordPro song, which is how a library holds one: the file itself, in `{meta}` lines, under a title and an
 * artist the player can change like any song's. Every other ChordPro program keeps custom metadata and ignores it, and everything
 * the library does to a song file (naming, tags, export, sync) then works on a score with nothing of its own.
 *
 * ```
 * {title: Exercises}
 * {artist: Somebody}
 * {meta: score guitarpro}
 * {meta: score-data UEsDBBQ...}
 * ```
 *
 * The data is the file in Base64, a line to every [LINE_LENGTH] characters so that no line is long enough to trouble an editor.
 */
@OptIn(ExperimentalEncodingApi::class)
public object ScoreSongText {

    /** The `{meta}` key of the marker line, which says the song is a score; its value names the format. */
    public const val MARKER_NAME: String = "score"

    /** The `{meta}` key of every line of the file's data. */
    public const val DATA_NAME: String = "score-data"

    /** The `{meta}` key of the line that says the tablature editor wrote the score, which is what it may write over. */
    public const val EDITOR_NAME: String = "score-editor"

    private const val EDITOR_VERSION = "1"
    private const val FORMAT = "guitarpro"
    private const val LINE_LENGTH = 76

    /**
     * The song text holding the score of [bytes], titled by the file and credited to the artist it names, or [fallbackTitle] for a
     * title it names none; null where the bytes are not a score that can be read, which is not worth keeping.
     *
     * A Guitar Pro 3 to 5 file is held as it is. One of Guitar Pro 6 or later (see [GpifReader]) and a MIDI file (see [MidiReader])
     * are held as the Guitar Pro 5 file written from what was read of them, which is what every part of the app opens.
     */
    public fun of(bytes: ByteArray, fallbackTitle: String): String? {
        val (score, file) = try {
            when {
                GpifReader.reads(bytes) -> GpifReader.read(bytes).let { it to GuitarProWriter.write(it) }
                MidiReader.reads(bytes) -> MidiReader.read(bytes).let { it to GuitarProWriter.write(it) }
                else -> GuitarProReader.read(bytes) to bytes
            }
        } catch (_: Exception) {
            return null
        }
        return encode(title = score.title.ifBlank { fallbackTitle }, artist = score.artist, bytes = file)
    }

    /**
     * The song text of [bytes] under [title] and [artist], either of which may be blank, whatever the bytes are.
     *
     * @param isEditorMade whether the tablature editor wrote the score, see [isEditorMade].
     */
    public fun encode(title: String, artist: String, bytes: ByteArray, isEditorMade: Boolean = false): String {
        val cleanTitle = title.directiveText()
        val cleanArtist = artist.directiveText()
        return buildString {
            if (cleanTitle.isNotEmpty()) append("{title: ").append(cleanTitle).append("}\n")
            if (cleanArtist.isNotEmpty()) append("{artist: ").append(cleanArtist).append("}\n")
            append("{meta: ").append(MARKER_NAME).append(' ').append(FORMAT).append("}\n")
            if (isEditorMade) append("{meta: ").append(EDITOR_NAME).append(' ').append(EDITOR_VERSION).append("}\n")
            Base64.Default.encode(bytes).chunked(LINE_LENGTH).forEach { append("{meta: ").append(DATA_NAME).append(' ').append(it).append("}\n") }
        }
    }

    /**
     * [text] with its score, its title and its artist replaced by those of an editor-made score; every other line, such as the tags
     * the player gave the song, is kept after them.
     */
    public fun replacingScore(text: String, title: String, artist: String, bytes: ByteArray): String {
        val kept = text.lineSequence().filterNot { REPLACED_LINE.containsMatchIn(it) }.joinToString("\n").trim('\n', '\r')
        val written = encode(title = title, artist = artist, bytes = bytes, isEditorMade = true)
        return if (kept.isBlank()) written else written + kept + "\n"
    }

    private val REPLACED_LINE = Regex("""^\s*\{\s*(title|t|artist|meta[:\s]\s*(title|artist|score|score-data|score-editor)\b)\s*[:\s}]""")

    /** Whether the custom metadata of a song says the tablature editor wrote its score. */
    public fun isEditorMade(custom: Map<String, List<String>>): Boolean = isScore(custom) && !custom[EDITOR_NAME].isNullOrEmpty()

    /** The file a song text holds, from the custom metadata of its header (`ChordProMetadata.custom`); null for a song that holds none. */
    public fun bytesOf(custom: Map<String, List<String>>): ByteArray? {
        if (custom[MARKER_NAME].isNullOrEmpty()) return null
        val data = custom[DATA_NAME]?.joinToString("") { it.trim() }?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            Base64.Default.decode(data)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Whether the custom metadata of a song says it is a score. */
    public fun isScore(custom: Map<String, List<String>>): Boolean = !custom[MARKER_NAME].isNullOrEmpty()

    /** A value a directive can hold: on one line, and with nothing that would close the directive early. */
    private fun String.directiveText() = map { if (it == '{' || it == '}' || it.isISOControl()) ' ' else it }.joinToString("").trim()
}
