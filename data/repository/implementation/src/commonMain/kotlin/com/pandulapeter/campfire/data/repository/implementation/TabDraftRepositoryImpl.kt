/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.data.repository.implementation

import com.pandulapeter.campfire.data.model.song.SongContent
import com.pandulapeter.campfire.data.repository.api.TabDraftRepository
import com.pandulapeter.campfire.data.source.local.api.TabDraftLocalSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.annotation.Single

/** Holds no cache: the draft is read once and written as the score changes. The lock keeps writes in the order they were asked for. */
@Single
internal class TabDraftRepositoryImpl(
    private val tabDraftLocalSource: TabDraftLocalSource,
) : TabDraftRepository {

    private val mutex = Mutex()

    override suspend fun loadTabDraft() = mutex.withLock { tabDraftLocalSource.loadTabDraft() }

    override suspend fun saveTabDraft(draft: SongContent?) = mutex.withLock { tabDraftLocalSource.saveTabDraft(draft) }
}
