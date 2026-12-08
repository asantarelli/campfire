/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.tabEditor

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.pandulapeter.campfire.guitarpro.editing.NoteTechnique
import com.pandulapeter.campfire.guitarpro.editing.toggle
import com.pandulapeter.campfire.presentation.ui.components.saveShortcut

/**
 * The editor from the keyboard: the arrows move, digits write the fret, + and - change the figure to a shorter and a longer one, a
 * point dots it, R makes it a rest, Delete takes the note away, Space plays, and Ctrl / Cmd with Z, Y and S undo, redo and save.
 * A letter switches how the note is played ([TECHNIQUE_KEYS]). A held Ctrl or Cmd otherwise leaves the key to the rest of the app.
 */
internal fun Modifier.tabEditorKeys(
    controller: TabEditorController,
    onPlay: () -> Unit,
    onSave: () -> Unit,
) = saveShortcut(onSave).onPreviewKeyEvent { event ->
    val action = tabKeyAction(event, controller, onPlay) ?: return@onPreviewKeyEvent false
    // The key-up is taken too, so that nothing under this sees half a key.
    if (event.type == KeyEventType.KeyDown) action()
    true
}

private fun tabKeyAction(event: KeyEvent, controller: TabEditorController, onPlay: () -> Unit): (() -> Unit)? {
    if (event.isAltPressed) return null
    if (event.isCtrlPressed || event.isMetaPressed) {
        return when (event.key) {
            Key.Z -> ({ controller.edit { it.undo() } })
            Key.Y -> ({ controller.edit { it.redo() } })
            else -> null
        }
    }
    digitOf(event.key)?.let { digit -> return { controller.typeDigit(digit) } }
    TECHNIQUE_KEYS[event.key]?.let { technique -> return { controller.edit { it.toggle(technique) } } }
    return when (event.key) {
        Key.DirectionLeft -> ({ controller.edit { it.left() } })
        Key.DirectionRight -> ({ controller.edit { it.right() } })
        Key.DirectionUp -> ({ controller.edit { it.up() } })
        Key.DirectionDown -> ({ controller.edit { it.down() } })
        Key.Plus, Key.Equals, Key.NumPadAdd -> ({ controller.stepFigure(1) })
        Key.Minus, Key.NumPadSubtract -> ({ controller.stepFigure(-1) })
        Key.Period, Key.NumPadDot -> ({ controller.toggleDot() })
        Key.R -> ({ controller.edit { it.rest() } })
        Key.Insert -> ({ controller.edit { it.insert() } })
        Key.Delete, Key.Backspace -> ({ controller.edit { it.erase() } })
        Key.Spacebar -> onPlay
        else -> null
    }
}

/** The letters Guitar Pro has for them where it has one. */
private val TECHNIQUE_KEYS = mapOf(
    Key.L to NoteTechnique.TIE,
    Key.H to NoteTechnique.HAMMER,
    Key.S to NoteTechnique.SLIDE,
    Key.V to NoteTechnique.VIBRATO,
    Key.P to NoteTechnique.PALM_MUTE,
    Key.I to NoteTechnique.LET_RING,
    Key.X to NoteTechnique.DEAD,
    Key.O to NoteTechnique.GHOST,
    Key.A to NoteTechnique.ACCENT,
)

internal fun digitOf(key: Key): Int? = DIGIT_KEYS.indexOfFirst { key in it }.takeIf { it >= 0 }

private val DIGIT_KEYS = listOf(
    setOf(Key.Zero, Key.NumPad0),
    setOf(Key.One, Key.NumPad1),
    setOf(Key.Two, Key.NumPad2),
    setOf(Key.Three, Key.NumPad3),
    setOf(Key.Four, Key.NumPad4),
    setOf(Key.Five, Key.NumPad5),
    setOf(Key.Six, Key.NumPad6),
    setOf(Key.Seven, Key.NumPad7),
    setOf(Key.Eight, Key.NumPad8),
    setOf(Key.Nine, Key.NumPad9),
)
