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

import kotlin.math.PI
import kotlin.math.sin

/**
 * The pitch of a note that moves while it rings, in frames of the output: its slides and bends follow the speed the score is
 * played at, and its vibrato wavers as fast as a hand does whatever the speed.
 */
internal class PitchCurve(
    private val frames: IntArray,
    private val semitones: DoubleArray,
    private val vibratos: List<IntRange>,
    private val sampleRate: Int,
) {

    private var next = 0

    /** The semitones over the struck pitch at [frame], which must not go back from one call to the next. */
    fun semitonesAt(frame: Int): Double {
        while (next < frames.size && frames[next] <= frame) next++
        val base = when {
            frames.isEmpty() -> 0.0
            next == 0 -> semitones.first()
            next == frames.size -> semitones.last()
            else -> {
                val share = (frame - frames[next - 1]).toDouble() / (frames[next] - frames[next - 1])
                semitones[next - 1] + (semitones[next] - semitones[next - 1]) * share
            }
        }
        val wavers = vibratos.any { frame in it }
        return if (wavers) base + VIBRATO_DEPTH * sin(2.0 * PI * VIBRATO_HERTZ * frame / sampleRate) else base
    }

    companion object {
        private const val VIBRATO_DEPTH = 0.35
        private const val VIBRATO_HERTZ = 5.5

        /** The curve of [note], null for one whose pitch stays where it was struck. */
        fun of(note: PlayedNote, sampleRate: Int, framesPerMs: Double): PitchCurve? {
            if (note.slides.isEmpty() && note.vibratos.isEmpty()) return null
            return PitchCurve(
                frames = IntArray(note.slides.size) { (note.slides[it].ms * framesPerMs).toInt() },
                semitones = DoubleArray(note.slides.size) { note.slides[it].semitones },
                vibratos = note.vibratos.map { (it.fromMs * framesPerMs).toInt() until (it.toMs * framesPerMs).toInt() },
                sampleRate = sampleRate,
            )
        }
    }
}
