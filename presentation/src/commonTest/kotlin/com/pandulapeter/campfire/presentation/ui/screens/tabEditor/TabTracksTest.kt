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

import kotlin.test.Test
import kotlin.test.assertEquals

class TabTracksTest {

    @Test
    fun `a solo is heard alone, and without one every track that is not muted`() {
        assertEquals(listOf(0, 1, 2), heardTracks(count = 3, muted = emptySet(), soloed = emptySet()))
        assertEquals(listOf(0, 2), heardTracks(count = 3, muted = setOf(1), soloed = emptySet()))
        assertEquals(listOf(1), heardTracks(count = 3, muted = setOf(1), soloed = setOf(1)))
        assertEquals(emptyList(), heardTracks(count = 1, muted = setOf(0), soloed = setOf(7)).filter { it != 0 })
    }

    @Test
    fun `the marks follow their tracks as one is removed`() {
        assertEquals(setOf(0, 1), withoutTrack(setOf(0, 1, 2), removed = 1))
        assertEquals(setOf(1), withoutTrack(setOf(2), removed = 0))
    }

    @Test
    fun `a name taken is numbered`() {
        assertEquals("Bass", freeTrackName("Bass", listOf("Guitar")))
        assertEquals("Bass 3", freeTrackName("Bass", listOf("Bass", "Bass 2")))
    }
}
