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

import com.pandulapeter.campfire.chordpro.chords.ChordProChords
import com.pandulapeter.campfire.chordpro.model.ChordTuning
import com.pandulapeter.campfire.chordpro.progression.Progression
import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.chordpro.progression.ProgressionRhythm
import com.pandulapeter.campfire.chordpro.progression.ProgressionTab
import com.pandulapeter.campfire.chordpro.progression.TabColumn
import com.pandulapeter.campfire.chordpro.progression.TabStrike
import com.pandulapeter.campfire.guitarpro.editing.ScoreEditing
import com.pandulapeter.campfire.guitarpro.editing.withTiming
import com.pandulapeter.campfire.guitarpro.model.Beat
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.MeasureHeader
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteEffects
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.model.Track

/** One bar of the song the progression tree built, before it is written as a measure of each track. */
private class BuiltBar(
    val chord: ProgressionChord?,
    val rhythm: ProgressionRhythm,
    /** The chord's name, on the first bar of its step. */
    val name: String?,
    /** The section's name, on its first bar. */
    val marker: String?,
    val opensRepeat: Boolean,
    /** How many times the section that closes here is played, or -1 where none does. */
    val closesRepeat: Int,
)

/**
 * The song of [progression] as a score of four beats to the measure: a track strung as [tuning] that plays every chord as its
 * rhythm does on the shape drawn for it, and, where [bassName] names one, a four string bass that gives each bar its root and its
 * fifth. Sections are marked, and repeated as the tree repeats them. Null for a song with no chord.
 */
internal fun progressionScore(
    progression: Progression,
    tempo: Int,
    tuning: ChordTuning,
    trackName: String,
    bassName: String?,
    strikesOf: (ProgressionRhythm, ProgressionChord) -> List<TabStrike>,
    chordName: (ProgressionChord) -> String,
    sectionName: (index: Int) -> String,
): Score? {
    val bars = progression.sections.withIndex().flatMap { (index, section) ->
        val played = section.steps.flatMap { step -> List(step.bars) { bar -> step to bar } }
        played.mapIndexed { at, (step, bar) ->
            BuiltBar(
                chord = step.chord,
                rhythm = section.rhythm,
                name = step.chord?.takeIf { bar == 0 }?.let(chordName),
                marker = sectionName(index).takeIf { at == 0 },
                opensRepeat = at == 0 && section.repeats > 1,
                closesRepeat = if (at == played.lastIndex && section.repeats > 1) section.repeats else -1,
            )
        }
    }
    if (bars.isEmpty()) return null
    // A score string is numbered from the highest, a chord's from the other end of its tuning.
    val strings = tuning.strings.reversed().take(ScoreEditing.STRING_COUNTS.last)
    val chords = bars.map { bar ->
        val columns = ProgressionTab.columns(bar.chord?.let { strikesOf(bar.rhythm, it) }.orEmpty())
        measureOf(columns, bar.name) { column ->
            column.notes
                .map { note -> noteOf(string = tuning.strings.size - note.string, fret = note.fret) }
                .filter { it.string <= strings.size && it.fret <= ScoreEditing.MAX_FRET }
                .sortedBy { it.string }
        }
    }
    val guitar = Track(name = trackName, strings = strings, capo = 0, isPercussion = false, measures = chords)
    val bass = bassName?.let { name ->
        Track(name = name, strings = BASS_STRINGS, capo = 0, isPercussion = false, measures = bars.map { bassMeasure(it.chord) })
    }
    return Score(
        tempo = tempo.coerceIn(ScoreEditing.TEMPOS),
        headers = bars.map { bar ->
            MeasureHeader(numerator = BEATS, denominator = BEATS, marker = bar.marker, isRepeatOpen = bar.opensRepeat, repeatClose = bar.closesRepeat)
        },
        tracks = listOfNotNull(guitar, bass),
    ).withTiming()
}

/**
 * A measure of the eighths of [columns]: each one holding something lasts up to the next that does, written as one figure or as
 * two tied, and a measure with none is a rest.
 */
private fun measureOf(columns: List<TabColumn?>, chord: String?, notesOf: (TabColumn) -> List<Note>): Measure {
    val starts = columns.indices.filter { columns[it] != null }
    if (starts.isEmpty()) return silence()
    val lead = figuresOf(starts.first()).map { rest(it) }
    val beats = starts.flatMapIndexed { index, start ->
        val length = starts.getOrElse(index + 1) { columns.size } - start
        val notes = notesOf(checkNotNull(columns[start]))
        figuresOf(length).mapIndexed { part, figure ->
            when {
                notes.isEmpty() -> rest(figure)
                part == 0 -> played(figure, notes)
                else -> played(figure, notes.map { it.copy(kind = NoteKind.TIE) })
            }
        }
    }
    val named = (lead + beats).mapIndexed { index, beat -> if (index == 0) beat.copy(chord = chord) else beat }
    return Measure(listOf(named, emptyList()))
}

/** The root of the chord, or the bass of a slash chord, for half the measure and its fifth for the other. */
private fun bassMeasure(chord: ProgressionChord?): Measure {
    if (chord == null) return silence()
    val intervals = ChordProChords.parse(chord.name())?.intervals.orEmpty()
    val fifth = chord.root + (intervals.firstOrNull { it.mod(OCTAVE) in FIFTHS } ?: FIFTH)
    val low = BASS_STRINGS.last() + ((chord.bass ?: chord.root) - BASS_STRINGS.last()).mod(OCTAVE)
    val high = low + (fifth - low).mod(OCTAVE)
    return Measure(listOf(listOf(low, high).map { played(Duration(2), listOfNotNull(bassNote(it))) }, emptyList()))
}

/** [pitch] on the bass at the lowest fret a string has it. */
private fun bassNote(pitch: Int): Note? = BASS_STRINGS.mapIndexedNotNull { index, open ->
    (pitch - open).takeIf { it in 0..ScoreEditing.MAX_FRET }?.let { noteOf(string = index + 1, fret = it) }
}.minByOrNull { it.fret }

/** The figures that last [eighths] of a measure, the longer first. */
private fun figuresOf(eighths: Int): List<Duration> = when (eighths) {
    0 -> emptyList()
    1 -> listOf(Duration(8))
    2 -> listOf(Duration(4))
    3 -> listOf(Duration(4, isDotted = true))
    4 -> listOf(Duration(2))
    5 -> listOf(Duration(2), Duration(8))
    6 -> listOf(Duration(2, isDotted = true))
    7 -> listOf(Duration(2, isDotted = true), Duration(8))
    else -> listOf(Duration(1))
}

private fun silence() = Measure(listOf(listOf(rest(Duration(1))), emptyList()))

private fun rest(duration: Duration) = Beat(start = 0, duration = duration, status = BeatStatus.REST, notes = emptyList())

private fun played(duration: Duration, notes: List<Note>) = Beat(start = 0, duration = duration, status = BeatStatus.NORMAL, notes = notes)

private fun noteOf(string: Int, fret: Int) = Note(string = string, fret = fret, kind = NoteKind.NORMAL, effects = NoteEffects())

private const val BEATS = 4
private const val OCTAVE = 12
private const val FIFTH = 7
private val FIFTHS = 6..8
