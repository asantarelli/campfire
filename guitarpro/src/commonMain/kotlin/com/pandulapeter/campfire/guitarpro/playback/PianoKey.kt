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
import kotlin.math.pow
import kotlin.math.sin

/**
 * A key of a piano: its fundamental and a few harmonics, the higher the softer and the shorter lived, struck at once and left to
 * fade, the low keys more slowly than the high ones.
 */
internal class PianoKey(
    private val frequency: Double,
    private val pitch: Int,
    private val sampleRate: Int,
    sustainFrames: Int,
    gain: Float,
    muting: Muting,
    private val curve: PitchCurve?,
) : Voice(sustainFrames, sampleRate, gain) {

    private val halfLife = if (muting == Muting.NONE) MIDDLE_HALF_LIFE_SECONDS * 2.0.pow((MIDDLE_C - pitch) / 24.0) else MUTED_HALF_LIFE_SECONDS
    private val count = LOUDNESS.indices.count { frequency * (it + 1) < sampleRate / 2.0 }
    private val loudness = DoubleArray(count) { LOUDNESS[it] }
    private val decays = DoubleArray(count) { 0.5.pow((it + 1) / (halfLife * sampleRate)) }
    private val attackFrames = (sampleRate * ATTACK_SECONDS).toInt().coerceAtLeast(1)
    private var turn = 0.0

    override fun next(): Float {
        var sum = 0.0
        for (harmonic in 0 until count) {
            sum += sin(turn * (harmonic + 1)) * loudness[harmonic]
            loudness[harmonic] *= decays[harmonic]
        }
        val bend = if (curve == null) 1.0 else 2.0.pow(curve.semitonesAt(age) / 12.0)
        turn += 2.0 * PI * frequency * bend / sampleRate
        val attack = if (age < attackFrames) age.toDouble() / attackFrames else 1.0
        return (sum * attack * LEVEL).toFloat()
    }

    private companion object {
        val LOUDNESS = doubleArrayOf(1.0, 0.45, 0.22, 0.12, 0.06)
        const val MIDDLE_C = 60
        const val MIDDLE_HALF_LIFE_SECONDS = 1.1
        const val MUTED_HALF_LIFE_SECONDS = 0.1
        const val ATTACK_SECONDS = 0.004
        const val LEVEL = 0.55
    }
}
