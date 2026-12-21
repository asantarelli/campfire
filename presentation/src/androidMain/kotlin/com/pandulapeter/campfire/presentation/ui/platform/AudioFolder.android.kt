/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.pandulapeter.campfire.presentation.ui.backingTrack.AudioFile
import com.pandulapeter.campfire.presentation.ui.backingTrack.isAudioFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The storage access framework: the user grants one folder in the system's picker, the grant is kept across restarts, and the
 * folder is read through it, so that the app needs no storage permission. A folder is its tree address.
 */
@Composable
internal actual fun rememberAudioFolderAccess(onPicked: (String) -> Unit): AudioFolderAccess? {
    val context = LocalContext.current.applicationContext
    val currentOnPicked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            // Without this the grant ends with the process.
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            currentOnPicked(uri.toString())
        }
    }
    return remember(context, launcher) {
        AndroidAudioFolderAccess(context = context, onPick = { launcher.launch(null) })
    }
}

private class AndroidAudioFolderAccess(
    private val context: Context,
    private val onPick: () -> Unit,
) : AudioFolderAccess {

    override suspend fun list(folder: String) = withContext(Dispatchers.IO) {
        val files = mutableListOf<AudioFile>()
        try {
            val tree = Uri.parse(folder)
            collect(tree = tree, documentId = DocumentsContract.getTreeDocumentId(tree), depth = 0, into = files)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            // A folder that was deleted, unplugged, or restored from a backup without its grant.
            println("Could not read the audio folder: ${exception.message}")
        }
        files.sortedBy { it.name.lowercase() }
    }

    private fun collect(tree: Uri, documentId: String, depth: Int, into: MutableList<AudioFile>) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, documentId)
        val folders = mutableListOf<String>()
        context.contentResolver.query(
            children,
            arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext() && into.size < MAXIMUM_FILES) {
                val id = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                if (cursor.getString(2) == Document.MIME_TYPE_DIR) {
                    folders += id
                } else if (isAudioFileName(name)) {
                    into += AudioFile(name = name, location = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString())
                }
            }
        }
        if (depth < MAXIMUM_DEPTH) {
            folders.forEach { collect(tree = tree, documentId = it, depth = depth + 1, into = into) }
        }
    }

    /** The last part of the folder's path; a tree's document id reads as `primary:Music/Tracks`. */
    override fun nameOf(folder: String) = Uri.decode(folder).substringAfterLast(':').substringAfterLast('/').ifEmpty { Uri.decode(folder) }

    override fun pick() = onPick()
}

private const val MAXIMUM_DEPTH = 6
private const val MAXIMUM_FILES = 5_000
