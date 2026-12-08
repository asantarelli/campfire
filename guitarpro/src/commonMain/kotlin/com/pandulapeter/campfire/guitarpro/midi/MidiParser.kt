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

import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS
import com.pandulapeter.campfire.guitarpro.reader.GuitarProException
import kotlin.math.roundToInt

/** Takes a Standard MIDI File of format 0 or 1 apart. Times in frames of film (SMPTE) are not a score's and are refused. */
internal class MidiParser(private val bytes: ByteArray) {

    private var at = 0
    private var division = QUARTER_TICKS
    private var title = ""
    private var noteCount = 0
    private val parts = ArrayList<Part>()
    private val tempos = HashMap<Int, Int>()
    private val signatures = HashMap<Int, Pair<Int, Int>>()
    private val keys = HashMap<Int, Int>()
    private val markers = HashMap<Int, String>()

    /** The instrument of each channel, which a file may set in another track than the one its notes are in. */
    private val programs = HashMap<Int, Int>()
    private val chorus = HashSet<Int>()
    private val tremolo = HashSet<Int>()

    private class Part(val channel: Int) {
        var name = ""
        var program: Int? = null
        val notes = ArrayList<MidiNote>()
        val sounding = HashMap<Int, MidiNote>()
    }

    fun parse(): MidiSong {
        if (text(4) != "MThd") throw GuitarProException(GuitarProException.Reason.NOT_GUITAR_PRO)
        val headerLength = number(4)
        val headerEnd = at + headerLength
        val format = number(2)
        number(2)
        division = number(2)
        if (format > 1 || division and 0x8000 != 0) throw GuitarProException(GuitarProException.Reason.UNSUPPORTED_VERSION)
        if (division == 0 || headerLength < 6) throw GuitarProException(GuitarProException.Reason.CORRUPT)
        at = headerEnd
        var track = 0
        while (at + 8 <= bytes.size) {
            val kind = text(4)
            val length = number(4)
            if (length < 0) throw GuitarProException(GuitarProException.Reason.CORRUPT)
            val end = at + minOf(length, bytes.size - at)
            if (kind == "MTrk") track(track++, end)
            at = end
        }
        return MidiSong(
            title = title,
            parts = parts.map { part ->
                MidiPart(
                    name = part.name,
                    isPercussion = part.channel == PERCUSSION_CHANNEL,
                    program = part.program ?: programs[part.channel],
                    hasChorus = part.channel in chorus,
                    hasTremolo = part.channel in tremolo,
                    notes = part.notes.sortedWith(compareBy({ it.start }, { -it.key })),
                )
            },
            tempos = tempos,
            signatures = signatures,
            keys = keys,
            markers = markers,
        )
    }

    private fun track(index: Int, end: Int) {
        val own = LinkedHashMap<Int, Part>()
        var name = ""
        var time = 0L
        var status = 0
        while (at < end) {
            time += variable()
            val tick = scaled(time)
            val first = byte()
            if (first >= 0x80) status = first else at--
            when {
                status == META -> {
                    val type = byte()
                    val data = data(variable())
                    if (type == TRACK_NAME) name = decoded(data) else meta(type, data, tick)
                    status = 0
                }
                status == SYSTEM_EXCLUSIVE || status == ESCAPE -> {
                    data(variable())
                    status = 0
                }
                status >= 0x80 -> channelEvent(status, tick, own)
                else -> throw GuitarProException(GuitarProException.Reason.CORRUPT)
            }
        }
        own.values.forEach { part ->
            // A note never let go lasts a quarter.
            part.sounding.values.forEach { it.end = it.start + QUARTER_TICKS }
            part.name = if (own.size == 1) name else ""
        }
        // The name of a first track with no notes of its own, or with several instruments, is the title of the piece.
        if (title.isEmpty() && index == 0 && own.size != 1) title = name
    }

