/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.writer

import com.pandulapeter.campfire.guitarpro.model.Track

internal class TrackWriter(private val sink: ByteSink) {

    /** @param index where the track is among the others, from 0, which decides the channels of the mixer it plays on. */
    fun track(track: Track, index: Int) {
        if (index == 0) sink.zeros(1)
        var flags = VISIBLE
        if (track.isPercussion) flags = flags or PERCUSSION
        sink.u8(flags)
        sink.byteSizeString(track.name, NAME_ROOM)
        sink.i32(track.strings.size)
        // The tuning of seven strings is always written, whatever the instrument has.
        repeat(MAX_STRINGS) { sink.i32(track.strings.getOrElse(it) { 0 }) }
        sink.i32(1) // The port.
        val channel = if (track.isPercussion) PERCUSSION_CHANNEL else channelOf(index)
        sink.i32(channel)
        sink.i32(if (track.isPercussion) channel else channel + 1) // The channel of the effects.
        sink.i32(FRET_COUNT)
        sink.i32(track.capo)
        sink.i32(COLOR)
        sink.i16(SHOWS_TABLATURE_NOTATION_AND_DIAGRAMS)
        sink.zeros(3) // No accentuation of its own, the first bank and no humanizing.
        val transposition = if (track.strings.last() < LOW_STRING) 12 else 0
        sink.i32(transposition)
        sink.i32(transposition)
        sink.i32(100)
        sink.zeros(12)
        soundEngine()
    }

    /** No instrument of the sound engine, with its flat equalizer and no effect. */
    private fun soundEngine() {
        repeat(4) { sink.i32(-1) }
        sink.zeros(4)
        sink.intByteSizeString("")
        sink.intByteSizeString("")
    }

    companion object {
        /** Two channels for each track, counted from 1, leaving the drums theirs; this is the first of the two. */
        fun channelOf(index: Int): Int {
            val first = index * 2
            return (if (first + 1 >= PERCUSSION_CHANNEL - 1) first + 2 else first) + 1
        }

        private const val VISIBLE = 0x08
        private const val PERCUSSION = 0x01
        private const val NAME_ROOM = 40
        private const val MAX_STRINGS = 7
        private const val PERCUSSION_CHANNEL = 10
        private const val FRET_COUNT = 24
        private const val COLOR = 0x0000FF
        private const val SHOWS_TABLATURE_NOTATION_AND_DIAGRAMS = 0x43
        private const val LOW_STRING = 35
    }
}
