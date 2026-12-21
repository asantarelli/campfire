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

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.backing_track_play
import com.pandulapeter.campfire.presentation.resources.song_audio_choose
import com.pandulapeter.campfire.presentation.resources.songs_actions
import com.pandulapeter.campfire.screenshots.HOUSE_OF_THE_RISING_SUN
import com.pandulapeter.campfire.screenshots.openSong
import com.pandulapeter.campfire.screenshots.runAppTest
import com.pandulapeter.campfire.screenshots.tap
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
internal class BackingTrackTest {

    @Test
    fun `a song shows the bar of its audio, and the file picked from its menu is written into it`() {
        val folder = createTempDirectory("audio").toFile()
        try {
            // Never played here, so what is in them does not matter.
            File(folder, "Traditional American - House of the Rising Sun.mp3").writeBytes(ByteArray(1))
            File(folder, OTHER_TRACK).writeBytes(ByteArray(1))
            runAppTest(audioFolder = folder) {
                openSong()
                waitUntil(timeoutMillis = LISTING_TIMEOUT_MILLIS) {
                    onAllNodes(hasContentDescription(string(Res.string.backing_track_play))).fetchSemanticsNodes().isNotEmpty()
                }
                tap(hasContentDescription(string(Res.string.songs_actions)))
                tap(hasText(string(Res.string.song_audio_choose)) and hasClickAction())
                tap(hasText(OTHER_TRACK) and hasClickAction())
                waitForLibrary { "{meta: audio $OTHER_TRACK}" in File(songsFolder, HOUSE_OF_THE_RISING_SUN).readText() }
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    private companion object {
        const val OTHER_TRACK = "Otra pista en La menor.mp3"
        const val LISTING_TIMEOUT_MILLIS = 10_000L
    }
}
