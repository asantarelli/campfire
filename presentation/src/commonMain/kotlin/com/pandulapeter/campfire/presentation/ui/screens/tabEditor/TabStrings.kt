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

import com.pandulapeter.campfire.data.model.preferences.UserPreferences
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.presentation.ui.instrument.instrumentTuning

/**
 * The strings a score is written for with these preferences, from the first: those of the tuning of the player's instrument, as
 * many as a Guitar Pro track holds, and a guitar's in standard tuning for an instrument without strings.
 */
internal fun tabStringsOf(preferences: UserPreferences?): List<Int> =
    preferences?.instrumentTuning?.strings?.reversed()?.take(ScoreEditing.STRING_COUNTS.last)?.takeIf { it.isNotEmpty() } ?: STANDARD_GUITAR

private val STANDARD_GUITAR = listOf(64, 59, 55, 50, 45, 40)
