/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.chordpro.progression

import com.pandulapeter.campfire.chordpro.chords.ChordProChords
import com.pandulapeter.campfire.chordpro.model.ChordTuning
import com.pandulapeter.campfire.chordpro.voicings.ChordVoicings
import kotlin.math.abs

/** Which way a hand strums across the strings: down, from the string at the top of the neck, or back up. */
public enum class StrumDirection { DOWN, UP }

/** A finger of the plucking hand, by the [letter] a score names it with: thumb, index, middle and ring. */
public enum class PluckingFinger(public val letter: String) { THUMB("p"), INDEX("i"), MIDDLE("m"), RING("a") }

/**
 * A string played at [fret], sounding the MIDI note [pitch].
 *
 * @property string An index into [ChordTuning.strings].
 * @property finger The finger that plucks it, null where the whole hand strums it.
 */
public data class TabNote(
    val string: Int,
    val fret: Int,
    val pitch: Int,
    val finger: PluckingFinger? = null,
)

/**
 * Notes played together [beat] beats into a bar, ringing for [length] beats; where [stroke] says a direction they are
 * strummed, one after the other in the order of [notes].
 */
public data class TabStrike(
    val beat: Double,
    val length: Double,
    val notes: List<TabNote>,
    val stroke: StrumDirection? = null,
)

/** What a bar's tablature holds at one of its eighths. */
public data class TabColumn(val notes: List<TabNote>, val stroke: StrumDirection? = null)

/**
 * A bar of a [ProgressionRhythm] as the hands play it on a chord's shape: which strings, at which frets, with which
 * finger or in which direction. The notes are the shape's own, so what is drawn, what is written and what sounds are the
 * same; only a bass line that walks or alternates reaches for notes outside it, as near to the shape as the neck allows.
 */
public object ProgressionTab {

    /** The eighths of a bar, which every rhythm falls on. */
    public const val SLOTS: Int = ProgressionRhythm.BEATS * 2

    /**
     * One bar of [chord] played with [rhythm] on the shape [frets] (one per string of [tuning], null for a muted one), or
     * nothing for a shape that sounds no string.
     */
    public fun bar(rhythm: ProgressionRhythm, chord: ProgressionChord, frets: List<Int?>, tuning: ChordTuning): List<TabStrike> {
        val sounding = frets.mapIndexedNotNull { string, fret ->
            val open = tuning.strings.getOrNull(string)
            if (fret == null || open == null) null else TabNote(string = string, fret = fret, pitch = open + fret)
        }
        val bass = sounding.minByOrNull { it.pitch } ?: return emptyList()
        // The rest in the order the strings lie, which a re-entrant instrument's pitches do not follow.
        val others = sounding.filter { it.string != bass.string }.ifEmpty { listOf(bass) }
        val thumb = bass.copy(finger = PluckingFinger.THUMB)
        val plucked = fingered(others.takeLast(TREBLE_STRINGS))
        return when (rhythm) {
            ProgressionRhythm.STRUM -> listOf(0.0, 2.0).map { TabStrike(it, 2.0, sounding, StrumDirection.DOWN) }
            ProgressionRhythm.UP_AND_DOWN -> (0 until ProgressionRhythm.BEATS).flatMap {
                listOf(
                    TabStrike(it.toDouble(), 0.5, sounding, StrumDirection.DOWN),
                    TabStrike(it + 0.5, 0.5, others.reversed(), StrumDirection.UP),
                )
            }

            ProgressionRhythm.BOLERO -> {
                val alternate = alternateBass(chord, bass, plucked, frets, tuning)
                listOf(
                    TabStrike(0.0, 1.0, listOf(thumb)),
                    TabStrike(1.0, 0.5, plucked),
                    TabStrike(1.5, 0.5, plucked),
                    TabStrike(2.0, 1.0, listOf(alternate)),
                    TabStrike(3.0, 0.5, plucked),
                    TabStrike(3.5, 0.5, plucked),
                )
            }

            ProgressionRhythm.ARPEGGIO -> {
                val upper = others.takeLast(ARPEGGIO_STRINGS)
                val beforeFingers = (upper.size - TREBLE_STRINGS).coerceAtLeast(0)
                val climb = listOf(thumb) +
                    upper.take(beforeFingers).map { it.copy(finger = PluckingFinger.THUMB) } +
                    fingered(upper.drop(beforeFingers))
                val wave = climb + climb.reversed().drop(1).dropLast(1)
                (0 until SLOTS).map { TabStrike(it * 0.5, minOf(1.0, ProgressionRhythm.BEATS - it * 0.5), listOf(wave[it % wave.size])) }
            }

            ProgressionRhythm.BALLAD -> listOf(TabStrike(0.0, ProgressionRhythm.BEATS.toDouble(), listOf(thumb))) +
                (0 until ProgressionRhythm.BEATS).map { TabStrike(it.toDouble(), 1.0, plucked) }

            ProgressionRhythm.WALKING_BASS -> {
                val intervals = intervalsOf(chord)
                val walked = listOf(intervals.getOrElse(1) { FIFTH }, intervals.getOrElse(2) { FIFTH }).map { interval ->
                    val above = (chord.root + interval - bass.pitch).mod(OCTAVE)
                    bass.pitch + above
                } + (bass.pitch + OCTAVE - 1)
                listOf(thumb)
                    .plus(walked.map { pitch -> placed(pitch, frets, tuning)?.copy(finger = PluckingFinger.THUMB) ?: thumb })
                    .mapIndexed { beat, note -> TabStrike(beat.toDouble(), 1.0, listOf(note)) }
            }
        }
    }

