/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.dialogs.score

/** Something of a score that is shown or not, as the chip or the menu row that switches it needs it. */
internal data class ScoreToggle(
    val label: String,
    val isOn: Boolean,
    val isEnabled: Boolean = true,
    val onToggled: () -> Unit,
)
