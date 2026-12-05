/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.editing

/** Where the next change is made: a measure, a beat of it, both from 0, and a string, 1 being the highest. */
public data class EditCursor(val measure: Int = 0, val beat: Int = 0, val string: Int = 1)
