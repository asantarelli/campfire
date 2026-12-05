/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.progression

import com.pandulapeter.campfire.chordpro.chords.ChordNotation
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.chordpro.progression.ProgressionRhythm
import com.pandulapeter.campfire.chordpro.progression.ProgressionTab
import com.pandulapeter.campfire.chordpro.progression.RhythmStrike
import com.pandulapeter.campfire.chordpro.progression.TabStrike
import com.pandulapeter.campfire.chordpro.model.ChordTuning
import com.pandulapeter.campfire.chordpro.model.ChordVoicing
import com.pandulapeter.campfire.presentation.ui.chords.selectShape
import com.pandulapeter.campfire.presentation.ui.chords.shownChordName
import com.pandulapeter.campfire.presentation.ui.practice.practiceChord

/**
 * How the chords of the tree are spelled and drawn for the player, and what they sound like: the notes of the shape drawn,
 * which the tablature writes too.
 */
internal data class ProgressionChords(
    val preferFlats: Boolean,
    val notation: ChordNotation,
    val tuning: ChordTuning?,
    val storedShapes: Map<String, String>,
) {
    /** The shapes looked up so far, since a chord the tables lack is searched for and a song asks for each many times. */
    private val voicings = mutableMapOf<ProgressionChord, ChordVoicing?>()

    /** The tuning tablature is written in, null where the instrument has no strings. */
    val frettedTuning: ChordTuning? get() = tuning?.takeIf { it.instrument.isFretted }

    /** The name of [chord] in the standard notation. */
    fun standardName(chord: ProgressionChord) = chord.name(preferFlats)

    /** The name of [chord] as the player reads it. */
    fun shownName(chord: ProgressionChord) = shownChordName(standardName(chord), notation)

    /** The frets of the shape [chord] is drawn with, one per string, null on an instrument without strings. */
    fun fretsOf(chord: ProgressionChord): List<Int?>? = (voicingOf(chord) as? ChordVoicing.Fretted)?.frets

    /** What the hands do in a bar of [chord] played with [rhythm], nothing where there is no fretted shape. */
    fun strikesOf(rhythm: ProgressionRhythm, chord: ProgressionChord): List<TabStrike> {
        val tuning = frettedTuning ?: return emptyList()
        return fretsOf(chord)?.let { ProgressionTab.bar(rhythm, chord, it, tuning) }.orEmpty()
    }

    /** What is heard in a bar of [chord] played with [rhythm]. */
    fun soundOf(rhythm: ProgressionRhythm, chord: ProgressionChord): List<RhythmStrike> {
        val strikes = strikesOf(rhythm, chord)
        return if (strikes.isEmpty()) rhythm.bar(pitchesOf(chord)) else ProgressionTab.sounds(strikes)
    }

    /** The MIDI notes of the shape or keys [chord] is drawn with, the lowest first, or of its bare notes without either. */
    fun pitchesOf(chord: ProgressionChord): List<Int> {
        val drawn = when (val voicing = voicingOf(chord)) {
            is ChordVoicing.Fretted -> voicing.frets.mapIndexedNotNull { string, fret -> fret?.let { tuning?.strings?.getOrNull(string)?.plus(it) } }
            is ChordVoicing.Keys -> listOfNotNull(voicing.bass?.let { BASS_C + it }) + voicing.notes.map { KEYS_C + it }
            null -> emptyList()
        }
        return drawn.sorted().ifEmpty { chord.voicing() }
    }

    private fun voicingOf(chord: ProgressionChord): ChordVoicing? {
        val tuning = tuning ?: return null
        if (chord !in voicings) {
            voicings[chord] = practiceChord(standardName(chord), notation, tuning)?.let { selectShape(it, tuning, storedShapes).shape }
        }
        return voicings[chord]
    }

    private companion object {
        /** The MIDI note of the C a keyboard diagram starts at, and of the one under it for a slash chord's bass. */
        const val KEYS_C = 48
        const val BASS_C = 36
    }
}
