/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.importReport

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import com.pandulapeter.campfire.data.model.importing.ImportedFile
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.import_files
import com.pandulapeter.campfire.presentation.resources.import_review_confirm
import com.pandulapeter.campfire.presentation.resources.songs_new_song
import com.pandulapeter.campfire.screenshots.resourceText
import com.pandulapeter.campfire.screenshots.runAppTest
import com.pandulapeter.campfire.screenshots.tap
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
internal class ScoreInZipTest {

    @Test
    fun `a Guitar Pro file inside a zip is imported as the song that holds it`() = runAppTest(pickedFiles = listOf(zippedScore())) {
        tap(hasContentDescription(string(Res.string.songs_new_song)) and hasClickAction())
        tap(hasText(string(Res.string.import_files)) and hasAnyAncestor(isPopup()))
        val confirm = hasContentDescription(pluralString(Res.plurals.import_review_confirm, 1))
        waitUntil(timeoutMillis = 10_000L) { onAllNodes(confirm).fetchSemanticsNodes().isNotEmpty() }
        tap(confirm)
        waitForLibrary { songsFolder.listFiles().orEmpty().any { file: File -> "{meta: score-data " in file.readText() } }
    }

    /** A zip holding the Guitar Pro file a song of the test resources carries. */
    private fun zippedScore(): ImportedFile {
        val data = resourceText("songs/campfire_tests-a_riff.cho").lines()
            .filter { it.startsWith("{meta: score-data ") }
            .joinToString("") { it.removePrefix("{meta: score-data ").removeSuffix("}") }
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("scores/riff.gp5"))
            zip.write(Base64.getDecoder().decode(data))
            zip.closeEntry()
        }
        return ImportedFile(name = "scores.zip", bytes = archive.toByteArray())
    }
}
