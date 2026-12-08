/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.midi

import com.pandulapeter.campfire.guitarpro.model.Beat
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.MeasureHeader
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteEffects
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS

private val STRAIGHT_FIGURES = listOf(
    Duration(1),
    Duration(2, isDotted = true),
    Duration(2),
    Duration(4, isDotted = true),
    Duration(4),
    Duration(8, isDotted = true),
    Duration(8),
    Duration(16, isDotted = true),
    Duration(16),
    Duration(32, isDotted = true),
    Duration(32),
)

private val TRIPLET_FIGURES = listOf(4, 8, 16).map { Duration(it, enters = 3, times = 2) }

/**
 * The beats of one part, a measure at a time: a beat starts wherever a note starts or ends, a note that goes on is tied, and what
 * no single figure lasts is written as several tied together.
 *
 * @param notes in the order they start, each already on its string and on the [grid].
 * @param tempos the tempo changes this part is to say, by the tick of the file they are at.
 */
internal fun measuresOf(
    notes: List<MidiNote>,
    headers: List<MeasureHeader>,
    grid: MidiGrid,
    tempos: Map<Int, Int>,
): List<Measure> {
    var next = 0
    val sounding = ArrayList<MidiNote>()
    var from = 0
    return headers.map { header ->
        val to = from + header.length
        while (next < notes.size && notes[next].start < to) sounding += notes[next++]
        val cuts = buildSet {
            add(from)
            add(to)
            sounding.forEach {
                add(it.start)
                add(it.end)
            }
            addAll(tempos.keys)
            addAll(grid.bounds(from, to))
        }.filter { it in from..to }.sorted()
        val beats = cuts.zipWithNext().flatMap { (start, end) -> beatsOf(start, end, sounding, grid, tempos[start]) }
        sounding.removeAll { it.end <= to }
        from = to
        Measure(listOf(beats, emptyList()))
    }
}

/** What is held from [start] to [end], as one beat or as many as it takes figures to last that long. */
private fun beatsOf(start: Int, end: Int, sounding: List<MidiNote>, grid: MidiGrid, tempo: Int?): List<Beat> {
    val figures = if (grid.isTriplet(start) && (end - start) % QUARTER_TICKS != 0) TRIPLET_FIGURES else STRAIGHT_FIGURES
    val held = sounding.filter { it.start <= start && it.end > start }.sortedBy { it.string }
    val beats = ArrayList<Beat>()
    var at = start
    while (at < end) {
        val figure = figures.firstOrNull { it.ticks <= end - at } ?: break
        beats += Beat(
            start = 0,
            duration = figure,
            status = if (held.isEmpty()) BeatStatus.REST else BeatStatus.NORMAL,
            notes = held.map { note ->
                Note(note.string, note.fret, if (note.start == at) NoteKind.NORMAL else NoteKind.TIE, NoteEffects())
            },
            tempo = tempo.takeIf { at == start },
        )
        at += figure.ticks
    }
    return beats
}
