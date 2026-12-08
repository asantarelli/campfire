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
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.tanh
import kotlin.random.Random

/**
 * One plucked string, by the Karplus-Strong method: a burst of noise goes round a delay line as long as one period of the note,
 * and an averaging filter takes a little of the high end off each time round, so the sound darkens and fades the way a string does.
 * The line is a whole number of samples and an all-pass filter makes up the fraction, so that a high note is not out of tune.
 * The noise is seeded, so the same score sounds the same on every platform.
 *
 * A muted string starts duller and dies sooner. One whose pitch moves ([curve]) is read faster or slower than it vibrates.
 */
internal class PluckedString(
    frequency: Double,
    private val sampleRate: Int,
    sustainFrames: Int,
    seed: Int,
    gain: Float = 1f,
    muting: Muting = Muting.NONE,
    private val curve: PitchCurve? = null,
    private val tone: StringTone,
) : Voice(sustainFrames, sampleRate, gain) {

    private val delay = (sampleRate / frequency - AVERAGING_DELAY).coerceAtLeast(MIN_DELAY)
    private val length = floor(delay).toInt()
    private val tuning = ((1.0 - (delay - length)) / (1.0 + (delay - length))).toFloat()
    private val halfLife = when (muting) {
        Muting.NONE -> tone.halfLife
        Muting.PALM -> PALM_HALF_LIFE_SECONDS
        Muting.DEAD -> DEAD_HALF_LIFE_SECONDS
    }
    private val decay = 0.5.pow(1.0 / (frequency * halfLife)).toFloat()
    private val line = FloatArray(length)
    private var index = 0
    private var previous = 0f
    private var allPassIn = 0f
    private var allPassOut = 0f
    private var warmed = 0f

    /** The two samples of the string a moving pitch is read between, and how far from the first. */
    private var current = 0f
    private var following = 0f
    private var phase = 0.0

    init {
        val random = Random(seed)
        // The hand on a muted string takes the brightness of the pluck, and the noise kept is what is left of it.
        val kept = if (muting == Muting.NONE) tone.smoothing else maxOf(tone.smoothing, MUTED_SMOOTHING)
        var last = 0f
        for (i in line.indices) {
            // Smoothed, so that the pluck is a soft one rather than a hiss.
            last = kept * last + (1f - kept) * (random.nextFloat() * 2f - 1f)
            line[i] = last * PLUCK_GAIN
        }
        if (curve != null) {
            current = vibrate()
            following = vibrate()
        }
    }

    override fun next(): Float {
        var sound = if (curve == null) vibrate() else bent(curve)
        if (tone.warmth > 0f) {
            warmed += (sound - warmed) * (1f - tone.warmth)
            sound = warmed
        }
        if (tone.drive > 0f) sound = tanh(sound * tone.drive)
        if (tone.tremolo > 0f) sound *= 1f - tone.tremolo * (0.5f - 0.5f * cos(2.0 * PI * TREMOLO_HERTZ * age / sampleRate).toFloat())
        return sound * tone.level
    }

    /** The next sample of the string as it was struck. */
    private fun vibrate(): Float {
        val sound = line[index]
        val averaged = (sound + previous) * 0.5f * decay
        previous = sound
        val tuned = tuning * averaged + allPassIn - tuning * allPassOut
        allPassIn = averaged
        allPassOut = tuned
        line[index] = tuned
        index = if (index + 1 == length) 0 else index + 1
        return sound
    }

    /** The next sample of the string taken where [curve] has its pitch: read faster it is higher. */
    private fun bent(curve: PitchCurve): Float {
        val sound = current + (following - current) * phase.toFloat()
        phase += 2.0.pow(curve.semitonesAt(age) / 12.0)
        while (phase >= 1.0) {
            current = following
            following = vibrate()
            phase -= 1.0
        }
        return sound
    }

    private companion object {
        const val PALM_HALF_LIFE_SECONDS = 0.12
        const val DEAD_HALF_LIFE_SECONDS = 0.02
        const val MUTED_SMOOTHING = 0.7f
        const val TREMOLO_HERTZ = 6.0

        /** The half sample the averaging filter holds each trip round the line. */
        const val AVERAGING_DELAY = 0.5
        const val MIN_DELAY = 2.0
        const val PLUCK_GAIN = 0.9f
    }
}
