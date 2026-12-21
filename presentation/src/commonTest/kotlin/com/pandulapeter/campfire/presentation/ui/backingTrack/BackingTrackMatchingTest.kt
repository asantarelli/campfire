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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BackingTrackMatchingTest {

    private val files = listOf(
        AudioFile(name = "Atahualpa Yupanqui - Luna Tucumana.mp3", location = "1"),
        AudioFile(name = "Zamba de mi esperanza.mp3", location = "2"),
        AudioFile(name = "base-lenta.ogg", location = "3"),
        AudioFile(name = "los_chalchaleros-la_nochera.mp3", location = "4"),
    )

    private fun find(title: String, artist: String = "", declared: String? = null, songFileName: String = "song.cho") =
        findBackingTrack(files = files, declared = declared, title = title, artist = artist, songFileName = songFileName)

    private fun found(location: String) = BackingTrackMatch.Found(files.first { it.location == location })

    @Test
    fun `a file named artist and title is the song's whatever its case and accents`() {
        assertEquals(found("1"), find(title = "LUNA TUCUMANA", artist = "Atahualpa Yupanqui"))
    }

    @Test
    fun `a file of another artist is not taken for the song`() {
        assertNull(find(title = "Luna tucumana", artist = "Mercedes Sosa"))
    }

    @Test
    fun `a file named by the title alone is found`() {
        assertEquals(found("2"), find(title = "Zamba de mi Esperanza", artist = "Jorge Cafrune"))
    }

    @Test
    fun `a file named after the song's own file is found`() {
        assertEquals(found("4"), find(title = "La nochera (vivo)", songFileName = "los_chalchaleros-la_nochera.cho"))
    }

    @Test
    fun `the declared file wins over the name and needs no extension`() {
        assertEquals(found("3"), find(title = "Zamba de mi esperanza", declared = "BASE-LENTA.ogg"))
        assertEquals(found("3"), find(title = "Zamba de mi esperanza", declared = "base-lenta"))
    }

    @Test
    fun `a declared file the folder lacks is said instead of another one being played`() {
        assertEquals(BackingTrackMatch.Missing("otra.mp3"), find(title = "Zamba de mi esperanza", declared = "otra.mp3"))
    }
}
