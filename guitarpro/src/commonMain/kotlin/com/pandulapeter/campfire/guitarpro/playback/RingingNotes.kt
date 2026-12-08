/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.playback

import com.pandulapeter.campfire.guitarpro.model.Bend
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.Slide
import com.pandulapeter.campfire.guitarpro.model.Track
import com.pandulapeter.campfire.guitarpro.model.TrackSound
import kotlin.math.abs
import kotlin.math.min

/**
 * What the written notes sound like, in the order they are played. A written note is not always a struck one: a tie, a
 * hammer-on and a legato slide go on with the string already ringing, so what is done to a note changes the sound before it too.
 */
internal class RingingNotes {

    private val notes = ArrayList<Ringing>()

    /** What is ringing on each string of each track. */
    private val held = HashMap<Pair<Int, Int>, Ringing>()

    /** [note] of the track [number], written to start at [start] and last [duration] milliseconds, in the pass [position]. */
    fun play(number: Int, track: Track, note: Note, start: Double, duration: Double, position: Int) {
        val key = number to note.string
        val ringing = held[key]
        if (note.kind == NoteKind.TIE && ringing != null) {
            ringing.goOn(note, duration)
            return
        }
        val open = track.strings.getOrNull(note.string - 1) ?: return
        val pitch = open + track.capo + note.fret
        if (note.kind == NoteKind.DEAD) {
            held.remove(key)
            notes += Ringing(start, min(duration, DEAD_MS), pitch, note, position, Muting.DEAD, track.sound)
            return
        }
        // Only the beat right before joins this one: a rest between them is a string let go.
        val before = ringing?.takeIf { abs(it.startMs + it.durationMs - start) < ADJACENT_MS }
        when (before?.join) {
            Join.HAMMER -> before.moveTo(pitch, note, duration, glide = HAMMER_MS, isAfter = true)
            Join.LEGATO -> before.moveTo(pitch, note, duration, glide = SLIDE_MS, isAfter = false)
            else -> {
                if (before?.join == Join.SHIFT) before.slideAway(pitch)
                val muting = if (note.effects.palmMute) Muting.PALM else Muting.NONE
                notes += Ringing(start, duration, pitch, note, position, muting, track.sound).also {
                    it.shape(note, duration)
                    held[key] = it
                }
            }
        }
    }

    fun played(): List<PlayedNote> = notes.sortedBy { it.startMs }.map { it.played() }

    private enum class Join { HAMMER, LEGATO, SHIFT }

    private class Ringing(
        val startMs: Double,
        var durationMs: Double,
        val pitch: Int,
        note: Note,
        val position: Int,
        val muting: Muting,
        val sound: TrackSound,
    ) {
        private val string = note.string
        private val gain = when {
            note.effects.heavyAccent -> HEAVY_ACCENT_GAIN
            note.effects.accent -> ACCENT_GAIN
            note.effects.ghost -> GHOST_GAIN
            else -> 1f
        }
        private val slides = ArrayList<PitchPoint>()
        private val vibratos = ArrayList<TimeSpan>()
        private var letRing = note.effects.letRing

        /** The semitones over [pitch] the string is at where what is written of it ends. */
        private var offset = 0.0

        /** What the note written last on the string does with the next one. */
        var join = joinOf(note)
            private set

        /** What the note it is struck with does within its own length. */
        fun shape(note: Note, duration: Double) {
            if (note.effects.vibrato) vibratos += TimeSpan(0.0, duration)
            note.effects.bend?.let { bend(it, duration) }
            val glide = min(SLIDE_MS, duration / 2)
            when (note.effects.slide) {
                Slide.IN_FROM_BELOW -> {
                    point(0.0, -SLIDE_REACH)
                    point(glide, 0.0)
                }
                Slide.IN_FROM_ABOVE -> {
                    point(0.0, SLIDE_REACH)
                    point(glide, 0.0)
                }
                Slide.OUT_DOWN -> {
                    point(duration - glide, offset)
                    point(duration, offset - SLIDE_REACH)
                }
                Slide.OUT_UP -> {
                    point(duration - glide, offset)
                    point(duration, offset + SLIDE_REACH)
                }
                else -> Unit
            }
        }

        /** [duration] more of the same string, as a tie writes it. */
        fun goOn(note: Note, duration: Double) {
            if (note.effects.vibrato) vibratos += TimeSpan(durationMs, durationMs + duration)
            durationMs += duration
            letRing = letRing || note.effects.letRing
            join = joinOf(note)
        }

        /** The string taken to [next] without striking it again: [isAfter] its beat starts as a finger lands, or before it as one slides. */
        fun moveTo(next: Int, note: Note, duration: Double, glide: Double, isAfter: Boolean) {
            val at = durationMs
            val reach = min(glide, if (isAfter) duration / 2 else at / 2)
            val target = (next - pitch).toDouble()
            point(if (isAfter) at else at - reach, offset)
            point(if (isAfter) at + reach else at, target)
            offset = target
            goOn(note, duration)
        }

        /** The end of the note sliding to [next], which is then struck on its own. */
        fun slideAway(next: Int) {
            val target = (next - pitch).toDouble()
            point(durationMs - min(SLIDE_MS, durationMs / 2), offset)
            point(durationMs, target)
            offset = target
        }

        private fun bend(bend: Bend, duration: Double) {
            // A height is in quarters of a tone, and a position in twelfths of the note.
            bend.points.forEach { point(duration * it.position / BEND_LENGTH, it.height / 2.0) }
            offset = bend.points.lastOrNull()?.let { it.height / 2.0 } ?: offset
        }

        /** Points are kept in time order, which a note shorter than a glide would otherwise break. */
        private fun point(ms: Double, semitones: Double) {
            slides += PitchPoint(maxOf(ms, slides.lastOrNull()?.ms ?: 0.0), semitones)
        }

        fun played() = PlayedNote(
            startMs = startMs,
            durationMs = if (letRing) durationMs + LET_RING_MS else durationMs,
            pitch = pitch,
            string = string,
            position = position,
            gain = gain,
            muting = muting,
            slides = slides.toList(),
            vibratos = vibratos.toList(),
            sound = sound,
        )

        private fun joinOf(note: Note) = when {
            note.effects.hammer -> Join.HAMMER
            note.effects.slide == Slide.LEGATO -> Join.LEGATO
            note.effects.slide == Slide.SHIFT -> Join.SHIFT
            else -> null
        }
    }

    private companion object {
        const val ADJACENT_MS = 1.0
        const val DEAD_MS = 80.0
        const val HAMMER_MS = 8.0
        const val SLIDE_MS = 120.0
        const val SLIDE_REACH = 4.0
        const val LET_RING_MS = 2000.0
        const val BEND_LENGTH = 12.0
        const val GHOST_GAIN = 0.5f
        const val ACCENT_GAIN = 1.4f
        const val HEAVY_ACCENT_GAIN = 1.8f
    }
}
