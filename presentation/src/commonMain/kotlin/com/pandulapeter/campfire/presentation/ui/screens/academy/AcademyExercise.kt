/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.screens.academy

import com.pandulapeter.campfire.chordpro.progression.ProgressionChord
import com.pandulapeter.campfire.chordpro.progression.RhythmStrike
import com.pandulapeter.campfire.chordpro.scales.Scales
import com.pandulapeter.campfire.chordpro.training.ExerciseNote
import com.pandulapeter.campfire.chordpro.training.PracticeExercises
import com.pandulapeter.campfire.presentation.ui.practice.SequenceStep
import com.pandulapeter.campfire.presentation.ui.scales.ScaleDiagramGeometry

/** The notes of [choice] on [openStrings], the player's strings from the highest, as a neck diagram's rows are. */
internal fun academyNotes(choice: AcademyChoice, openStrings: List<Int>): List<ExerciseNote> {
    val fret = choice.fret.coerceIn(academyFrets(choice, openStrings.size))
    return when (choice.category) {
        AcademyCategory.FINGERS -> PracticeExercises.fingers(choice.pattern, openStrings, fret)
        AcademyCategory.SCALES -> PracticeExercises.position(academyScale(choice).intervals, choice.keyIndex, openStrings, fret)
        AcademyCategory.ARPEGGIOS -> PracticeExercises.position(choice.arpeggio.intervals, choice.keyIndex, openStrings, fret)
    }
}

/** The frets the hand can start [choice] at: an exercise of the fingers needs a fret for the first of them, a position may begin open. */
internal fun academyFrets(choice: AcademyChoice, strings: Int): IntRange = if (choice.category == AcademyCategory.FINGERS) {
    1..PracticeExercises.highestBaseFret(choice.pattern, strings)
} else {
    0..PracticeExercises.highestPosition()
}

/** The scales that can be practiced: the common ones, and the Phrygian mode of the Spanish cadences. */
internal val academyScales = Scales.common + listOfNotNull(Scales.fromId("phrygian"))

internal fun academyScale(choice: AcademyChoice) = academyScales[choice.scaleIndex.coerceIn(academyScales.indices)]

/** The chord of the arpeggio of [choice] in the standard notation. */
internal fun academyChordName(choice: AcademyChoice, preferFlats: Boolean) = ProgressionChord(root = choice.keyIndex, quality = choice.arpeggio.suffix).name(preferFlats)

/** A note a beat, which is how an exercise is played. */
internal fun academySteps(notes: List<ExerciseNote>) = notes.map { SequenceStep(beats = 1, strikes = listOf(RhythmStrike(0.0, 1.0, listOf(it.pitch)))) }

/** [neck] with the note to play, filled as a root is, and the one that follows it where that is somewhere else. */
internal fun academyNeck(neck: ScaleDiagramGeometry.Fretboard, current: ExerciseNote, next: ExerciseNote?) = neck.copy(
    notes = listOfNotNull(
        ScaleDiagramGeometry.Fretboard.Note(row = current.row, fret = current.fret, degree = 0, isRoot = true),
        next?.takeIf { it.row != current.row || it.fret != current.fret }
            ?.let { ScaleDiagramGeometry.Fretboard.Note(row = it.row, fret = it.fret, degree = 1, isRoot = false) },
    ),
)
