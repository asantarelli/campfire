/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.domain.api.songs

import com.pandulapeter.campfire.data.model.song.SongContent

interface SaveTabDraftUseCase {

    /** Keeps the tablature editor's unsaved score outside the library, or removes what was kept when [draft] is null. */
    suspend operator fun invoke(draft: SongContent?)
}
