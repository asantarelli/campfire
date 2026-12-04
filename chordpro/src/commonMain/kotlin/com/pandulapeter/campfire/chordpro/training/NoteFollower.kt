/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.chordpro.training

/**
 * Follows a player through an exercise by what is heard: it says when the note asked for has been played. Notes are MIDI
 * numbers, so the right name in the wrong octave is not the note.
 */
public class NoteFollower {

    /** The note that was last taken, until something else (or silence) is heard: a string still ringing is not played again. */
    private var ringing: Int? = null

    /** Takes what is heard now, null for no clear note, and says whether [target] has just been played. */
    public fun hear(note: Int?, target: Int): Boolean {
        if (note != ringing) ringing = null
        if (note != target || ringing != null) return false
        ringing = note
        return true
    }
}
