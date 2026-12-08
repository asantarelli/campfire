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

import com.pandulapeter.campfire.data.model.song.Song
import com.pandulapeter.campfire.data.model.song.SongContent
import com.pandulapeter.campfire.domain.api.songs.CreateSongFromTextUseCase
import com.pandulapeter.campfire.domain.api.songs.GetTabDraftUseCase
import com.pandulapeter.campfire.domain.api.songs.SaveTabDraftUseCase
import com.pandulapeter.campfire.guitarpro.song.ScoreSongText
import com.pandulapeter.campfire.guitarpro.writer.GuitarProWriter
import com.pandulapeter.campfire.presentation.ui.dialogs.DialogType
import com.pandulapeter.campfire.presentation.ui.messages.Message
import com.pandulapeter.campfire.presentation.ui.messages.MessageSink
import com.pandulapeter.campfire.presentation.ui.state.songText.FakeSongFiles
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

class TabEditorControllerTest {

    private val files = FakeSongFiles()
    private var draft: SongContent? = null
    private val dialogs = mutableListOf<DialogType>()
    private val time = TestTimeSource()
    private lateinit var messageSink: MessageSink

    private fun TestScope.controller(): TabEditorController {
        messageSink = MessageSink(this)
        return TabEditorController(
            scope = this,
            getSongContent = files,
            createSongFromText = object : CreateSongFromTextUseCase {
                override suspend fun invoke(text: String): Song {
                    files.files[NEW_FILE] = text
                    return song(NEW_FILE)
                }
            },
            saveSongContent = files,
            getTabDraft = object : GetTabDraftUseCase {
                override suspend fun invoke() = draft
            },
            saveTabDraft = object : SaveTabDraftUseCase {
                override suspend fun invoke(draft: SongContent?) {
                    this@TabEditorControllerTest.draft = draft
                }
            },
            messageSink = messageSink,
            showDialog = { dialogs += it },
            draftDelayMillis = 100,
            timeSource = time,
        )
    }

    private fun TestScope.started(): TabEditorController {
        val controller = controller()
        controller.start(GUITAR)
        advanceUntilIdle()
        return controller
    }

    private fun TabEditorController.frets() = document?.editing?.beat?.notes?.map { it.fret }

    @Test
    fun `a score is not saved before it has a title`() = runTest {
        val controller = started()
        controller.typeDigit(3)
        assertFalse(controller.save())
        advanceUntilIdle()
        assertTrue(files.files.isEmpty())
    }

    @Test
    fun `a saved score is a song the editor opens again, and the next save writes over it keeping its other lines`() = runTest {
        val controller = started()
        controller.typeDigit(3)
        controller.details(title = "Mine", artist = "Me")
        assertTrue(controller.save())
        advanceUntilIdle()
        assertEquals(false, controller.document?.isDirty)
        assertNull(draft)
        assertEquals(Message.TabSaved, messageSink.messageQueue.value.last().value)

        files.files[NEW_FILE] = files.files.getValue(NEW_FILE) + "{meta: tags practice}\n"
        controller.edit { it.down().write(2) }
        controller.save()
        advanceUntilIdle()
        assertTrue("{meta: tags practice}" in files.files.getValue(NEW_FILE))
        val reopened = assertNotNull(tabDocumentOf(files.files.getValue(NEW_FILE), NEW_FILE))
        assertEquals("Mine", reopened.title)
        assertEquals(controller.document?.editing?.score?.tracks, reopened.editing.score.tracks)
    }

    @Test
    fun `what is not saved is kept as a draft that the next start puts back`() = runTest {
        started().typeDigit(5)
        advanceUntilIdle()
        assertNotNull(draft)

        val next = started()
        assertEquals(listOf(5), next.frets())
        assertEquals(true, next.document?.isDirty)
    }

    @Test
    fun `a score with unsaved changes is only left once the player says so`() = runTest {
        val controller = started()
        controller.typeDigit(5)
        controller.request(null)
        advanceUntilIdle()
        assertEquals(listOf<DialogType>(DialogType.TabDiscard(null)), dialogs)
        assertEquals(listOf(5), controller.frets())

        controller.replace(null)
        advanceUntilIdle()
        assertEquals(emptyList(), controller.frets())
        assertNull(draft)
    }

