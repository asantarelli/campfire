/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.data.source.local.implementation.source

import com.pandulapeter.campfire.data.model.Logger
import com.pandulapeter.campfire.data.model.song.SongContent
import com.pandulapeter.campfire.data.source.local.api.TabDraftLocalSource
import com.pandulapeter.campfire.data.source.local.implementation.mapper.toModel
import com.pandulapeter.campfire.data.source.local.implementation.mapper.toTabDraftDocument
import com.pandulapeter.campfire.data.source.local.implementation.model.TabDraftDocument
import com.pandulapeter.campfire.data.source.local.implementation.storage.file.FileStorage
import com.pandulapeter.campfire.data.source.local.implementation.storage.file.StorageDirectory
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import org.koin.core.annotation.Single

@Single
internal class TabDraftLocalSourceImpl(
    private val fileStorage: FileStorage,
    private val logger: Logger,
) : TabDraftLocalSource {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun loadTabDraft() = try {
        fileStorage.readText(StorageDirectory.PREFERENCES, FILE_NAME)?.let { json.decodeFromString<TabDraftDocument>(it).toModel() }
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        // Only the kind of failure goes into the log: a message is free to quote what it failed on, which here is
        // somebody's unfinished score.
        logger.log("Could not read the tablature draft: ${exception::class.simpleName}")
        null
    }

    /** A draft belongs to this device's session rather than to the library, so it stays out of the device backup. */
    override suspend fun saveTabDraft(draft: SongContent?) {
        if (draft == null) {
            fileStorage.delete(StorageDirectory.PREFERENCES, FILE_NAME)
        } else {
            fileStorage.writeText(StorageDirectory.PREFERENCES, FILE_NAME, json.encodeToString(draft.toTabDraftDocument()))
            fileStorage.keepOutOfDeviceBackup(StorageDirectory.PREFERENCES, FILE_NAME)
        }
    }

    private companion object {
        const val FILE_NAME = "tab-draft.json"
    }
}
