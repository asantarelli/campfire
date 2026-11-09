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

import kotlin.math.floor
import kotlin.math.pow
import kotlin.random.Random

/**
 * One plucked string, by the Karplus-Strong method: a burst of noise goes round a delay line as long as one period of the note,
 * and an averaging filter takes a little of the high end off each time round, so the sound darkens and fades the way a string does.
 * The line is a whole number of samples and an all-pass filter makes up the fraction, so that a high note is not out of tune.
 * The noise is seeded, so the same score sounds the same on every platform.
 */
internal class PluckedString(
    pitch: Int,
    sampleRate: Int,
    private val sustainFrames: Int,
    seed: Int,
) {

    private val frequency = 440.0 * 2.0.pow((pitch - A4_PITCH) / 12.0)
    private val delay = (sampleRate / frequency - AVERAGING_DELAY).coerceAtLeast(MIN_DELAY)
    private val length = floor(delay).toInt()
    private val tuning = ((1.0 - (delay - length)) / (1.0 + (delay - length))).toFloat()
    private val decay = 0.5.pow(1.0 / (frequency * HALF_LIFE_SECONDS)).toFloat()
    private val line = FloatArray(length)
    private val releaseFrames = (sampleRate * RELEASE_SECONDS).toInt().coerceAtLeast(1)
    private val lastFrame = sustainFrames + releaseFrames
    private var index = 0
    private var previous = 0f
    private var allPassIn = 0f
    private var allPassOut = 0f
    private var age = 0

    init {
        val random = Random(seed)
        var last = 0f
        for (i in line.indices) {
            // Smoothed, so that the pluck is a soft one rather than a hiss.
            last = 0.5f * (last + (random.nextFloat() * 2f - 1f))
            line[i] = last * PLUCK_GAIN
        }
    }

    val isFinished: Boolean get() = age >= lastFrame

    /** Adds the next [count] frames of the string to [out] from [offset]. */
    fun mixInto(out: FloatArray, offset: Int, count: Int) {
        for (i in 0 until minOf(count, lastFrame - age)) {
            val sound = line[index]
            val averaged = (sound + previous) * 0.5f * decay
            previous = sound
            val tuned = tuning * averaged + allPassIn - tuning * allPassOut
            allPassIn = averaged
            allPassOut = tuned
            line[index] = tuned
            index = if (index + 1 == length) 0 else index + 1
            // Let go of the string over a short fade so that the end of a note does not click.
            val gain = if (age < sustainFrames) 1f else 1f - (age - sustainFrames).toFloat() / releaseFrames
            out[offset + i] += sound * gain
            age++
        }
    }

    private companion object {
        const val A4_PITCH = 69
        const val HALF_LIFE_SECONDS = 1.5
        const val RELEASE_SECONDS = 0.04

        /** The half sample the averaging filter holds each trip round the line. */
        const val AVERAGING_DELAY = 0.5
        const val MIN_DELAY = 2.0
        const val PLUCK_GAIN = 0.9f
    }
}