    @Test
    fun `an imported score that cannot be read is not opened`() = runTest {
        files.files["imported.cho"] = ScoreSongText.encode(title = "Theirs", artist = "", bytes = byteArrayOf(1))
        val controller = started()
        controller.request("imported.cho")
        advanceUntilIdle()
        assertNull(controller.document?.fileName)
        assertEquals(Message.ScoreUnreadable, messageSink.messageQueue.value.last().value)
    }

    @Test
    fun `an imported score opens as a copy, which is saved as a song of its own`() = runTest {
        val score = blankTabDocument(GUITAR).editing.write(7).score
        val imported = ScoreSongText.encode(title = "Theirs", artist = "Them", bytes = GuitarProWriter.write(score))
        files.files["imported.cho"] = imported
        val controller = started()
        controller.request("imported.cho")
        advanceUntilIdle()
        assertEquals(Message.TabCopy, messageSink.messageQueue.value.last().value)
        assertNull(controller.document?.fileName)
        assertEquals("Theirs", controller.document?.title)
        assertEquals(listOf(7), controller.frets())

        assertTrue(controller.save())
        advanceUntilIdle()
        assertEquals(imported, files.files.getValue("imported.cho"))
        assertEquals(listOf(7), tabDocumentOf(files.files.getValue(NEW_FILE), NEW_FILE)?.editing?.beat?.notes?.map { it.fret })
    }

    @Test
    fun `two digits typed one after the other make one fret, and a late one a fret of its own`() = runTest {
        val controller = started()
        controller.typeDigit(1)
        controller.typeDigit(2)
        assertEquals(listOf(12), controller.frets())
        controller.typeDigit(1)
        time += 2_000.milliseconds
        controller.typeDigit(7)
        assertEquals(listOf(7), controller.frets())
        controller.typeDigit(9)
        assertEquals(listOf(9), controller.frets())
    }

    @Test
    fun `a tap on the note already there takes it away`() = runTest {
        val controller = started()
        controller.toggleNote(string = 2, fret = 3)
        assertEquals(listOf(3), controller.frets())
        controller.toggleNote(string = 2, fret = 3)
        assertEquals(emptyList(), controller.frets())
    }

    @Test
    fun `a score nobody has touched takes the strings of the instrument picked`() = runTest {
        val controller = started()
        controller.start(TabTemplate(trackName = "Bass", strings = listOf(43, 38, 33, 28)))
        advanceUntilIdle()
        assertEquals(4, controller.document?.editing?.score?.tracks?.first()?.strings?.size)
        controller.typeDigit(1)
        controller.start(GUITAR)
        advanceUntilIdle()
        assertEquals(4, controller.document?.editing?.score?.tracks?.first()?.strings?.size)
    }

    @Test
    fun `a track added is written in, and its marks leave with it`() = runTest {
        val controller = started()
        controller.addTrack("Guitar", GUITAR.strings)
        assertEquals(listOf("Guitar", "Guitar 2"), controller.document?.editing?.score?.tracks?.map { it.name })
        controller.toggleMute(1)
        controller.removeTrack()
        assertEquals(emptySet(), controller.mutedTracks)
        assertEquals(1, controller.document?.editing?.score?.tracks?.size)
    }

    @Test
    fun `a score brought from another tool takes the place of unsaved work only once the player says so`() = runTest {
        val controller = started()
        val brought = blankTabDocument(TabTemplate(trackName = "Brought", strings = GUITAR.strings)).editing.score
        controller.typeDigit(5)
        controller.bring(brought)
        advanceUntilIdle()
        assertEquals(listOf(5), controller.frets())

        controller.replace(fileName = null, brought = brought)
        advanceUntilIdle()
        assertEquals("Brought", controller.document?.editing?.score?.tracks?.first()?.name)
        assertEquals(true, controller.document?.isDirty)
        assertNotNull(draft)
    }

    private fun song(fileName: String) = Song(
        fileName = fileName,
        title = "Mine",
        artist = "Me",
        key = null,
        transpose = 0,
        tags = emptyList(),
        languages = emptyList(),
        coverArtUrl = null,
        hasChords = false,
        canUpdateFileName = false,
        lastModified = 0,
        size = 0,
    )

    private companion object {
        const val NEW_FILE = "me-mine.cho"
        val GUITAR = TabTemplate(trackName = "Guitar", strings = listOf(64, 59, 55, 50, 45, 40))
    }
}
