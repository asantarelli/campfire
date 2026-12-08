/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.editing

import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteEffects
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.model.Slide
import com.pandulapeter.campfire.guitarpro.model.Track

/** What can be done to a written note, each on or off. */
public enum class NoteTechnique {
    /** Held from the note before it rather than struck again. */
    TIE,

    /** Hammer-on or pull-off to the next note. */
    HAMMER,

    /** Slide to the next note. */
    SLIDE,
    VIBRATO,
    PALM_MUTE,
    LET_RING,
    DEAD,
    GHOST,
    ACCENT,
}

/** The note on the cursor's string of the cursor's beat. */
public val ScoreEditing.note: Note? get() = beat.notes.firstOrNull { it.string == cursor.string }

public fun ScoreEditing.has(technique: NoteTechnique): Boolean {
    val note = note ?: return false
    return when (technique) {
        NoteTechnique.TIE -> note.kind == NoteKind.TIE
        NoteTechnique.HAMMER -> note.effects.hammer
        NoteTechnique.SLIDE -> note.effects.slide == Slide.SHIFT || note.effects.slide == Slide.LEGATO
        NoteTechnique.VIBRATO -> note.effects.vibrato
        NoteTechnique.PALM_MUTE -> note.effects.palmMute
        NoteTechnique.LET_RING -> note.effects.letRing
        NoteTechnique.DEAD -> note.kind == NoteKind.DEAD
        NoteTechnique.GHOST -> note.effects.ghost
        NoteTechnique.ACCENT -> note.effects.accent || note.effects.heavyAccent
    }
}

/** Whether [technique] can be switched where the cursor is: it takes a note, but for a tie, which takes one just before to hold. */
public fun ScoreEditing.canApply(technique: NoteTechnique): Boolean =
    if (technique == NoteTechnique.TIE) has(technique) || fretBefore() != null else note != null

/**
 * [technique] switched on or off for the note of the cursor. A tie also writes its note where the string has none, with the fret
 * it holds; what excludes it (a slide for a hammer-on, let ring for a palm mute) is switched off.
 */
public fun ScoreEditing.toggle(technique: NoteTechnique): ScoreEditing {
    if (!canApply(technique)) return this
    val isOn = !has(technique)
    val tied = if (technique == NoteTechnique.TIE && isOn) fretBefore() else null
    return changeBeat { beat ->
        val held = beat.notes.firstOrNull { it.string == cursor.string }
            ?: Note(string = cursor.string, fret = 0, kind = NoteKind.NORMAL, effects = NoteEffects())
        val effects = held.effects
        val changed = when (technique) {
            NoteTechnique.TIE -> held.copy(kind = if (isOn) NoteKind.TIE else NoteKind.NORMAL, fret = tied ?: held.fret)
            NoteTechnique.DEAD -> held.copy(kind = if (isOn) NoteKind.DEAD else NoteKind.NORMAL)
            NoteTechnique.HAMMER -> held.copy(effects = effects.copy(hammer = isOn, slide = effects.slide.takeUnless { isOn }))
            NoteTechnique.SLIDE -> held.copy(effects = effects.copy(slide = Slide.SHIFT.takeIf { isOn }, hammer = effects.hammer && !isOn))
            NoteTechnique.VIBRATO -> held.copy(effects = effects.copy(vibrato = isOn))
            NoteTechnique.PALM_MUTE -> held.copy(effects = effects.copy(palmMute = isOn, letRing = effects.letRing && !isOn))
            NoteTechnique.LET_RING -> held.copy(effects = effects.copy(letRing = isOn, palmMute = effects.palmMute && !isOn))
            NoteTechnique.GHOST -> held.copy(effects = effects.copy(ghost = isOn))
            NoteTechnique.ACCENT -> held.copy(effects = effects.copy(accent = isOn, heavyAccent = false))
        }
        beat.copy(status = BeatStatus.NORMAL, notes = (beat.notes.filter { it.string != cursor.string } + changed).sortedBy { it.string })
    }
}

/** The fret of the note on the cursor's string in the beat right before, which a tie there would hold. */
private fun ScoreEditing.fretBefore(): Int? {
    val measures = score.tracks[track].measures
    val before = measures[cursor.measure].voices.first().getOrNull(cursor.beat - 1)
        ?: measures.getOrNull(cursor.measure - 1)?.voices?.first()?.lastOrNull()
    return before?.notes?.firstOrNull { it.string == cursor.string && it.kind != NoteKind.DEAD }?.fret
}

/**
 * The score with every tie of [track] holding the fret of the note before it on its string, which is all a file says of it, and
 * a tie with nothing before it struck as a note of its own.
 */
internal fun Score.withTiesHeld(track: Int): Score = copy(tracks = tracks.mapIndexed { index, held -> if (index == track) held.withTiesHeld() else held })

private fun Track.withTiesHeld(): Track {
    val frets = mutableMapOf<Int, Int>()
    return copy(
        measures = measures.map { measure ->
            val first = measure.voices.first().map { beat ->
                beat.copy(
                    notes = beat.notes.map { note ->
                        val fret = frets[note.string]
                        val held = when {
                            note.kind != NoteKind.TIE -> note
                            fret == null -> note.copy(kind = NoteKind.NORMAL)
                            else -> note.copy(fret = fret)
                        }
                        held.also { frets[it.string] = it.fret }
                    },
                )
            }
            Measure(listOf(first) + measure.voices.drop(1))
        },
    )
}