    private fun channelEvent(status: Int, tick: Int, own: MutableMap<Int, Part>) {
        val channel = status and 0x0F
        val first = byte()
        when (status and 0xF0) {
            ON, OFF -> {
                val velocity = byte()
                val part = own.getOrPut(channel) { Part(channel).also { parts += it } }
                part.sounding.remove(first)?.let { it.end = tick }
                if (status and 0xF0 == ON && velocity > 0 && tick < MAX_TICKS && noteCount < MAX_NOTES) {
                    if (part.program == null) part.program = programs[channel]
                    val note = MidiNote(start = tick, end = tick, key = first and 0x7F)
                    part.notes += note
                    part.sounding[first] = note
                    noteCount++
                }
            }
            CONTROL_CHANGE -> {
                // Most files send a little of either on every channel; only a deep one says it is the instrument's own sound.
                val value = byte()
                if (first == CHORUS_DEPTH && value >= DEEP) chorus += channel
                if (first == TREMOLO_DEPTH && value >= DEEP) tremolo += channel
            }
            PROGRAM_CHANGE -> programs[channel] = first and 0x7F
            CHANNEL_PRESSURE -> Unit
            else -> byte()
        }
    }

    private fun meta(type: Int, data: ByteArray, tick: Int) {
        fun value(index: Int) = data[index].toInt() and 0xFF
        when {
            type == TEMPO && data.size >= 3 -> {
                val micros = (value(0) shl 16) or (value(1) shl 8) or value(2)
                if (micros > 0) tempos[tick] = (MICROS_PER_MINUTE / micros).roundToInt().coerceIn(MIN_BPM, MAX_BPM)
            }
            type == TIME_SIGNATURE && data.size >= 2 && value(0) in 1..MAX_NUMERATOR && value(1) <= MAX_POWER ->
                signatures[tick] = value(0) to (1 shl value(1))
            type == KEY_SIGNATURE && data.isNotEmpty() -> keys[tick] = data[0].toInt().coerceIn(-7, 7)
            type == MARKER && data.isNotEmpty() -> markers[tick] = decoded(data)
        }
    }

    private fun scaled(time: Long): Int = (time * QUARTER_TICKS / division).coerceAtMost(MAX_TICKS.toLong()).toInt()

    /** UTF-8 where it reads as that, else one character a byte. */
    private fun decoded(data: ByteArray): String {
        val text = data.decodeToString()
        val read = if ('�' in text) data.map { (it.toInt() and 0xFF).toChar() }.joinToString("") else text
        return read.filterNot { it.isISOControl() }.trim()
    }

    private fun byte(): Int {
        if (at >= bytes.size) throw GuitarProException(GuitarProException.Reason.UNEXPECTED_END)
        return bytes[at++].toInt() and 0xFF
    }

    private fun data(length: Int): ByteArray {
        if (length < 0 || length > bytes.size - at) throw GuitarProException(GuitarProException.Reason.UNEXPECTED_END)
        return bytes.copyOfRange(at, at + length).also { at += length }
    }

    private fun text(length: Int) = data(length).decodeToString()

    private fun number(length: Int): Int {
        var value = 0
        repeat(length) { value = (value shl 8) or byte() }
        return value
    }

    private fun variable(): Int {
        var value = 0
        repeat(4) {
            val byte = byte()
            value = (value shl 7) or (byte and 0x7F)
            if (byte < 0x80) return value
        }
        throw GuitarProException(GuitarProException.Reason.CORRUPT)
    }

    private companion object {
        const val CHANNEL_PRESSURE = 0xD0
        const val DEEP = 100
        const val MICROS_PER_MINUTE = 60_000_000.0
        const val MIN_BPM = 20
        const val MAX_BPM = 500
        const val MAX_NUMERATOR = 32
        const val MAX_POWER = 5

        /** Two thousand measures of four quarters, past which a file is not a song. */
        const val MAX_TICKS = 2000 * 4 * QUARTER_TICKS
        const val MAX_NOTES = 100_000
    }
}
