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

import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS
import com.pandulapeter.campfire.guitarpro.model.Score

/**
 * Turns tracks of a score into notes in time. Bends, slides, vibrato and the rest of the effects are not played, a dead note
 * is silent, a tied note lengthens the one it is tied to, and a note rings for its written length at the tempo it starts in.
 */
public object PlaybackTimeline {

    /** @param heard the tracks that sound together; the beats a cursor stops on are those of the track at [trackIndex]. */
    public fun build(score: Score, trackIndex: Int, heard: Collection<Int> = listOf(trackIndex)): ScorePlayback {
        val changes = tempoChanges(score)
        val measures = ArrayList<PlayedMeasure>()
        val beats = ArrayList<PlayedBeat>()
        val clicks = ArrayList<PlayedClick>()
        val notes = ArrayList<Ringing>()
        // What is ringing on each string of each track, which a tie lengthens.
        val held = HashMap<Pair<Int, Int>, Ringing>()
        var bpm = score.tempo.takeIf { it > 0 } ?: DEFAULT_BPM
        var clock = 0.0
        for ((position, index) in PlayOrder.of(score.headers).withIndex()) {
            val header = score.headers[index]
            val inMeasure = changes.getOrNull(index).orEmpty()
            val timing = MeasureTiming(bpm, inMeasure)
            measures += PlayedMeasure(index, clock, clock + timing.msAt(header.length), timing.bpmAt(0), header.numerator, header.denominator)
            val beatTicks = QUARTER_TICKS * 4 / header.denominator.coerceAtLeast(1)
            for (count in 0 until header.numerator) {
                clicks += PlayedClick(clock + timing.msAt(count * beatTicks), isAccent = count == 0)
            }
            score.tracks.getOrNull(trackIndex)?.takeIf { !it.isPercussion }?.measures?.getOrNull(index)?.voices?.firstOrNull()?.forEach { beat ->
                val tick = (beat.start - header.start).coerceIn(0, header.length)
                beats += PlayedBeat(position, tick, clock + timing.msAt(tick))
            }
            for (number in heard) {
                val track = score.tracks.getOrNull(number)?.takeIf { !it.isPercussion } ?: continue
                for (voice in track.measures.getOrNull(index)?.voices.orEmpty()) {
                    for (beat in voice) {
                        if (beat.status != BeatStatus.NORMAL) continue
                        val tick = (beat.start - header.start).coerceIn(0, header.length)
                        val start = clock + timing.msAt(tick)
                        val duration = beat.duration.ticks * timing.msPerTick(tick)
                        for (note in beat.notes) {
                            val key = number to note.string
                            val ringing = held[key]
                            when {
                                note.kind == NoteKind.DEAD -> held.remove(key)
                                note.kind == NoteKind.TIE && ringing != null -> ringing.durationMs += duration
                                else -> {
                                    val open = track.strings.getOrNull(note.string - 1) ?: continue
                                    val pitch = open + track.capo + note.fret
                                    notes += Ringing(start, duration, pitch, note.string, position).also { held[key] = it }
                                }
                            }
                        }
                    }
                }
            }
            clock = measures.last().endMs
            bpm = timing.bpmAt(header.length)
        }
        return ScorePlayback(
            notes = notes.sortedBy { it.startMs }.map { PlayedNote(it.startMs, it.durationMs, it.pitch, it.string, it.position) },
            measures = measures,
            beats = beats.sortedWith(compareBy({ it.position }, { it.tick })).distinctBy { it.position to it.tick },
            clicks = clicks,
        )
    }

    /** The tempo each measure changes to and where, from whichever track says it: the tempo belongs to the score, not to a track. */
    private fun tempoChanges(score: Score): List<List<TempoChange>> {
        val result = List(score.headers.size) { mutableListOf<TempoChange>() }
        for (track in score.tracks) {
            for ((index, measure) in track.measures.withIndex()) {
                val header = score.headers.getOrNull(index) ?: continue
                for (voice in measure.voices) {
                    for (beat in voice) {
                        val tempo = beat.tempo?.takeIf { it > 0 } ?: continue
                        result[index] += TempoChange((beat.start - header.start).coerceAtLeast(0), tempo)
                    }
                }
            }
        }
        return result.map { list -> list.sortedBy { it.tick }.distinctBy { it.tick } }
    }

    private class Ringing(val startMs: Double, var durationMs: Double, val pitch: Int, val string: Int, val position: Int)

    private class TempoChange(val tick: Int, val bpm: Int)

    /** The tempo through one measure, which starts at [startBpm] and moves to each change as the ticks reach it. */
    private class MeasureTiming(private val startBpm: Int, private val changes: List<TempoChange>) {

        fun bpmAt(tick: Int): Int = changes.lastOrNull { it.tick <= tick }?.bpm ?: startBpm

        fun msPerTick(tick: Int): Double = msPerBpm(bpmAt(tick))

        fun msAt(tick: Int): Double {
            var ms = 0.0
            var from = 0
            var bpm = startBpm
            for (change in changes) {
                if (change.tick >= tick) break
                ms += (change.tick - from) * msPerBpm(bpm)
                from = change.tick
                bpm = change.bpm
            }
            return ms + (tick - from) * msPerBpm(bpm)
        }

        private fun msPerBpm(bpm: Int) = 60_000.0 / (bpm.coerceAtLeast(1) * QUARTER_TICKS)
    }

    private const val DEFAULT_BPM = 120
}
