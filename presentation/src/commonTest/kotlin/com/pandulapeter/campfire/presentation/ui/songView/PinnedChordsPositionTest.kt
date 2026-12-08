/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.songView

import com.pandulapeter.campfire.data.model.preferences.UserPreferences.PinnedChordsPosition
import kotlin.test.Test
import kotlin.test.assertEquals

class PinnedChordsPositionTest {

    @Test
    fun `pinned chords are a strip across the top where they are not pinned at the side`() {
        assertEquals(PinnedChordsPosition.TOP, shown(PinnedChordsPosition.RIGHT))
        assertEquals(PinnedChordsPosition.TOP, shown(PinnedChordsPosition.TOP))
        assertEquals(PinnedChordsPosition.IN_SONG, shown(PinnedChordsPosition.IN_SONG))
    }

    @Test
    fun `a short window has them at the side, since it has no height for the strip`() {
        assertEquals(PinnedChordsPosition.RIGHT, shown(PinnedChordsPosition.TOP, isShortWindow = true))
        assertEquals(PinnedChordsPosition.IN_SONG, shown(PinnedChordsPosition.IN_SONG, isShortWindow = true))
    }

    @Test
    fun `where they can be at the side they stand where the player chose`() {
        PinnedChordsPosition.entries.forEach { assertEquals(it, shown(it, canPinAtSide = true, isShortWindow = true)) }
    }

    private fun shown(chosen: PinnedChordsPosition, canPinAtSide: Boolean = false, isShortWindow: Boolean = false) =
        pinnedChordsPositionShown(chosen = chosen, canPinAtSide = canPinAtSide, isShortWindow = isShortWindow)
}
