/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.tabEditor

import com.pandulapeter.campfire.chordpro.ChordProParser
import com.pandulapeter.campfire.guitarpro.editing.NewScore
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.guitarpro.editing.writable
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.reader.GuitarProReader
import com.pandulapeter.campfire.guitarpro.song.ScoreSongText
import com.pandulapeter.campfire.guitarpro.writer.GuitarProWriter

/** What a saved score holds, which is what says whether anything changed since. */
internal data class TabContent(val score: Score, val title: String, val artist: String)

/**
 * The score open in the tablature editor.
 *
 * @property fileName The song of the library it was opened from or saved as, null for one that has never been saved.
 * @property saved What that song holds, or what a new score started as; null where it is not known, as for a restored draft.
 */
internal data class TabDocument(
    val editing: ScoreEditing,
    val title: String = "",
    val artist: String = "",
    val fileName: String? = null,
    val saved: TabContent? = null,
) {

    val content get() = TabContent(score = editing.score, title = title, artist = artist)

    val isDirty get() = content != saved

    /** A score nobody has touched, which another instrument or a score to open may take the place of without asking. */
    val isUntouched get() = fileName == null && !isDirty && !editing.canUndo
}

/** What a new score is strung with. */
internal data class TabTemplate(val trackName: String, val strings: List<Int>)

/** A score of one silent measure, written in quarters until another figure is picked, with nothing to undo. */
internal fun blankTabDocument(template: TabTemplate): TabDocument {
    val quarters = ScoreEditing(NewScore.of(template.trackName, template.strings)).lasting(Duration(QUARTER)).score
    return TabDocument(editing = ScoreEditing(quarters)).let { it.copy(saved = it.content) }
}

private const val QUARTER = 4

/** The song text of [content], written over [previous] where there is a song to keep the other lines of. */
internal fun tabSongText(content: TabContent, previous: String? = null): String {
    val bytes = GuitarProWriter.write(content.score.copy(title = content.title.trim(), artist = content.artist.trim()))
    return if (previous == null) {
        ScoreSongText.encode(title = content.title, artist = content.artist, bytes = bytes, isEditorMade = true)
    } else {
        ScoreSongText.replacingScore(text = previous, title = content.title, artist = content.artist, bytes = bytes)
    }
}

/**
 * The document a song text holds, as saved as [fileName]; null unless the editor wrote its score and it reads back. An imported
 * score is only ever opened as a copy, see [tabCopyOf]: writing over one would lose what the editor does not keep.
 */
internal fun tabDocumentOf(text: String, fileName: String?): TabDocument? {
    val metadata = ChordProParser.parseMetadata(text)
    if (!ScoreSongText.isEditorMade(metadata.custom)) return null
    val bytes = ScoreSongText.bytesOf(metadata.custom) ?: return null
    val score = try {
        GuitarProReader.read(bytes)
    } catch (_: Exception) {
        return null
    }
    val isWritable = score.headers.isNotEmpty() && score.tracks.isNotEmpty() &&
        score.tracks.all { track -> track.measures.all { !it.voices.firstOrNull().isNullOrEmpty() } }
    if (!isWritable) return null
    return TabDocument(
        editing = ScoreEditing(score),
        title = metadata.title.orEmpty(),
        artist = metadata.artist.orEmpty(),
        fileName = fileName,
    )
}

/**
 * A copy of the imported score a song text holds, saved nowhere yet, so that saving it makes a new song; null for a song the
 * editor wrote, which [tabDocumentOf] opens, and for one whose score cannot be read.
 */
internal fun tabCopyOf(text: String): TabDocument? {
    val metadata = ChordProParser.parseMetadata(text)
    if (ScoreSongText.isEditorMade(metadata.custom)) return null
    val bytes = ScoreSongText.bytesOf(metadata.custom) ?: return null
    val score = try {
        GuitarProReader.read(bytes).takeIf { it.headers.isNotEmpty() && it.tracks.isNotEmpty() }?.writable() ?: return null
    } catch (_: Exception) {
        return null
    }
    val firstWithStrings = score.tracks.indexOfFirst { !it.isPercussion }.coerceAtLeast(0)
    return TabDocument(
        editing = ScoreEditing(score).onTrack(firstWithStrings),
        title = metadata.title.orEmpty(),
        artist = metadata.artist.orEmpty(),
    )
}
