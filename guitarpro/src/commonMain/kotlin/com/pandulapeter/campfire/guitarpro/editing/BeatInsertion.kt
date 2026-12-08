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

import com.pandulapeter.campfire.guitarpro.model.Beat
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.NoteEffects
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.Score

/**
 * [score] with a rest as long as the beat at [cursor] put before it in the track at [track], and what that track plays from there
 * on moved later by as much. A beat that comes to lie across a bar line is cut there, its notes tied over it, and measures are
 * added to the score where the last one has no room. The other tracks stay as they are.
 */
internal fun insertedRest(score: Score, track: Int, cursor: EditCursor): Score {
    val written = score.tracks[track].measures
    val here = written[cursor.measure].voices.first()
    val moving = buildList {
        add(restOf(here[cursor.beat].duration))
        addAll(here.drop(cursor.beat))
        for (index in cursor.measure + 1..written.lastIndex) addAll(written[index].voices.first())
    }.toMutableList()
    // The silence the score ends in is room, not something to move: without this every insertion would lengthen the score.
    while (moving.size > 1 && moving.last().isSilence) moving.removeAt(moving.lastIndex)
    val queue = ArrayDeque(moving)
    var headers = score.headers
    var tracks = score.tracks
    var measure = cursor.measure
    var kept = here.take(cursor.beat)
    while (queue.isNotEmpty() || measure < headers.size) {
        if (measure == headers.size) {
            val added = headers.last().copy(isRepeatOpen = false, repeatClose = -1, repeatAlternative = 0, marker = null, keyChange = null, hasDoubleBar = false)
            headers = headers + added
            tracks = tracks.map { it.copy(measures = it.measures + silentMeasure(added.length)) }
        }
        val length = headers[measure].length
        var filled = kept.sumOf { it.duration.ticks }
        val beats = kept.toMutableList()
        while (queue.isNotEmpty() && filled < length) {
            val beat = queue.removeFirst()
            val room = length - filled
            if (beat.duration.ticks <= room) {
                beats += beat
                filled += beat.duration.ticks
            } else {
                // Figures that do not add up to what is cut (a tuplet's) cannot be written; the score is left as it was.
                val head = cut(beat, room, isTail = false) ?: return score
                val tail = cut(beat, beat.duration.ticks - room, isTail = true) ?: return score
                beats += head
                tail.asReversed().forEach(queue::addFirst)
                filled = length
            }
        }
        beats += restsOf(length - filled)
        val index = measure
        tracks = tracks.mapIndexed { at, held ->
            if (at != track) {
                held
            } else {
                held.copy(
                    measures = held.measures.mapIndexed { number, old -> if (number == index) Measure(listOf(beats) + old.voices.drop(1)) else old },
                )
            }
        }
        kept = emptyList()
        measure++
    }
    return score.copy(headers = headers, tracks = tracks)
}

private val Beat.isSilence get() = status != BeatStatus.NORMAL && chord == null && text == null && tempo == null

/**
 * The beats that last [ticks] of [beat]: its first part, or with [isTail] what follows it, whose notes are tied to what came
 * before and which names no chord again. `null` where no figures add up to that.
 */
private fun cut(beat: Beat, ticks: Int, isTail: Boolean): List<Beat>? {
    val figures = restsOf(ticks).map { it.duration }
    if (figures.sumOf { it.ticks } != ticks) return null
    return figures.mapIndexed { index, duration ->
        val isContinuation = isTail || index > 0
        if (!isContinuation) {
            beat.copy(duration = duration)
        } else {
            Beat(
                start = 0,
                duration = duration,
                status = beat.status,
                notes = beat.notes.map { it.copy(kind = if (it.kind == NoteKind.DEAD) it.kind else NoteKind.TIE, effects = NoteEffects()) },
            )
        }
    }
}
