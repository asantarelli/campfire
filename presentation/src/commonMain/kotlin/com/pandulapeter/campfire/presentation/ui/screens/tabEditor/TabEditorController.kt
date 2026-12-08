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

import com.pandulapeter.campfire.guitarpro.model.Score
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pandulapeter.campfire.data.model.library.ExportedFile
import com.pandulapeter.campfire.data.model.library.LibraryFiles
import com.pandulapeter.campfire.data.model.song.SongContent
import com.pandulapeter.campfire.domain.api.songs.CreateSongFromTextUseCase
import com.pandulapeter.campfire.domain.api.songs.GetSongContentUseCase
import com.pandulapeter.campfire.domain.api.songs.GetTabDraftUseCase
import com.pandulapeter.campfire.domain.api.songs.SaveSongContentUseCase
import com.pandulapeter.campfire.domain.api.songs.SaveTabDraftUseCase
import com.pandulapeter.campfire.guitarpro.editing.EditCursor
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.guitarpro.midi.MidiWriter
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.playback.DrumRhythm
import com.pandulapeter.campfire.presentation.ui.dialogs.DialogType
import com.pandulapeter.campfire.presentation.ui.messages.Message
import com.pandulapeter.campfire.presentation.ui.messages.MessageSink
import com.pandulapeter.campfire.presentation.ui.platform.FilePicker
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The tablature editor: the score being written, its saving into the library as a song, and the draft that keeps what is not saved
 * while the app is away. Nothing is written into the library before [save].
 */
