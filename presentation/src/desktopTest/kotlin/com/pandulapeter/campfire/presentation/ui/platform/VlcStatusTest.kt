/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VlcStatusTest {

    @Test
    fun `the state, length, position, and rate are read from the status`() {
        val status = parseVlcStatus("""{"state":"paused","time":3,"length":20,"position":0.155,"rate":0.75,"volume":256}""")

        assertEquals(VlcStatus(state = "paused", lengthSeconds = 20L, position = 0.155, rate = 0.75), status)
    }

    @Test
    fun `an answer that is not a status is no status`() {
        assertNull(parseVlcStatus("<html>401</html>"))
        assertNull(parseVlcStatus("""{"version":"3.0"}"""))
    }
}
