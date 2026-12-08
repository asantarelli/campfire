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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.pandulapeter.campfire.data.model.importing.ImportedFile
import com.pandulapeter.campfire.data.model.library.ExportedFile
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.close
import com.pandulapeter.campfire.presentation.resources.done
import com.pandulapeter.campfire.presentation.resources.import_files
import com.pandulapeter.campfire.presentation.resources.import_review_confirm
import com.pandulapeter.campfire.presentation.resources.instrument_bass
import com.pandulapeter.campfire.presentation.resources.instrument_guitar
import com.pandulapeter.campfire.presentation.resources.progression_generate
import com.pandulapeter.campfire.presentation.resources.progression_random
import com.pandulapeter.campfire.presentation.resources.progression_style_pop
import com.pandulapeter.campfire.presentation.resources.progression_to_tab
import com.pandulapeter.campfire.presentation.resources.progression_to_tab_bass
import com.pandulapeter.campfire.presentation.resources.save
import com.pandulapeter.campfire.presentation.resources.song_editor_menu_more
import com.pandulapeter.campfire.presentation.resources.songs_new_song
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums
import com.pandulapeter.campfire.presentation.resources.tab_editor_drums_rock
import com.pandulapeter.campfire.presentation.resources.tab_editor_edit
import com.pandulapeter.campfire.presentation.resources.tab_editor_export_midi
import com.pandulapeter.campfire.presentation.resources.tab_editor_lyrics
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat_close
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat_open
import com.pandulapeter.campfire.presentation.resources.tab_editor_repeat_open_remove
import com.pandulapeter.campfire.presentation.resources.tab_editor_saved
import com.pandulapeter.campfire.presentation.resources.tab_editor_sound_piano
import com.pandulapeter.campfire.presentation.resources.tab_editor_sound_steel
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique
import com.pandulapeter.campfire.presentation.resources.tab_editor_technique_vibrato
import com.pandulapeter.campfire.presentation.resources.tab_editor_track
import com.pandulapeter.campfire.screenshots.TestWindow
import com.pandulapeter.campfire.screenshots.openProgression
import com.pandulapeter.campfire.screenshots.openTabEditor
import com.pandulapeter.campfire.screenshots.runAppTest
import com.pandulapeter.campfire.screenshots.tap
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
internal class TabEditorScreenTest {

