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
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * Plays a [ScorePlayback] as mono samples, a block at a time, for whatever audio output a platform has. Every note is a plucked
 * string ([PluckedString]) started on its exact frame, so the notes of a chord and the strings still ringing from the beat before
 * all sound together. A [speed] of 0.5 plays at half the tempo; the pitch does not change with it.
 */
public class ScoreSynth(
    playback: ScorePlayback,
    private val sampleRate: Int,
    speed: Double = 1.0,
) {

    private val notes = playback.notes
    private val framesPerMs = sampleRate / 1000.0 / speed.coerceIn(MIN_SPEED, MAX_SPEED)
    private val starts = LongArray(notes.size) { (notes[it].startMs * framesPerMs).roundToLong() }
    private val voices = ArrayList<PluckedString>()
    private var next = 0
    private val clicks = playback.clicks
    private val clickStarts = LongArray(clicks.size) { (clicks[it].startMs * framesPerMs).roundToLong() }
    private val clickFrames = (sampleRate * CLICK_SECONDS).toInt().coerceAtLeast(1)
    private var nextClick = 0

    /** Whether a metronome counts the score along with it: a click on every beat, the first of each measure higher. Can change while it plays. */
    @kotlin.concurrent.Volatile
    public var isClickEnabled: Boolean = false

    /** Where the next block starts, in frames. */
    public var position: Long = 0L
        private set

    /** The length of the score, in frames, the strings still ringing at its end not counted. */
    public val totalFrames: Long = (playback.durationMs * framesPerMs).roundToLong()

    /** Whether the score has played out and the last string has gone quiet. */
    public val isFinished: Boolean get() = position >= totalFrames && voices.isEmpty()

    /** Moves to [frame]; the notes already started are not played, and the ones still to start are. */
    public fun seek(frame: Long) {
        voices.clear()
        position = frame.coerceAtLeast(0L)
        next = starts.indexOfFirst { it >= position }.let { if (it < 0) starts.size else it }
        nextClick = clickStarts.indexOfFirst { it > position - clickFrames }.let { if (it < 0) clickStarts.size else it }
    }

    /** Fills [count] frames of [out] from [offset] with the next of the score. */
    public fun render(out: FloatArray, offset: Int, count: Int) {
        out.fill(0f, offset, offset + count)
        var done = 0
        while (done < count) {
            val frame = position + done
            while (next < starts.size && starts[next] <= frame) start(next++)
            val stop = if (next < starts.size) minOf(count.toLong(), starts[next] - position).toInt() else count
            for (voice in voices) voice.mixInto(out, offset + done, stop - done)
            voices.removeAll { it.isFinished }
            done = stop
        }
        val withClick = isClickEnabled
        for (i in offset until offset + count) out[i] = soften(out[i] * VOICE_GAIN + if (withClick) clickAt(position + (i - offset)) else 0f)
        position += count
    }

    /** The sound of the clicks that are ringing at [frame]: a short burst of a sine wave, fading at once. */
    private fun clickAt(frame: Long): Float {
        var sum = 0f
        var index = nextClick
        while (index < clickStarts.size && clickStarts[index] <= frame) {
            val age = (frame - clickStarts[index]).toInt()
            if (age < clickFrames) {
                val pitch = if (clicks[index].isAccent) ACCENT_HERTZ else CLICK_HERTZ
                sum += (sin(2.0 * PI * pitch * age / sampleRate) * exp(-age.toDouble() / (sampleRate * CLICK_DECAY_SECONDS))).toFloat() * CLICK_GAIN
            }
            index++
        }
        while (nextClick < clickStarts.size && clickStarts[nextClick] <= frame - clickFrames) nextClick++
        return sum
    }

    private fun start(index: Int) {
        val note = notes[index]
        if (voices.size >= MAX_VOICES) voices.removeAt(0)
        voices += PluckedString(
            pitch = note.pitch,
            sampleRate = sampleRate,
            sustainFrames = (note.durationMs * framesPerMs).roundToInt().coerceAtLeast(MIN_SUSTAIN_FRAMES),
            seed = note.pitch * SEED_PRIME + index,
            gain = note.gain,
            muting = note.muting,
            curve = PitchCurve.of(note, sampleRate, framesPerMs),
        )
    }

    /** Keeps a loud chord inside the range of the output without cutting its peaks off flat. */
    private fun soften(sample: Float): Float {
        val clamped = sample.coerceIn(-SOFT_LIMIT, SOFT_LIMIT)
        return clamped - clamped * clamped * clamped / (SOFT_LIMIT * SOFT_LIMIT * 3f)
    }

    private companion object {
        const val MIN_SPEED = 0.1
        const val MAX_SPEED = 4.0
        const val MAX_VOICES = 48
        const val MIN_SUSTAIN_FRAMES = 64
        const val SEED_PRIME = 7919
        const val VOICE_GAIN = 0.35f
        const val SOFT_LIMIT = 1.5f
        const val CLICK_SECONDS = 0.04
        const val CLICK_DECAY_SECONDS = 0.008
        const val CLICK_HERTZ = 1_000.0
        const val ACCENT_HERTZ = 1_500.0
        const val CLICK_GAIN = 0.5f
    }
}
