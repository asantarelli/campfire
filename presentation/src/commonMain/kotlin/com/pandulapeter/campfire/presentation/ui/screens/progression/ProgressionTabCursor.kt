/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.progression

import com.pandulapeter.campfire.chordpro.progression.ProgressionTab
import com.pandulapeter.campfire.chordpro.progression.TabStrike

/** The strings struck last by the eighth [eighth] of a bar of [strikes], which are the ones lit while it is heard. */
internal fun soundingStrings(strikes: List<TabStrike>, eighth: Int): Set<Int> =
    ProgressionTab.columns(strikes).take(eighth + 1).lastOrNull { it != null }?.notes.orEmpty().map { it.string }.toSet()
