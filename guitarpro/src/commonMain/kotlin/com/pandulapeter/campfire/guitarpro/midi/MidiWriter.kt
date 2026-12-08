/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.midi

import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.model.Track
import com.pandulapeter.campfire.guitarpro.playback.PlayOrder
import com.pandulapeter.campfire.guitarpro.playback.PlaybackTimeline

/**
 * A score as a Standard MIDI File: format 1 with a quarter of [QUARTER_TICKS] ticks, a first track holding the tempo, the time
 * and key signatures and the section names, and one track per track of the score with its instrument. Repeats and endings are
 * written out, as the score is played; a drum track goes on the percussion channel. What is done to a note changes how hard it is
 * struck or how long it lasts, and nothing of how its pitch moves.
 */
public object MidiWriter {

    public fun write(score: Score): ByteArray {
        val order = PlayOrder.of(score.headers)
        val starts = IntArray(order.size)
        var length = 0
        order.forEachIndexed { position, index ->
            starts[position] = length
            length += score.headers[index].length
        }
        var channel = 0
        val parts = score.tracks.map { track ->
            val own = if (track.isPercussion) {
                PERCUSSION_CHANNEL
            } else {
                val next = channel++ % (CHANNELS - 1)
                if (next >= PERCUSSION_CHANNEL) next + 1 else next
            }
            partEvents(track, own, score, order, starts)
        }
        val out = MidiBytes()
        out.text("MThd")
        out.number(6, bytes = 4)
        out.number(1, bytes = 2)
        out.number(parts.size + 1, bytes = 2)
        out.number(QUARTER_TICKS, bytes = 2)
        (listOf(conductorEvents(score, order, starts)) + parts).forEach { out.track(it, length) }
        return out.toByteArray()
    }

    /** The tempo, the signatures and the section names, which belong to the score and not to a track. */
    private fun conductorEvents(score: Score, order: List<Int>, starts: IntArray): List<MidiEvent> {
        val events = ArrayList<MidiEvent>()
        if (score.title.isNotBlank()) events += meta(0, TRACK_NAME, score.title.encodeToByteArray())
        var key = score.key
        val keys = score.headers.map { header -> (header.keyChange ?: key).also { key = it } }
        val changes = PlaybackTimeline.tempoChanges(score)
        var bpm = score.tempo.takeIf { it > 0 } ?: DEFAULT_BPM
        var writtenBpm = 0
        var writtenKey: Int? = null
        var writtenSignature: Pair<Int, Int>? = null
        fun tempo(tick: Int) {
            if (bpm == writtenBpm) return
            writtenBpm = bpm
            val micros = MICROS_PER_MINUTE / bpm.coerceAtLeast(MIN_BPM)
            events += meta(tick, TEMPO, byteArrayOf((micros shr 16).toByte(), (micros shr 8).toByte(), micros.toByte()))
        }
        order.forEachIndexed { position, index ->
            val header = score.headers[index]
            val start = starts[position]
            val signature = header.numerator to header.denominator
            if (signature != writtenSignature) {
                writtenSignature = signature
                val power = header.denominator.coerceAtLeast(1).countTrailingZeroBits()
                events += meta(start, TIME_SIGNATURE, byteArrayOf(header.numerator.toByte(), power.toByte(), 24, 8))
            }
            if (keys[index] != writtenKey) {
                writtenKey = keys[index]
                events += meta(start, KEY_SIGNATURE, byteArrayOf(keys[index].toByte(), 0))
            }
            header.marker?.takeIf { it.isNotBlank() }?.let { events += meta(start, MARKER, it.encodeToByteArray()) }
            val inMeasure = changes.getOrNull(index).orEmpty()
            if (inMeasure.firstOrNull()?.tick != 0) tempo(start)
            for (change in inMeasure) {
                bpm = change.bpm
                tempo(start + change.tick)
            }
        }
        return events
    }

