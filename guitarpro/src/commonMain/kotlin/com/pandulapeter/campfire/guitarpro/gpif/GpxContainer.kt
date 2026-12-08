/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.gpif

import com.pandulapeter.campfire.guitarpro.reader.GuitarProException

/**
 * A Guitar Pro 6 file (`.gpx`): a small file system of 4 KiB sectors, packed (`BCFZ`) or not (`BCFS`), of which only the score is of any
 * use. The packing is a bit stream that either copies bytes it has already written or brings up to three new ones.
 */
internal object GpxContainer {

    fun isGpx(bytes: ByteArray): Boolean = bytes.startsWith(PACKED) || bytes.startsWith(PLAIN)

    /** The XML of the score the container holds. */
    fun scoreXml(bytes: ByteArray): ByteArray {
        val sectors = if (bytes.startsWith(PACKED)) unpacked(bytes) else bytes
        if (!sectors.startsWith(PLAIN)) corrupt()
        val files = sectors.copyOfRange(MAGIC_LENGTH, sectors.size)
        var sector = SECTOR
        while (sector + FIRST_BLOCK_AT + 4 <= files.size) {
            if (files.int(sector) == FILE_ENTRY && files.name(sector + 4) == SCORE_NAME) return files.content(sector)
            sector += SECTOR
        }
        corrupt()
    }

    /** The bytes of the file whose entry is at [entry]: its blocks one after the other, as many bytes of them as it says it has. */
    private fun ByteArray.content(entry: Int): ByteArray {
        val length = int(entry + LENGTH_AT)
        if (length !in 0..size) corrupt()
        val content = ByteArray(length)
        var written = 0
        var at = entry + FIRST_BLOCK_AT
        while (written < length && at + 4 <= size) {
            val block = int(at)
            if (block <= 0 || block > size / SECTOR) break
            val from = block * SECTOR
            val to = minOf(from + SECTOR, size, from + length - written)
            if (to > from) {
                copyInto(content, written, from, to)
                written += to - from
            }
            at += 4
        }
        if (written < length) corrupt()
        return content
    }

    private fun unpacked(bytes: ByteArray): ByteArray {
        if (bytes.size < HEADER_LENGTH) corrupt()
        val length = bytes.int(MAGIC_LENGTH)
        if (length !in 0..MAX_UNPACKED) corrupt()
        val output = ByteArray(length)
        var written = 0
        val bits = BitReader(bytes, HEADER_LENGTH)
        // A file may end a few bytes short of the length it names, which leaves the end of its last sector empty.
        while (written < length && !bits.isAtEnd) {
            if (bits.highestFirst(1) == 1) {
                val width = bits.highestFirst(4)
                val back = bits.lowestFirst(width)
                val count = minOf(bits.lowestFirst(width), back, length - written)
                if (count > 0) {
                    if (back > written) corrupt()
                    output.copyInto(output, written, written - back, written - back + count)
                    written += count
                }
            } else {
                repeat(bits.lowestFirst(2)) {
                    val byte = bits.highestFirst(8)
                    if (written < length) output[written++] = byte.toByte()
                }
            }
        }
        return output
    }

    private class BitReader(private val bytes: ByteArray, start: Int) {
        private var position = start.toLong() * 8

        val isAtEnd get() = position >= bytes.size * 8L

        private fun bit(): Int {
            val bit = if (isAtEnd) 0 else (bytes[(position / 8).toInt()].toInt() shr (7 - (position % 8).toInt())) and 1
            position++
            return bit
        }

        fun highestFirst(count: Int): Int = (0 until count).fold(0) { value, _ -> (value shl 1) or bit() }

        fun lowestFirst(count: Int): Int = (0 until count).fold(0) { value, index -> value or (bit() shl index) }
    }

    private fun ByteArray.startsWith(magic: String) = size >= magic.length && magic.indices.all { this[it] == magic[it].code.toByte() }

    private fun ByteArray.int(at: Int): Int =
        (0 until 4).fold(0) { value, index -> value or ((this[at + index].toInt() and 0xFF) shl (8 * index)) }

    private fun ByteArray.name(at: Int): String =
        (at until at + NAME_LENGTH).takeWhile { this[it] != 0.toByte() }.map { this[it].toInt().toChar() }.joinToString("")

    private fun corrupt(): Nothing = throw GuitarProException(GuitarProException.Reason.CORRUPT)

    private const val PACKED = "BCFZ"
    private const val PLAIN = "BCFS"
    private const val SCORE_NAME = "score.gpif"
    private const val MAGIC_LENGTH = 4
    private const val HEADER_LENGTH = 8
    private const val SECTOR = 0x1000
    private const val FILE_ENTRY = 2
    private const val NAME_LENGTH = 127
    private const val LENGTH_AT = 0x8C
    private const val FIRST_BLOCK_AT = 0x94
    private const val MAX_UNPACKED = 64 shl 20
}
