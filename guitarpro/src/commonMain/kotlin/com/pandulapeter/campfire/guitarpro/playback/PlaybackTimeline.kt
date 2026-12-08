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
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS
import com.pandulapeter.campfire.guitarpro.model.Score

/**
 * Turns tracks of a score into notes in time. A note rings for its written length at the tempo it starts in, and what is done
 * to it ([RingingNotes]) says how it sounds; trills, grace notes and harmonics are not played.
 */
public object PlaybackTimeline {

    /**
     * @param heard the tracks that sound together; the beats a cursor stops on are those of the track at [trackIndex].
     * @param rhythm what the drum machine plays under every measure, null for none.
     */
    public fun build(
        score: Score,
        trackIndex: Int,
        heard: Collection<Int> = listOf(trackIndex),
        rhythm: DrumRhythm? = null,
    ): ScorePlayback {
        val changes = tempoChanges(score)
        val measures = ArrayList<PlayedMeasure>()
        val beats = ArrayList<PlayedBeat>()
        val clicks = ArrayList<PlayedClick>()
        val notes = RingingNotes()
        val hits = ArrayList<PlayedHit>()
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
            rhythm?.strokes(header.length)?.forEach { hits += PlayedHit(clock + timing.msAt(it.tick), it.drum, it.gain) }
            score.tracks.getOrNull(trackIndex)?.measures?.getOrNull(index)?.voices?.firstOrNull()?.forEach { beat ->
                val tick = (beat.start - header.start).coerceIn(0, header.length)
                beats += PlayedBeat(position, tick, clock + timing.msAt(tick))
            }
            for (number in heard) {
                val track = score.tracks.getOrNull(number) ?: continue
                for (voice in track.measures.getOrNull(index)?.voices.orEmpty()) {
                    for (beat in voice) {
                        if (beat.status != BeatStatus.NORMAL) continue
                        val tick = (beat.start - header.start).coerceIn(0, header.length)
                        val start = clock + timing.msAt(tick)
                        val duration = beat.duration.ticks * timing.msPerTick(tick)
                        if (track.isPercussion) {
                            beat.notes.forEach { note -> hitOf(note, start)?.let { hits += it } }
                        } else {
                            for (note in beat.notes) notes.play(number, track, note, start, duration, position)
                        }
                    }
                }
            }
            clock = measures.last().endMs
            bpm = timing.bpmAt(header.length)
        }
        return ScorePlayback(
            notes = notes.played(),
            measures = measures,
            beats = beats.sortedWith(compareBy({ it.position }, { it.tick })).distinctBy { it.position to it.tick },
            clicks = clicks,
            hits = hits.sortedBy { it.startMs },
        )
    }

    /** What a note of a drum track strikes: its fret is the General MIDI number of the drum. */
    private fun hitOf(note: Note, start: Double): PlayedHit? {
        if (note.kind == NoteKind.TIE) return null
        val gain = when {
            note.effects.accent || note.effects.heavyAccent -> ACCENT_GAIN
            note.effects.ghost -> GHOST_GAIN
            else -> 1f
        }
        return PlayedHit(start, Drum.ofMidi(note.fret), gain)
    }

    /** The tempo each measure changes to and where, from whichever track says it: the tempo belongs to the score, not to a track. */
    internal fun tempoChanges(score: Score): List<List<TempoChange>> {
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

    internal class TempoChange(val tick: Int, val bpm: Int)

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
    private const val ACCENT_GAIN = 1.4f
    private const val GHOST_GAIN = 0.5f
}
