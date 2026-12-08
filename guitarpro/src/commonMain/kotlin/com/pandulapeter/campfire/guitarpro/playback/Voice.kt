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

/**
 * Something that sounds for a while: a string, a key of a piano, a drum. It rings for [sustainFrames] and is then let go over a
 * short fade, so that its end does not click.
 */
internal abstract class Voice(
    private val sustainFrames: Int,
    sampleRate: Int,
    private val gain: Float,
) {

    private val releaseFrames = (sampleRate * RELEASE_SECONDS).toInt().coerceAtLeast(1)
    private val lastFrame = sustainFrames + releaseFrames

    /** How many frames it has sounded. */
    protected var age = 0
        private set

    val isFinished: Boolean get() = age >= lastFrame

    /** Adds the next [count] frames to [out] from [offset]. */
    fun mixInto(out: FloatArray, offset: Int, count: Int) {
        for (i in 0 until minOf(count, lastFrame - age)) {
            val sound = next()
            val fade = if (age < sustainFrames) 1f else 1f - (age - sustainFrames).toFloat() / releaseFrames
            out[offset + i] += sound * fade * gain
            age++
        }
    }

    /** The sample at [age]; called once for each, in order. */
    protected abstract fun next(): Float

    private companion object {
        const val RELEASE_SECONDS = 0.04
    }
}