internal class TabEditorController(
    private val scope: CoroutineScope,
    private val getSongContent: GetSongContentUseCase,
    private val createSongFromText: CreateSongFromTextUseCase,
    private val saveSongContent: SaveSongContentUseCase,
    private val getTabDraft: GetTabDraftUseCase,
    private val saveTabDraft: SaveTabDraftUseCase,
    private val messageSink: MessageSink,
    private val showDialog: (DialogType) -> Unit,
    private val draftDelayMillis: Long,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {

    /** Null until [start] has looked for a draft. */
    var document by mutableStateOf<TabDocument?>(null)
        private set

    /** How the score is played, kept here since a player of its own is made for every change of the score. */
    var speedPercent by mutableStateOf(100)
    var isClickEnabled by mutableStateOf(false)
    var isMeasureLooped by mutableStateOf(false)
    var rhythm by mutableStateOf<DrumRhythm?>(null)

    /** The tracks silenced and those heard alone: how the score is listened to, which is not saved with it. */
    var mutedTracks by mutableStateOf(emptySet<Int>())
        private set
    var soloTracks by mutableStateOf(emptySet<Int>())
        private set

    private var template: TabTemplate? = null
    private var isDraftRead = false
    private val restoring = Mutex()
    private var draftJob: Job? = null
    private var typed: TypedDigit? = null

    /** Puts a score on the screen: the draft where there is one, and otherwise a new one strung as [template] says. */
    fun start(template: TabTemplate) {
        this.template = template
        scope.launch {
            restore()
            val shown = document
            if (shown == null || (shown.isUntouched && shown.editing.score.tracks.first().strings != template.strings)) {
                document = blankTabDocument(template)
            }
        }
    }

    private suspend fun restore() = restoring.withLock {
        if (isDraftRead) return@withLock
        val draft = getTabDraft()
        if (draft != null && document == null) {
            document = tabDocumentOf(text = draft.text, fileName = draft.fileName.ifEmpty { null })
        }
        isDraftRead = true
    }

    fun edit(change: (ScoreEditing) -> ScoreEditing) {
        val shown = document ?: return
        val editing = change(shown.editing)
        if (editing === shown.editing) return
        document = shown.copy(editing = editing)
        if (editing.score != shown.editing.score) keepDraft()
    }

    /** The figure of the beat under the cursor, its dot kept unless [isDotted] says otherwise. */
    fun figure(value: Int, isDotted: Boolean? = null) = edit { editing ->
        editing.lasting(Duration(value = value, isDotted = isDotted ?: editing.beat.duration.isDotted))
    }

    /** The next shorter figure for a positive [direction], the next longer for a negative one. */
    fun stepFigure(direction: Int) {
        val value = document?.editing?.beat?.duration?.value ?: return
        FIGURE_VALUES.getOrNull(FIGURE_VALUES.indexOf(value) + direction)?.let { figure(it) }
    }

    fun toggleDot() {
        val duration = document?.editing?.beat?.duration ?: return
        figure(duration.value, isDotted = !duration.isDotted)
    }

    /** A digit typed for a fret: one typed soon after another on the same note makes a fret of two digits, where there is such. */
    fun typeDigit(digit: Int) {
        val cursor = document?.editing?.cursor ?: return
        val before = typed?.takeIf { it.cursor == cursor && it.at.elapsedNow() < SECOND_DIGIT_WINDOW }
        val joined = before?.let { it.fret * 10 + digit }?.takeIf { it <= ScoreEditing.MAX_FRET }
        val fret = joined ?: digit
        edit { it.write(fret) }
        typed = if (joined == null) TypedDigit(cursor, fret, timeSource.markNow()) else null
    }

    /** Writes [fret] on [string] of the beat under the cursor, or takes it away where it is already there. */
    fun toggleNote(string: Int, fret: Int) = edit { editing ->
        val there = editing.at(editing.cursor.copy(string = string))
        if (there.beat.notes.any { it.string == string && it.fret == fret }) there.erase() else there.write(fret)
    }

    fun toggleMute(track: Int) {
        mutedTracks = if (track in mutedTracks) mutedTracks - track else mutedTracks + track
    }

    fun toggleSolo(track: Int) {
        soloTracks = if (track in soloTracks) soloTracks - track else soloTracks + track
    }

    fun selectTrack(index: Int) = edit { it.onTrack(index) }

    /** A silent track of [strings] called [name], numbered where another is. */
    fun addTrack(name: String, strings: List<Int>) = edit { editing ->
        editing.addTrack(freeTrackName(name, editing.score.tracks.map { it.name }), strings)
    }

    fun removeTrack() {
        val removed = document?.editing?.track ?: return
        val count = document?.editing?.score?.tracks?.size
        edit { it.removeTrack() }
        if (document?.editing?.score?.tracks?.size != count) {
            mutedTracks = withoutTrack(mutedTracks, removed)
            soloTracks = withoutTrack(soloTracks, removed)
        }
    }

    fun details(title: String, artist: String) {
        val shown = document ?: return
        if (shown.title == title && shown.artist == artist) return
        document = shown.copy(title = title, artist = artist)
        keepDraft()
    }

    /**
     * Puts the song [fileName], or a new score where it is null, in the editor. A score with changes that are not saved is only
     * left once the player says so, see [replace].
     */
    fun request(fileName: String?) {
        scope.launch {
            restore()
            val shown = document
            when {
                shown != null && fileName != null && shown.fileName == fileName -> Unit
                shown != null && shown.isDirty -> showDialog(DialogType.TabDiscard(fileName))
                else -> replaceNow(fileName)
            }
        }
    }

    /** Puts [score], made somewhere else and saved nowhere yet, in the editor, asking first as [request] does. */
    fun bring(score: Score) {
        scope.launch {
            restore()
            if (document?.isDirty == true) showDialog(DialogType.TabDiscard(fileName = null, brought = score)) else show(broughtDocument(score))
        }
    }

    /** [request] or [bring] without the question, which the player has answered. */
    fun replace(fileName: String?, brought: Score? = null) {
        scope.launch { if (brought == null) replaceNow(fileName) else show(broughtDocument(brought)) }
    }

    private suspend fun replaceNow(fileName: String?) {
        if (fileName == null) {
            show(template?.let(::blankTabDocument) ?: return)
        } else {
            val text = getSongContent(fileName)?.text
            val opened = text?.let { tabDocumentOf(text = it, fileName = fileName) }
            if (opened != null) {
                show(opened.copy(saved = opened.content))
            } else {
                show(text?.let(::tabCopyOf) ?: return messageSink.sendMessage(Message.ScoreUnreadable))
                messageSink.sendMessage(Message.TabCopy)
            }
        }
    }

    private fun broughtDocument(score: Score) = TabDocument(editing = ScoreEditing(score))

    /** Another score in the editor, with every track of it heard. */
    private fun show(shown: TabDocument) {
        document = shown
        mutedTracks = emptySet()
        soloTracks = emptySet()
        keepDraft()
    }

    /** Saves the score as a song, over the one it came from. False, with nothing written, for a score that has no title yet. */
    fun save(): Boolean {
        val shown = document ?: return true
        if (shown.title.isBlank()) return false
        val content = shown.content
        messageSink.launchLibraryChange {
            val existing = shown.fileName?.let { getSongContent(it) }
            val fileName = if (existing == null) {
                createSongFromText(tabSongText(content)).fileName
            } else {
                val written = saveSongContent(
                    content = SongContent(fileName = existing.fileName, text = tabSongText(content, previous = existing.text)),
                    expectedText = existing.text,
                )
                if (!written) return@launchLibraryChange messageSink.sendMessage(Message.OperationFailed)
                existing.fileName
            }
            // What was changed while the song was being written is still to be saved.
            document = document?.copy(fileName = fileName, saved = content)
            keepDraft()
            messageSink.sendMessage(Message.TabSaved)
        }
        return true
    }

    /** Offers the score on the screen, saved or not, as a MIDI file. */
    fun exportMidi(filePicker: FilePicker) {
        val shown = document ?: return
        scope.launch {
            try {
                val file = ExportedFile(
                    name = LibraryFiles.songBaseName(title = shown.title, artist = shown.artist) + ".mid",
                    mimeType = MIDI_MIME_TYPE,
                    bytes = MidiWriter.write(shown.editing.score.copy(title = shown.title)),
                )
                if (filePicker.saveFile(file)) messageSink.sendMessage(Message.SongExported)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                println("Could not export the MIDI file: ${exception::class.simpleName}")
                messageSink.sendMessage(Message.ExportFailed)
            }
        }
    }

    /** Writes the draft now, as the app goes out of sight. */
    fun flushDraft() {
        if (draftJob?.isActive != true) return
        draftJob?.cancel()
        draftJob = scope.launch { writeDraft() }
    }

    private fun keepDraft() {
        draftJob?.cancel()
        draftJob = scope.launch {
            delay(draftDelayMillis.milliseconds)
            writeDraft()
        }
    }

    private suspend fun writeDraft() {
        val shown = document ?: return
        try {
            saveTabDraft(if (shown.isDirty) SongContent(fileName = shown.fileName.orEmpty(), text = tabSongText(shown.content)) else null)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            println("The tablature draft could not be written: ${exception::class.simpleName}")
        }
    }

    private class TypedDigit(val cursor: EditCursor, val fret: Int, val at: TimeMark)

    companion object {
        /** The figures offered, from the longest. */
        val FIGURE_VALUES = listOf(1, 2, 4, 8, 16, 32)
        private val SECOND_DIGIT_WINDOW = 900.milliseconds
        private const val MIDI_MIME_TYPE = "audio/midi"
    }
}