    private fun partEvents(track: Track, channel: Int, score: Score, order: List<Int>, starts: IntArray): List<MidiEvent> {
        val events = ArrayList<MidiEvent>()
        events += meta(0, TRACK_NAME, track.name.encodeToByteArray())
        if (!track.isPercussion) {
            events += MidiEvent(0, SETUP, byteArrayOf((PROGRAM_CHANGE or channel).toByte(), track.sound.program.toByte()))
            // What tells twelve strings and a tremolo from the guitar they are made of.
            if (track.sound.chorus > 0) events += controller(channel, CHORUS_DEPTH)
            if (track.sound.tremolo > 0) events += controller(channel, TREMOLO_DEPTH)
        }
        for (note in soundedNotes(track, score, order, starts)) {
            events += MidiEvent(note.start, NOTE_ON, byteArrayOf((ON or channel).toByte(), note.key.toByte(), note.velocity.toByte()))
            events += MidiEvent(note.end, NOTE_OFF, byteArrayOf((OFF or channel).toByte(), note.key.toByte(), 0))
        }
        return events
    }

    private class Sounded(val start: Int, var end: Int, val key: Int, val velocity: Int)

    private fun soundedNotes(track: Track, score: Score, order: List<Int>, starts: IntArray): List<Sounded> {
        val notes = ArrayList<Sounded>()
        val held = HashMap<Pair<Int, Int>, Sounded>()
        order.forEachIndexed { position, index ->
            val header = score.headers[index]
            track.measures.getOrNull(index)?.voices?.forEachIndexed { voice, beats ->
                for (beat in beats) {
                    if (beat.status != BeatStatus.NORMAL) continue
                    val start = starts[position] + (beat.start - header.start).coerceIn(0, header.length)
                    for (note in beat.notes) {
                        val string = voice to note.string
                        if (note.kind == NoteKind.TIE) {
                            held[string]?.takeIf { it.end == start }?.let { it.end += beat.duration.ticks }
                            continue
                        }
                        val key = if (track.isPercussion) {
                            note.fret
                        } else {
                            (track.strings.getOrNull(note.string - 1) ?: continue) + track.capo + note.fret
                        }
                        val length = if (note.kind == NoteKind.DEAD) minOf(beat.duration.ticks, DEAD_TICKS) else beat.duration.ticks
                        val sounded = Sounded(start, start + length, key.coerceIn(0, 127), velocityOf(note))
                        notes += sounded
                        held[string] = sounded
                    }
                }
            }
        }
        return apart(notes)
    }

    /** One key of a channel cannot sound twice at once: a unison is one note, and a note struck again ends the one before. */
    private fun apart(notes: List<Sounded>): List<Sounded> = notes.groupBy { it.key }.values.flatMap { ofKey ->
        val sorted = ofKey.sortedWith(compareBy<Sounded> { it.start }.thenByDescending { it.end }).distinctBy { it.start }
        sorted.zipWithNext { note, next -> note.end = minOf(note.end, next.start) }
        sorted
    }

    private fun velocityOf(note: Note) = when {
        note.kind == NoteKind.DEAD -> 50
        note.effects.heavyAccent -> 127
        note.effects.accent -> 112
        note.effects.ghost -> 56
        note.effects.palmMute -> 72
        else -> 96
    }

    private fun meta(tick: Int, type: Int, data: ByteArray): MidiEvent {
        val out = MidiBytes()
        out.number(META, bytes = 1)
        out.number(type, bytes = 1)
        out.variable(data.size)
        out.write(data)
        return MidiEvent(tick, SETUP, out.toByteArray())
    }

    private fun controller(channel: Int, controller: Int) =
        MidiEvent(0, SETUP, byteArrayOf((CONTROL_CHANGE or channel).toByte(), controller.toByte(), 127))

    /** At one tick the notes that end are let go first and the ones that start are struck last. */
    private const val NOTE_OFF = 0
    private const val SETUP = 1
    private const val NOTE_ON = 2

    private const val DEFAULT_BPM = 120
    private const val MIN_BPM = 4
    private const val MICROS_PER_MINUTE = 60_000_000
    private const val DEAD_TICKS = 60
    private const val CHANNELS = 16
}
