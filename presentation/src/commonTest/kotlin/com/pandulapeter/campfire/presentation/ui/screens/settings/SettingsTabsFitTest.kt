/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.settings

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsTabsFitTest {

    @Test
    fun `short names take the least width of a tab`() {
        assertTrue(settingsTabsFit(List(5) { 20.dp }, 450.dp))
        assertFalse(settingsTabsFit(List(5) { 20.dp }, 449.dp))
    }

    @Test
    fun `a long name widens its tab past the least`() {
        assertTrue(settingsTabsFit(listOf(100.dp, 20.dp), 222.dp))
        assertFalse(settingsTabsFit(listOf(100.dp, 20.dp), 221.dp))
    }
}
