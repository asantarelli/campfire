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

import com.pandulapeter.campfire.chordpro.progression.ProgressionForm
import com.pandulapeter.campfire.chordpro.progression.ProgressionLevel
import com.pandulapeter.campfire.chordpro.progression.ProgressionStyle

/**
 * What a random song is asked to be; each null is left to chance.
 *
 * @param keyIndex The pitch class of the key's root, from C.
 * @param tempo Null for the tempo of the style the song comes out in.
 */
internal data class RandomOptions(
    val style: ProgressionStyle? = null,
    val keyIndex: Int? = null,
    val tempo: Int? = null,
    val form: ProgressionForm = ProgressionForm.FULL,
    val level: ProgressionLevel = ProgressionLevel.INTERMEDIATE,
)
