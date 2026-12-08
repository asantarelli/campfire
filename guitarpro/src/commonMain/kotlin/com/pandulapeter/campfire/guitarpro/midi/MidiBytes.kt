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

/** The numbers a Standard MIDI File is made of, which are big-endian, unlike those of a score. */
internal class MidiBytes {

    private var bytes = ByteArray(1024)
    private var size = 0

    fun write(data: ByteArray) {
        while (size + data.size > bytes.size) bytes = bytes.copyOf(bytes.size * 2)
        data.copyInto(bytes, size)
        size += data.size
    }

    fun text(text: String) = write(text.encodeToByteArray())

    fun number(value: Int, bytes: Int) = write(ByteArray(bytes) { (value ushr (8 * (bytes - 1 - it))).toByte() })

    /** A length or a time: seven bits a byte, the high bit saying another follows. */
    fun variable(value: Int) {
        var shift = 28
        while (shift > 0 && value ushr shift == 0) shift -= 7
        while (shift > 0) {
            write(byteArrayOf(((value ushr shift) or 0x80).toByte()))
            shift -= 7
        }
        write(byteArrayOf((value and 0x7F).toByte()))
    }

    /** A track of [events] that lasts [length] ticks, each written after how long since the one before it. */
    fun track(events: List<MidiEvent>, length: Int) {
        val body = MidiBytes()
        var tick = 0
        for (event in events.sortedWith(compareBy({ it.tick }, { it.rank }))) {
            body.variable(event.tick - tick)
            body.write(event.data)
            tick = event.tick
        }
        body.variable((length - tick).coerceAtLeast(0))
        body.write(byteArrayOf(META.toByte(), END_OF_TRACK.toByte(), 0))
        text("MTrk")
        number(body.size, bytes = 4)
        write(body.toByteArray())
    }

    fun toByteArray(): ByteArray = bytes.copyOf(size)
}

/** Something that happens [tick] ticks into a track; of those at one tick, the lower [rank] goes first. */
internal class MidiEvent(val tick: Int, val rank: Int, val data: ByteArray)

internal const val OFF = 0x80
internal const val ON = 0x90
internal const val CONTROL_CHANGE = 0xB0
internal const val PROGRAM_CHANGE = 0xC0
internal const val SYSTEM_EXCLUSIVE = 0xF0
internal const val ESCAPE = 0xF7
internal const val META = 0xFF
internal const val TRACK_NAME = 0x03
internal const val MARKER = 0x06
internal const val END_OF_TRACK = 0x2F
internal const val TEMPO = 0x51
internal const val TIME_SIGNATURE = 0x58
internal const val KEY_SIGNATURE = 0x59
internal const val TREMOLO_DEPTH = 92
internal const val CHORUS_DEPTH = 93
internal const val PERCUSSION_CHANNEL = 9
