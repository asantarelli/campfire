/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.practice

import com.pandulapeter.campfire.chordpro.chords.ChordNotation
import com.pandulapeter.campfire.chordpro.chords.ChordProChords
import com.pandulapeter.campfire.chordpro.model.ChordTuning
import com.pandulapeter.campfire.chordpro.voicings.ChordVoicings
import com.pandulapeter.campfire.presentation.ui.chords.SongChord
import com.pandulapeter.campfire.presentation.ui.chords.shownChordName

/**
 * The chord a practice screen draws for [name], in the standard notation, shown in [notation] with the app's first shape in
 * [tuning]; null for a name that is no chord. A chord the tables lack is searched for, which is remembered for the session.
 */
internal fun practiceChord(name: String, notation: ChordNotation, tuning: ChordTuning): SongChord? {
    val chord = ChordProChords.parse(name) ?: return null
    return SongChord(name = shownChordName(name, notation), chord = chord, spelling = name, defaultShape = ChordVoicings.default(chord, tuning))
}
