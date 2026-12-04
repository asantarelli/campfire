/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.academy

import androidx.compose.runtime.Composable
import com.pandulapeter.campfire.presentation.localization.stringResource
import com.pandulapeter.campfire.presentation.resources.Res
import com.pandulapeter.campfire.presentation.resources.academy_arpeggios
import com.pandulapeter.campfire.presentation.resources.academy_fingers
import com.pandulapeter.campfire.presentation.resources.academy_scales
import com.pandulapeter.campfire.presentation.ui.practice.ChoiceChips

/** The kind of exercise practiced. */
@Composable
internal fun AcademyCategories(state: AcademyState) = ChoiceChips(
    labels = listOf(stringResource(Res.string.academy_fingers), stringResource(Res.string.academy_scales), stringResource(Res.string.academy_arpeggios)),
    selected = state.choice.category.ordinal,
    onSelected = { state.choose { copy(category = AcademyCategory.entries[it]) } },
)
