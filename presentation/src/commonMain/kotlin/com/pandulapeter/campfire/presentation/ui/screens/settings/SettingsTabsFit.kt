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

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Whether the settings tabs whose names are [labelWidths] wide all stand within [available], each as wide as Material's
 * scrollable tab row makes it: its name with the padding on either side, and never narrower than the least a tab is.
 */
internal fun settingsTabsFit(labelWidths: List<Dp>, available: Dp) =
    labelWidths.fold(0.dp) { total, width -> total + maxOf(width + TAB_PADDING * 2, MIN_TAB_WIDTH) } <= available

private val TAB_PADDING = 16.dp
private val MIN_TAB_WIDTH = 90.dp
