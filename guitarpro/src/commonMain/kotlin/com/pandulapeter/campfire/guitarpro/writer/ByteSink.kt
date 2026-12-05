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

/** The bytes of a file being written, in the little-endian numbers and counted strings of Guitar Pro. */
internal class ByteSink {

    private var data = ByteArray(INITIAL_SIZE)
    private var size = 0

    fun u8(value: Int) {
        if (size == data.size) data = data.copyOf(size * 2)
        data[size++] = value.toByte()
    }

    fun boolean(value: Boolean) = u8(if (value) 1 else 0)

    fun i16(value: Int) {
        u8(value)
        u8(value shr 8)
    }

    fun i32(value: Int) {
        i16(value)
        i16(value shr 16)
    }

    fun zeros(count: Int) = repeat(count) { u8(0) }

    /** A length of one byte and then [room] bytes, the text first and zeros after it. */
    fun byteSizeString(text: String, room: Int) {
        val bytes = bytesOf(text, room.coerceAtMost(MAX_LENGTH))
        u8(bytes.size)
        bytes.forEach { u8(it.toInt()) }
        zeros(room - bytes.size)
    }

    /** A length of four bytes, and then that many bytes of text. */
    fun intSizeString(text: String) {
        val bytes = bytesOf(text, Int.MAX_VALUE)
        i32(bytes.size)
        bytes.forEach { u8(it.toInt()) }
    }

    /** A number of four bytes that is one more than the length of the text, that length in one byte, and the text. */
    fun intByteSizeString(text: String) {
        val bytes = bytesOf(text, MAX_LENGTH)
        i32(bytes.size + 1)
        u8(bytes.size)
        bytes.forEach { u8(it.toInt()) }
    }

    fun toByteArray(): ByteArray = data.copyOf(size)

    /**
     * The text in Latin-1, which Guitar Pro reads, or in UTF-8 where it holds a character Latin-1 has not; no more than [limit]
     * bytes of it, cut between two characters.
     */
    private fun bytesOf(text: String, limit: Int): ByteArray {
        val isLatin = text.all { it.code < 0x80 || it.code in 0xA0..0xFF }
        var kept = text.take(limit)
        while (true) {
            val bytes = if (isLatin) ByteArray(kept.length) { kept[it].code.toByte() } else kept.encodeToByteArray()
            if (bytes.size <= limit) return bytes
            kept = kept.dropLast(if (kept.last().isLowSurrogate()) 2 else 1)
        }
    }

    private companion object {
        const val INITIAL_SIZE = 4096
        const val MAX_LENGTH = 255
    }
}
