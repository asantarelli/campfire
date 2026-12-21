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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.pandulapeter.campfire.presentation.ui.backingTrack.AudioFile
import com.pandulapeter.campfire.presentation.ui.backingTrack.isAudioFileName
import java.io.File
import javax.swing.JFileChooser
import javax.swing.UIManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A folder is its path. It is picked in a `JFileChooser`, since `java.awt.FileDialog` cannot ask for a folder on Windows. */
@Composable
internal actual fun rememberAudioFolderAccess(onPicked: (String) -> Unit): AudioFolderAccess? {
    val scope = rememberCoroutineScope()
    val currentOnPicked by rememberUpdatedState(onPicked)
    return remember(scope) {
        object : AudioFolderAccess {
            override suspend fun list(folder: String) = withContext(Dispatchers.IO) { listAudioFiles(File(folder)) }

            override fun nameOf(folder: String) = File(folder).name.ifEmpty { folder }

            override fun pick() {
                scope.launch(Dispatchers.Main) { chooseFolder()?.let(currentOnPicked) }
            }
        }
    }
}

internal fun listAudioFiles(folder: File): List<AudioFile> = folder.walkTopDown()
    .maxDepth(MAXIMUM_DEPTH)
    .filter { it.isFile && isAudioFileName(it.name) }
    .take(MAXIMUM_FILES)
    .map { AudioFile(name = it.name, location = it.absolutePath) }
    .sortedBy { it.name.lowercase() }
    .toList()

private fun chooseFolder(): String? {
    // Only Swing's own windows take this, and the app has no other: without it the chooser looks like nothing on the system.
    runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
    val chooser = JFileChooser().apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY }
    return chooser.selectedFile.takeIf { chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION }?.absolutePath
        ?: chooser.takeIf { it.selectedFile != null }?.selectedFile?.absolutePath
}

private const val MAXIMUM_DEPTH = 7
private const val MAXIMUM_FILES = 5_000
