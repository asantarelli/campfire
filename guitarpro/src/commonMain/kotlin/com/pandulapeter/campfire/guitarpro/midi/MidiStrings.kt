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

import kotlin.math.abs

/**
 * Puts the notes of a part on the strings of the instrument they fit, a note keeping its string while it is held. Of the places a
 * note can be played at, the one nearest the hand is taken; a note out of the instrument's reach is moved by octaves into it, and
 * where no string is free the one held longest is let go.
 */
internal object MidiStrings {

    private val GUITAR = listOf(64, 59, 55, 50, 45, 40)
    private val SEVEN_STRINGS = GUITAR + 35
    private val BASS = listOf(43, 38, 33, 28)
    private val FIVE_STRING_BASS = BASS + 23

    /** The open notes of the strings of a drum track, which count for nothing: a fret is the number of the drum. */
    private val DRUMS = List(6) { 0 }

    private val BASS_PROGRAMS = 32..39
    private val GUITAR_PROGRAMS = 24..31
    private const val HIGHEST_BASS_NOTE = 55
    private const val FRETS = 24

    fun tuningOf(part: MidiPart): List<Int> {
        if (part.isPercussion) return DRUMS
        val lowest = part.notes.minOfOrNull { it.key } ?: return GUITAR
        val highest = part.notes.maxOf { it.key }
        val isBass = part.program?.let { it in BASS_PROGRAMS } == true ||
            part.program?.let { it in GUITAR_PROGRAMS } != true && highest <= HIGHEST_BASS_NOTE && lowest < GUITAR.last()
        return when {
            isBass -> if (lowest in FIVE_STRING_BASS.last() until BASS.last()) FIVE_STRING_BASS else BASS
            lowest in SEVEN_STRINGS.last() until GUITAR.last() -> SEVEN_STRINGS
            else -> GUITAR
        }
    }

    /**
     * Gives every note its string and fret, and answers those that could be given one.
     *
     * @param notes in the order they start, the highest first of those that start together.
     */
    fun place(notes: List<MidiNote>, strings: List<Int>, isPercussion: Boolean): List<MidiNote> {
        val held = arrayOfNulls<MidiNote>(strings.size)
        val placed = ArrayList<MidiNote>(notes.size)
        var hand = 0
        for (note in notes) {
            if (!isPercussion) note.key = withinReach(note.key, strings)
            fun fretOn(string: Int) = if (isPercussion) note.key else note.key - strings[string]
            val reaching = strings.indices.filter { isPercussion || fretOn(it) in 0..FRETS }
            val free = reaching.filter { held[it]?.let { before -> before.end <= note.start } != false }
            val string = free.minByOrNull { if (isPercussion) it.toDouble() else cost(fretOn(it), hand) }
                ?: reaching.filter { held[it]!!.start < note.start }.minByOrNull { held[it]!!.start }?.also { held[it]!!.end = note.start }
                ?: continue
            note.string = string + 1
            note.fret = fretOn(string)
            if (!isPercussion && note.fret > 0) hand = note.fret
            held[string] = note
            placed += note
        }
        return placed.filter { it.end > it.start }
    }

    private fun cost(fret: Int, hand: Int) = if (fret == 0) 1.0 else abs(fret - hand) + fret / 8.0

    private fun withinReach(key: Int, strings: List<Int>): Int {
        var moved = key
        while (moved < strings.min()) moved += 12
        while (moved > strings.max() + FRETS) moved -= 12
        return moved
    }
}
