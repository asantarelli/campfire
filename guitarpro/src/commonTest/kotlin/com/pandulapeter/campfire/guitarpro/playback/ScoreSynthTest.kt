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
import kotlin.math.abs
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScoreSynthTest {

    private val rate = 48_000

    private fun playbackOf(vararg notes: PlayedNote) = ScorePlayback(
        notes = notes.toList(),
        measures = listOf(PlayedMeasure(0, 0.0, 4000.0, 120, 4, 4)),
        beats = emptyList(),
    )

    private fun note(pitch: Int, startMs: Double = 0.0, durationMs: Double = 1000.0) = PlayedNote(startMs, durationMs, pitch, 1, 0)

    private fun render(synth: ScoreSynth, frames: Int) = FloatArray(frames).also { synth.render(it, 0, frames) }

    /** The pitch heard, from the lag at which the signal best matches itself. */
    private fun frequencyOf(samples: FloatArray, from: Int): Double {
        val window = 4096
        var bestLag = 0
        var best = Double.NEGATIVE_INFINITY
        for (lag in rate / 1500..rate / 70) {
            var sum = 0.0
            for (i in from until from + window) sum += samples[i].toDouble() * samples[i + lag]
            if (sum > best) {
                best = sum
                bestLag = lag
            }
        }
        return rate.toDouble() / bestLag
    }

    @Test
    fun `a note sounds at its pitch, the high ones too`() {
        for (pitch in listOf(40, 57, 69, 81)) {
            val expected = 440.0 * 2.0.pow((pitch - 69) / 12.0)
            val heard = frequencyOf(render(ScoreSynth(playbackOf(note(pitch)), rate), 20_000), 2_000)
            assertTrue(abs(heard / expected - 1.0) < 0.02, "pitch $pitch: expected $expected, heard $heard")
        }
    }

    @Test
    fun `nothing sounds before a note starts and it starts on its frame`() {
        val samples = render(ScoreSynth(playbackOf(note(60, startMs = 100.0)), rate), 8_000)
        assertTrue(samples.take(4_800).all { it == 0f })
        assertTrue(samples.drop(4_800).any { it != 0f })
    }

    @Test
    fun `a note falls silent once its length and its short fade are over`() {
        val synth = ScoreSynth(playbackOf(note(60, durationMs = 200.0)), rate)
        val samples = render(synth, 24_000)
        assertTrue(samples.drop(11_600).all { it == 0f })
        assertTrue(samples.take(4_000).any { abs(it) > 0.1f })
    }

    @Test
    fun `the notes of a chord sound together`() {
        val one = render(ScoreSynth(playbackOf(note(52)), rate), 4_000)
        val chord = render(ScoreSynth(playbackOf(note(52), note(59), note(64)), rate), 4_000)
        assertTrue(chord.indices.any { chord[it] != one[it] })
        assertTrue(chord.all { abs(it) <= 1f })
    }

    @Test
    fun `the same score is the same samples every time and however the blocks are cut`() {
        val playback = playbackOf(note(45), note(57, startMs = 130.0), note(64, startMs = 300.0))
        val whole = render(ScoreSynth(playback, rate), 30_000)
        val synth = ScoreSynth(playback, rate)
        val pieces = FloatArray(30_000)
        var at = 0
        for (size in listOf(1, 777, 4_800, 123, 24_299)) {
            synth.render(pieces, at, size)
            at += size
        }
        assertEquals(whole.toList(), pieces.toList())
    }

    @Test
    fun `half the speed doubles the time of everything`() {
        val synth = ScoreSynth(playbackOf(note(60, startMs = 100.0)), rate, speed = 0.5)
        val samples = render(synth, 12_000)
        assertTrue(samples.take(9_600).all { it == 0f })
        assertTrue(samples.drop(9_600).any { it != 0f })
        assertEquals(2 * 4000L * rate / 1000, synth.totalFrames)
    }

    @Test
    fun `seeking skips what came before and plays what comes after`() {
        val synth = ScoreSynth(playbackOf(note(60, startMs = 0.0), note(67, startMs = 500.0)), rate)
        synth.seek(20_000)
        val samples = render(synth, 8_000)
        assertTrue(samples.take(4_000).all { it == 0f })
        assertTrue(samples.drop(4_000).any { it != 0f })
        assertEquals(28_000L, synth.position)
    }

    @Test
    fun `a click sounds on the beats only while it is switched on`() {
        val clicks = listOf(PlayedClick(0.0, true), PlayedClick(500.0, false))
        val playback = ScorePlayback(emptyList(), listOf(PlayedMeasure(0, 0.0, 1000.0, 120, 4, 4)), emptyList(), clicks)
        val silent = render(ScoreSynth(playback, rate), 36_000)
        assertTrue(silent.all { it == 0f })
        val synth = ScoreSynth(playback, rate)
        synth.isClickEnabled = true
        val heard = render(synth, 36_000)
        assertTrue(heard.take(500).any { abs(it) > 0.1f })
        assertTrue(heard.drop(2_000).take(20_000).all { it == 0f })
        assertTrue(heard.drop(24_000).take(500).any { abs(it) > 0.1f })
        assertTrue(heard.all { abs(it) <= 1f })
    }

    @Test
    fun `the synth is finished once the score is played and the strings are quiet`() {
        val synth = ScoreSynth(playbackOf(note(60, durationMs = 100.0)), rate)
        assertTrue(!synth.isFinished)
        render(synth, 4_000 * rate / 1000 + 10)
        assertTrue(synth.isFinished)
    }

    @Test
    fun `every instrument sounds a note at its pitch and no louder than the output can hold`() {
        for (sound in TrackSound.entries) {
            val samples = render(ScoreSynth(playbackOf(note(57).copy(sound = sound)), rate), 20_000)
            // Measured where a tremolo is at its loudest, since a sound that swells matches itself better periods later.
            assertEquals(220.0, frequencyOf(samples, 6_000), 4.0, sound.name)
            assertTrue(samples.all { abs(it) <= 1f }, sound.name)
        }
    }

    @Test
    fun `no two instruments are the same samples`() {
        val sounds = TrackSound.entries.map { sound -> render(ScoreSynth(playbackOf(note(52).copy(sound = sound)), rate), 12_000).toList() }
        assertEquals(sounds.size, sounds.toSet().size)
    }

    @Test
    fun `every drum is heard where it is struck`() {
        for (drum in Drum.entries) {
            val playback = ScorePlayback(emptyList(), listOf(PlayedMeasure(0, 0.0, 4000.0, 120, 4, 4)), emptyList(), hits = listOf(PlayedHit(100.0, drum)))
            val samples = render(ScoreSynth(playback, rate), 12_000)
            assertTrue(samples.take(4_800).all { it == 0f }, drum.name)
            assertTrue(samples.drop(4_800).any { abs(it) > 0.02f }, drum.name)
            assertTrue(samples.all { abs(it) <= 1f }, drum.name)
        }
    }

    @Test
    fun `a note that slides ends at the pitch it slides to`() {
        val slid = note(57).copy(slides = listOf(PitchPoint(200.0, 0.0), PitchPoint(300.0, 5.0)))
        val samples = render(ScoreSynth(playbackOf(slid), rate), rate)
        assertEquals(220.0, frequencyOf(samples, 1000), 3.0)
        assertEquals(293.7, frequencyOf(samples, rate / 2), 4.0)
    }

    @Test
    fun `a muted note dies sooner than a plain one`() {
        fun loudnessLater(muting: Muting): Double {
            val samples = render(ScoreSynth(playbackOf(note(57).copy(muting = muting)), rate), rate)
            return (rate / 2 until rate / 2 + 4096).sumOf { abs(samples[it].toDouble()) }
        }
        assertTrue(loudnessLater(Muting.PALM) < loudnessLater(Muting.NONE) / 4)
    }
}