    @Test
    fun `a note put on the neck is saved as a song of the library once it is named`() = runAppTest {
        openTabEditor()
        onNode(hasTestTag("tabSheet")).assertIsDisplayed()
        onNode(hasTestTag("tabNeck")).performScrollTo().performTouchInput { click(Offset(x = 100f, y = 30f)) }
        waitForIdle()
        tap(hasContentDescription(string(Res.string.save)) and hasClickAction())
        onAllNodes(hasSetTextAction())[0].performTextInput(TITLE)
        waitForIdle()
        tap(hasText(string(Res.string.save)) and hasClickAction())
        waitForLibrary { savedScores().any { TITLE in it.readText() } }
        waitUntil { onAllNodes(hasText(string(Res.string.tab_editor_saved))).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `a song of the progression tree is brought into the editor with a bass track and saved`() = runAppTest {
        openProgression()
        tap(hasText(string(Res.string.progression_random)) and hasClickAction())
        tap(hasText(string(Res.string.progression_style_pop)) and hasClickAction())
        tap(hasText(string(Res.string.progression_generate)) and hasClickAction())
        tap(hasText(string(Res.string.progression_to_tab)) and hasClickAction())
        tap(hasText(string(Res.string.progression_to_tab_bass)) and hasClickAction())
        onNode(hasTestTag("tabSheet")).assertIsDisplayed()
        tap(hasText(string(Res.string.instrument_guitar)) and hasClickAction())
        tap(hasText(string(Res.string.instrument_bass)) and hasClickAction())
        tap(hasContentDescription(string(Res.string.save)) and hasClickAction())
        onAllNodes(hasSetTextAction())[0].performTextInput(TITLE)
        waitForIdle()
        tap(hasText(string(Res.string.save)) and hasClickAction())
        waitForLibrary { savedScores().any { TITLE in it.readText() } }
    }

    @Test
    fun `the neck and the play bar are on a phone held on its side`() = runAppTest(window = TestWindow.PHONE_ON_ITS_SIDE) {
        openTabEditor()
        onNode(hasTestTag("tabSheet")).assertIsDisplayed()
        onNode(hasTestTag("tabNeck")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `the repeat signs are behind a button of their own in the header on a phone`() = runAppTest(window = TestWindow.PHONE) {
        openTabEditor()
        tap(hasContentDescription(string(Res.string.tab_editor_repeat)) and hasClickAction())
        tap(hasText(string(Res.string.tab_editor_repeat_open)) and hasClickAction())
        tap(hasContentDescription(string(Res.string.tab_editor_repeat)) and hasClickAction())
        onNode(hasText(string(Res.string.tab_editor_repeat_open_remove))).assertIsDisplayed()
        tap(hasText(string(Res.string.tab_editor_repeat_close, 2)) and hasClickAction())
    }

    @Test
    fun `how a note is played and the words of its beat are set from the technique menu on a phone`() = runAppTest(window = TestWindow.PHONE) {
        openTabEditor()
        onNode(hasTestTag("tabNeck")).performTouchInput { click(Offset(x = 100f, y = 30f)) }
        waitForIdle()
        val menu = hasText(string(Res.string.tab_editor_technique)) and hasClickAction()
        val vibrato = hasText(string(Res.string.tab_editor_technique_vibrato)) and hasClickAction()
        tap(menu)
        onNode(vibrato).assertIsNotSelected()
        tap(vibrato)
        tap(menu)
        onNode(vibrato).assertIsSelected()
        tap(hasText(string(Res.string.tab_editor_lyrics)) and hasClickAction())
        onNode(hasSetTextAction()).performTextInput(TITLE)
        waitForIdle()
        tap(hasText(string(Res.string.done)) and hasClickAction())
        tap(menu)
        tap(hasText(string(Res.string.tab_editor_lyrics)) and hasClickAction())
        onNode(hasSetTextAction()).assertTextContains(TITLE)
    }

    @Test
    fun `the sound of the track and the drums are chosen and the score is exported as MIDI on a phone`() {
        val exported = CopyOnWriteArrayList<ExportedFile>()
        runAppTest(window = TestWindow.PHONE, onFileSaved = { exported += it }) {
            openTabEditor()
            onNode(hasTestTag("tabNeck")).performTouchInput { click(Offset(x = 100f, y = 30f)) }
            waitForIdle()
            onNode(hasText(string(Res.string.tab_editor_drums)) and hasClickAction()).performScrollTo().performClick()
            waitForIdle()
            tap(hasText(string(Res.string.tab_editor_drums_rock)) and hasClickAction())
            onNode(hasText(string(Res.string.tab_editor_drums_rock)) and hasClickAction()).assertIsDisplayed()
            val more = hasContentDescription(string(Res.string.song_editor_menu_more)) and hasClickAction()
            onNode(more).performScrollTo().performClick()
            waitForIdle()
            tap(hasText(string(Res.string.tab_editor_track)) and hasClickAction())
            onNode(hasText(string(Res.string.tab_editor_sound_steel)) and hasClickAction()).performScrollTo().performClick()
            waitForIdle()
            tap(hasText(string(Res.string.tab_editor_sound_piano)) and hasClickAction())
            onNode(hasText(string(Res.string.tab_editor_sound_piano)) and hasClickAction()).assertIsDisplayed()
            tap(hasContentDescription(string(Res.string.close)) and hasClickAction())
            onNode(more).performScrollTo().performClick()
            waitForIdle()
            tap(hasText(string(Res.string.tab_editor_export_midi)) and hasClickAction())
            waitUntil { exported.isNotEmpty() }
            assertEquals("MThd", exported.single().bytes.decodeToString(0, 4))
            assertTrue(exported.single().name.endsWith(".mid"))
        }
    }

    @Test
    fun `a saved tablature travels in a zip and can still be edited where it arrives`() {
        var saved = ""
        runAppTest {
            openTabEditor()
            onNode(hasTestTag("tabNeck")).performScrollTo().performTouchInput { click(Offset(x = 100f, y = 30f)) }
            waitForIdle()
            tap(hasContentDescription(string(Res.string.save)) and hasClickAction())
            onAllNodes(hasSetTextAction())[0].performTextInput(TITLE)
            waitForIdle()
            tap(hasText(string(Res.string.save)) and hasClickAction())
            waitForLibrary { savedScores().any { TITLE in it.readText() } }
            saved = savedScores().single().readText()
        }
        val archive = ByteArrayOutputStream().also { bytes ->
            ZipOutputStream(bytes).use { zip ->
                zip.putNextEntry(ZipEntry("songs/riff.cho"))
                zip.write(saved.encodeToByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        runAppTest(pickedFiles = listOf(ImportedFile(name = "library.zip", bytes = archive))) {
            tap(hasContentDescription(string(Res.string.songs_new_song)) and hasClickAction())
            tap(hasText(string(Res.string.import_files)) and hasAnyAncestor(isPopup()))
            val confirm = hasContentDescription(pluralString(Res.plurals.import_review_confirm, 1))
            waitUntil(timeoutMillis = IMPORT_TIMEOUT_MILLIS) { onAllNodes(confirm).fetchSemanticsNodes().isNotEmpty() }
            tap(confirm)
            waitForLibrary { savedScores().singleOrNull()?.readText() == saved }
            waitUntil(timeoutMillis = IMPORT_TIMEOUT_MILLIS) { onAllNodes(hasText(TITLE)).fetchSemanticsNodes().isNotEmpty() }
            tap(hasText(TITLE))
            tap(hasContentDescription(string(Res.string.tab_editor_edit)))
            onNode(hasTestTag("tabSheet")).assertIsDisplayed()
        }
    }

    private fun com.pandulapeter.campfire.screenshots.AppTestScope.savedScores(): List<File> =
        songsFolder.listFiles().orEmpty().filter { "{meta: score-editor" in it.readText() }

    private companion object {
        const val TITLE = "My first riff"
        const val IMPORT_TIMEOUT_MILLIS = 10_000L
    }
}
