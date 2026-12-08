/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.chords

import com.pandulapeter.campfire.chordpro.model.ChordTuning
import com.pandulapeter.campfire.chordpro.model.ChordVoicing

/** The MIDI notes [this] shape sounds in [tuning], the lowest first: a muted string sounds none. */
internal fun ChordVoicing.pitches(tuning: ChordTuning?): List<Int> = when (this) {
    is ChordVoicing.Fretted -> frets.mapIndexedNotNull { string, fret -> fret?.let { tuning?.strings?.getOrNull(string)?.plus(it) } }
    is ChordVoicing.Keys -> listOfNotNull(bass?.let { BASS_C + it }) + notes.map { KEYS_C + it }
}.sorted()

/** The MIDI note of the C a keyboard diagram starts at, and of the one under it for a slash chord's bass. */
private const val KEYS_C = 48
private const val BASS_C = 36