    /** What each of the [SLOTS] eighths of a bar of [strikes] holds, null for one nothing new is played on. */
    public fun columns(strikes: List<TabStrike>): List<TabColumn?> = (0 until SLOTS).map { slot ->
        val here = strikes.filter { (it.beat * 2).toInt() == slot }
        if (here.isEmpty()) null else TabColumn(here.flatMap { it.notes }.distinctBy { it.string }, here.firstNotNullOfOrNull { it.stroke })
    }

    /** What is heard of [strikes]: a strum's notes a moment apart, as a hand crosses the strings, and plucked ones at once. */
    public fun sounds(strikes: List<TabStrike>): List<RhythmStrike> = strikes.flatMap { strike ->
        if (strike.stroke == null) {
            listOf(RhythmStrike(strike.beat, strike.length, strike.notes.map { it.pitch }))
        } else {
            ProgressionRhythm.rolled(strike.beat, strike.length, strike.notes.map { it.pitch })
        }
    }

    /** [notes] plucked with the index, middle and ring fingers, from the first of them on. */
    private fun fingered(notes: List<TabNote>) = notes.mapIndexed { index, note ->
        note.copy(finger = FINGERS.getOrElse(index) { PluckingFinger.RING })
    }

    private fun intervalsOf(chord: ProgressionChord) = ChordProChords.parse(chord.name())?.intervals ?: listOf(0)

    /**
     * The other bass of an alternating bass: the chord's fifth (the root where the bass is the fifth already), taken from
     * the shape where one of the strings the fingers leave free holds it, and otherwise from the nearest fret.
     */
    private fun alternateBass(
        chord: ProgressionChord,
        bass: TabNote,
        plucked: List<TabNote>,
        frets: List<Int?>,
        tuning: ChordTuning,
    ): TabNote {
        val fifth = chord.root + (intervalsOf(chord).firstOrNull { it.mod(OCTAVE) in FIFTHS } ?: FIFTH)
        val wanted = if ((fifth - bass.pitch).mod(OCTAVE) == 0) chord.root else fifth
        val taken = plucked.map { it.string }.toSet()
        val position = positionOf(frets)
        val targets = (bass.pitch - FIFTH..bass.pitch + OCTAVE).filter { it != bass.pitch && (wanted - it).mod(OCTAVE) == 0 }
        val found = targets.flatMap { pitch -> placements(pitch, tuning).filter { it.string !in taken } }
            .filter { reach(it.fret, position) <= 1 }
            .minWithOrNull(
                compareBy(
                    { reach(it.fret, position) },
                    { if (frets.getOrNull(it.string) == it.fret) 0 else 1 },
                    { abs(it.pitch - (bass.pitch + FIFTH)) },
                ),
            )
        return (found ?: bass).copy(finger = PluckingFinger.THUMB)
    }

    /** Where to play [pitch] with the hand on the shape [frets], or null for a note no string reaches. */
    private fun placed(pitch: Int, frets: List<Int?>, tuning: ChordTuning): TabNote? {
        val position = positionOf(frets)
        return placements(pitch, tuning).minWithOrNull(compareBy({ reach(it.fret, position) }, { abs(it.fret - position) }, { it.string }))
    }

    /** Every string [pitch] can be played on, the drone string of a banjo only open. */
    private fun placements(pitch: Int, tuning: ChordTuning) = tuning.strings.mapIndexedNotNull { string, open ->
        val fret = pitch - open
        val isOnNeck = fret in 0..ChordVoicings.MAX_FRET && (string != tuning.instrument.droneString || fret == 0)
        if (isOnNeck) TabNote(string = string, fret = fret, pitch = pitch) else null
    }

    /** The lowest fret the hand holding [frets] covers. */
    private fun positionOf(frets: List<Int?>) = frets.filterNotNull().filter { it > 0 }.minOrNull() ?: 1

    /** How many frets [fret] lies outside what a hand at [position] covers, an open string costing nothing. */
    private fun reach(fret: Int, position: Int) = when {
        fret == 0 || fret in position..position + HAND_SPAN -> 0
        fret < position -> position - fret
        else -> fret - position - HAND_SPAN
    }

    private val FINGERS = listOf(PluckingFinger.INDEX, PluckingFinger.MIDDLE, PluckingFinger.RING)
    private val FIFTHS = 6..8
    private const val TREBLE_STRINGS = 3
    private const val ARPEGGIO_STRINGS = 4
    private const val HAND_SPAN = 3
    private const val FIFTH = 7
    private const val OCTAVE = 12
}
