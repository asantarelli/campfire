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

import com.pandulapeter.campfire.guitarpro.model.TrackSound
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * Plays a [ScorePlayback] as mono samples, a block at a time, for whatever audio output a platform has. Every note is a voice of
 * its instrument ([PluckedString], [PianoKey]) and every stroke one of the kit ([DrumVoice]), started on its exact frame, so the
 * notes of a chord and the strings still ringing from the beat before all sound together. A [speed] of 0.5 plays at half the tempo; the pitch does not change with it.
 */
public class ScoreSynth(
    playback: ScorePlayback,
    private val sampleRate: Int,
    speed: Double = 1.0,
) {

    private val framesPerMs = sampleRate / 1000.0 / speed.coerceIn(MIN_SPEED, MAX_SPEED)

    /** The notes and the strokes in the order they start, each with the voices it is heard with. */
    private val strikes: List<Strike> = (
        playback.notes.mapIndexed { index, note -> Strike(frameOf(note.startMs)) { voicesOf(note, index) } } +
            playback.hits.mapIndexed { index, hit -> Strike(frameOf(hit.startMs)) { listOf(DrumVoice(hit.drum, sampleRate, index, hit.gain)) } }
        ).sortedBy { it.start }
    private val voices = ArrayList<Voice>()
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
        next = strikes.indexOfFirst { it.start >= position }.let { if (it < 0) strikes.size else it }
        nextClick = clickStarts.indexOfFirst { it > position - clickFrames }.let { if (it < 0) clickStarts.size else it }
    }

    /** Fills [count] frames of [out] from [offset] with the next of the score. */
    public fun render(out: FloatArray, offset: Int, count: Int) {
        out.fill(0f, offset, offset + count)
        var done = 0
        while (done < count) {
            val frame = position + done
            while (next < strikes.size && strikes[next].start <= frame) start(strikes[next++])
            val stop = if (next < strikes.size) minOf(count.toLong(), strikes[next].start - position).toInt() else count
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

    private fun start(strike: Strike) {
        for (voice in strike.voices()) {
            if (voices.size >= MAX_VOICES) voices.removeAt(0)
            voices += voice
        }
    }

    private fun frameOf(ms: Double) = (ms * framesPerMs).roundToLong()

    /** The voices of [note]: one, but for twelve strings, whose second is an octave up on the low courses and a little off on the rest. */
    private fun voicesOf(note: PlayedNote, index: Int): List<Voice> {
        val sustain = (note.durationMs * framesPerMs).roundToInt().coerceAtLeast(MIN_SUSTAIN_FRAMES)
        val seed = note.pitch * SEED_PRIME + index
        val frequency = A4_HERTZ * 2.0.pow((note.pitch - A4_PITCH) / 12.0)
        fun curve() = PitchCurve.of(note, sampleRate, framesPerMs)
        if (note.sound == TrackSound.PIANO) {
            return listOf(PianoKey(frequency, note.pitch, sampleRate, sustain, note.gain, note.muting, curve()))
        }
        val tone = StringTone.of(note.sound)
        fun string(hertz: Double, seed: Int) = PluckedString(hertz, sampleRate, sustain, seed, note.gain, note.muting, curve(), tone)
        if (note.sound != TrackSound.TWELVE_STRING) return listOf(string(frequency, seed))
        val pair = if (note.pitch < OCTAVE_PAIRS_UNDER) frequency * 2 else frequency
        return listOf(string(frequency, seed), string(pair * PAIR_DETUNE, seed + SEED_PRIME))
    }

    private class Strike(val start: Long, val voices: () -> List<Voice>)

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
        const val A4_PITCH = 69
        const val A4_HERTZ = 440.0

        /** The open note of the third string, under which the courses of twelve strings are in octaves. */
        const val OCTAVE_PAIRS_UNDER = 59

        /** Some seven cents: two strings of a course are never quite in tune. */
        const val PAIR_DETUNE = 1.004
        const val VOICE_GAIN = 0.35f
        const val SOFT_LIMIT = 1.5f
        const val CLICK_SECONDS = 0.04
        const val CLICK_DECAY_SECONDS = 0.008
        const val CLICK_HERTZ = 1_000.0
        const val ACCENT_HERTZ = 1_500.0
        const val CLICK_GAIN = 0.5f
    }
}
