/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.writer

import com.pandulapeter.campfire.guitarpro.model.Bend
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteEffects
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.Slide

internal class NoteWriter(private val sink: ByteSink) {

    fun note(note: Note) {
        val effects = note.effects
        val hasEffects = effects.copy(ghost = false, accent = false, heavyAccent = false) != NoteEffects()
        var flags = HAS_FRET
        if (effects.heavyAccent) flags = flags or 0x02
        if (effects.ghost) flags = flags or 0x04
        if (hasEffects) flags = flags or 0x08
        if (effects.accent) flags = flags or 0x40
        sink.u8(flags)
        sink.u8(
            when (note.kind) {
                NoteKind.NORMAL -> 1
                NoteKind.TIE -> 2
                NoteKind.DEAD -> 3
            },
        )
        // A tied note has the fret of the one it holds, which is read from that one.
        sink.u8(if (note.kind == NoteKind.TIE) 0 else note.fret)
        sink.zeros(1) // The accidental is not swapped.
        if (hasEffects) effects(effects)
    }

    private fun effects(effects: NoteEffects) {
        var first = 0
        if (effects.bend != null) first = first or 0x01
        if (effects.hammer) first = first or 0x02
        if (effects.letRing) first = first or 0x08
        if (effects.grace != null) first = first or 0x10
        var second = 0
        if (effects.palmMute) second = second or 0x02
        if (effects.slide != null) second = second or 0x08
        if (effects.harmonic) second = second or 0x10
        if (effects.trill) second = second or 0x20
        if (effects.vibrato) second = second or 0x40
        sink.u8(first)
        sink.u8(second)
        effects.bend?.let(::bend)
        effects.grace?.let(::grace)
        effects.slide?.let { sink.u8(bitOf(it)) }
        if (effects.harmonic) sink.u8(NATURAL_HARMONIC)
        if (effects.trill) {
            sink.u8(0) // The fret it trills with.
            sink.u8(SIXTEENTHS)
        }
    }

    private fun bend(bend: Bend) {
        sink.u8(PLAIN_BEND)
        sink.i32(bend.points.maxOfOrNull { it.height * HEIGHT_PER_QUARTER_TONE } ?: 0)
        sink.i32(bend.points.size)
        bend.points.forEach {
            sink.i32(it.position * SIXTIETHS_PER_TWELFTH)
            sink.i32(it.height * HEIGHT_PER_QUARTER_TONE)
            sink.boolean(false) // It does not vibrate.
        }
    }

    private fun grace(fret: Int) {
        sink.u8(fret)
        sink.u8(GRACE_LOUDNESS)
        sink.u8(0) // No transition to the note.
        sink.u8(GRACE_THIRTY_SECOND)
        sink.u8(0) // Before the beat, and not dead.
    }

    private fun bitOf(slide: Slide) = when (slide) {
        Slide.SHIFT -> 0x01
        Slide.LEGATO -> 0x02
        Slide.OUT_DOWN -> 0x04
        Slide.OUT_UP -> 0x08
        Slide.IN_FROM_BELOW -> 0x10
        Slide.IN_FROM_ABOVE -> 0x20
    }

    private companion object {
        const val HAS_FRET = 0x20
        const val NATURAL_HARMONIC = 1
        const val SIXTEENTHS = 1
        const val PLAIN_BEND = 1
        const val HEIGHT_PER_QUARTER_TONE = 25
        const val SIXTIETHS_PER_TWELFTH = 5
        const val GRACE_LOUDNESS = 6
        const val GRACE_THIRTY_SECOND = 3
    }
}
