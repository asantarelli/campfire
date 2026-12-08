/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.guitarpro.editing

import com.pandulapeter.campfire.guitarpro.model.Beat
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.MeasureHeader
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteEffects
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.model.Track
import com.pandulapeter.campfire.guitarpro.model.TrackSound

/**
 * A score being written: the score as it stands, the track written in, where the next change goes, and what it was before each
 * one. Every change answers a new value, or this one where there is nothing to change.
 *
 * What a measure is (how many there are, their signatures) is every track's; its beats, strings and capo are the written
 * track's alone.
 *
 * **Every measure stays full**: a figure made shorter leaves rests after it, one made longer takes the place of the beats that
 * follow, and one the measure has no room for is refused. Only the first voice is written in.
 */
public data class ScoreEditing(
    val score: Score,
    val cursor: EditCursor = EditCursor(),
    val track: Int = 0,
    private val past: List<Step> = emptyList(),
    private val future: List<Step> = emptyList(),
) {

    /** The score, the cursor and the track written in as they were at one moment, which an undo goes back to. */
    public data class Step(val score: Score, val cursor: EditCursor, val track: Int)

    public val canUndo: Boolean get() = past.isNotEmpty()
    public val canRedo: Boolean get() = future.isNotEmpty()

    /** The beat the cursor is on. */
    public val beat: Beat get() = beatsOf(cursor.measure)[cursor.beat]

    private fun beatsOf(measure: Int): List<Beat> = score.tracks[track].measures[measure].voices.first()

    /** The cursor on [target], or on the nearest place the score has. */
    public fun at(target: EditCursor): ScoreEditing = copy(cursor = within(score, target, track))

    /** The track at [index] written in from now on, with the cursor on its beat that is sounding where it was. */
    public fun onTrack(index: Int): ScoreEditing {
        if (index == track || index !in score.tracks.indices) return this
        val beats = score.tracks[index].measures[cursor.measure].voices.first()
        val sounding = beats.indexOfLast { it.start <= beat.start }.coerceAtLeast(0)
        return copy(track = index, cursor = within(score, cursor.copy(beat = sounding), index))
    }

    /** A silent track strung as [strings] (MIDI notes from the first string) after the others, written in from now on. */
    public fun addTrack(name: String, strings: List<Int>): ScoreEditing {
        if (score.tracks.size >= MAX_TRACKS || strings.size !in STRING_COUNTS) return this
        val added = Track(name = name, strings = strings, capo = 0, isPercussion = false, measures = score.headers.map { silentMeasure(it.length) })
        return changeTo(score.copy(tracks = score.tracks + added), cursor.copy(beat = 0), score.tracks.size)
    }

    /** Takes the written track out; the only one of a score stays. */
    public fun removeTrack(): ScoreEditing {
        if (score.tracks.size == 1) return this
        val left = score.tracks.filterIndexed { index, _ -> index != track }
        return changeTo(score.copy(tracks = left), cursor.copy(beat = 0), track.coerceAtMost(left.lastIndex))
    }

    public fun renameTrack(name: String): ScoreEditing =
        if (name.isBlank()) this else changeTo(score.withTrack { it.copy(name = name.trim()) })

    public fun sound(sound: TrackSound): ScoreEditing = changeTo(score.withTrack { it.copy(sound = sound) })

    public fun up(): ScoreEditing = at(cursor.copy(string = cursor.string - 1))

    public fun down(): ScoreEditing = at(cursor.copy(string = cursor.string + 1))

    public fun left(): ScoreEditing = when {
        cursor.beat > 0 -> at(cursor.copy(beat = cursor.beat - 1))
        cursor.measure > 0 -> at(cursor.copy(measure = cursor.measure - 1, beat = Int.MAX_VALUE))
        else -> this
    }

    /**
     * The next beat; past the last of the score, a new measure is added, unless the last one is still silent. A longer silence
     * with nothing written after it in its measure takes the figure of the written beat left behind, so that a run of notes of one
     * figure is written without picking it again.
     */
    public fun right(): ScoreEditing {
        val moved = stepRight()
        if (moved.cursor == cursor || beat.status != BeatStatus.NORMAL) return moved
        val silence = moved.beatsOf(moved.cursor.measure).drop(moved.cursor.beat)
        val isOpen = silence.all { it.status == BeatStatus.REST && it.chord == null }
        return if (isOpen && moved.beat.duration.ticks > beat.duration.ticks) moved.lasting(beat.duration) else moved
    }

    private fun stepRight(): ScoreEditing = when {
        cursor.beat < beatsOf(cursor.measure).lastIndex -> at(cursor.copy(beat = cursor.beat + 1))
        cursor.measure < score.headers.lastIndex -> at(cursor.copy(measure = cursor.measure + 1, beat = 0))
        beatsOf(cursor.measure).any { it.status == BeatStatus.NORMAL } -> addMeasure()
        else -> this
    }

    /** Puts [fret] on the string of the cursor, played as what is there was. */
    public fun write(fret: Int): ScoreEditing {
        if (fret !in 0..MAX_FRET) return this
        return changeBeat { beat ->
            val effects = beat.notes.firstOrNull { it.string == cursor.string }?.effects ?: NoteEffects()
            val note = Note(string = cursor.string, fret = fret, kind = NoteKind.NORMAL, effects = effects)
            beat.copy(status = BeatStatus.NORMAL, notes = (beat.notes.filter { it.string != cursor.string } + note).sortedBy { it.string })
        }
    }

    /** Takes the note of the cursor's string away; a beat left with none is a rest. */
    public fun erase(): ScoreEditing = changeBeat { beat ->
        val notes = beat.notes.filter { it.string != cursor.string }
        beat.copy(status = if (notes.isEmpty()) BeatStatus.REST else beat.status, notes = notes)
    }

    public fun rest(): ScoreEditing = changeBeat { it.copy(status = BeatStatus.REST, notes = emptyList()) }

    /** @param name the chord written over the beat, none where it is blank. */
    public fun chord(name: String): ScoreEditing = changeBeat { it.copy(chord = name.trim().ifEmpty { null }, chordShape = null) }

    /** @param text the words sung or said from the beat on, none where it is blank. */
    public fun text(text: String): ScoreEditing = changeBeat { it.copy(text = text.trim().ifEmpty { null }) }

    /** A rest as long as the cursor's beat before it, with the cursor on it, and what follows moved later (`insertedRest`). */
    public fun insert(): ScoreEditing = changeTo(insertedRest(score, track, cursor))

    /** A repeat that starts at the cursor's measure, or none where one did. */
    public fun toggleRepeatOpen(): ScoreEditing = changeHeader { it.copy(isRepeatOpen = !it.isRepeatOpen) }

    /** A repeat that ends with the cursor's measure and is played [times] in all, or none under two. */
    public fun repeatClose(times: Int): ScoreEditing =
        changeHeader { it.copy(repeatClose = if (times < REPEAT_TIMES.first) -1 else times.coerceAtMost(REPEAT_TIMES.last)) }

    /** The beat as long as [duration], where the measure has room for it. */
    public fun lasting(duration: Duration): ScoreEditing {
        val beats = lasting(beatsOf(cursor.measure), cursor.beat, duration) ?: return this
        return changeTo(score.withBeats(cursor.measure, beats))
    }

    /** A silent measure after the cursor's, in its signature, with the cursor on it. */
    public fun addMeasure(): ScoreEditing = insertMeasure { silentMeasure(score.headers[cursor.measure].length) }

    /** The cursor's measure again after itself, with the cursor on the copy. */
    public fun duplicateMeasure(): ScoreEditing = insertMeasure { it.measures[cursor.measure] }

    /** Takes the cursor's measure out; the only one of a score is emptied instead. */
    public fun removeMeasure(): ScoreEditing {
        val index = cursor.measure
        if (score.headers.size == 1) {
            val silent = silentMeasure(score.headers[index].length)
            return changeTo(score.copy(tracks = score.tracks.map { it.copy(measures = listOf(silent)) }))
        }
        val changed = score.copy(
            headers = score.headers.filterIndexed { at, _ -> at != index },
            tracks = score.tracks.map { track -> track.copy(measures = track.measures.filterIndexed { at, _ -> at != index }) },
        )
        return changeTo(changed, cursor.copy(beat = 0))
    }

    /**
     * The time signature from the cursor's measure up to the next change of it. What no longer fits a measure is lost, and what a
     * longer one has room for is rest.
     */
    public fun signature(numerator: Int, denominator: Int): ScoreEditing {
        if (numerator !in 1..MAX_NUMERATOR || denominator !in DENOMINATORS) return this
        val old = score.headers[cursor.measure]
        val end = (cursor.measure + 1..score.headers.lastIndex).firstOrNull { index ->
            score.headers[index].numerator != old.numerator || score.headers[index].denominator != old.denominator
        } ?: score.headers.size
        val range = cursor.measure until end
        val headers = score.headers.mapIndexed { index, header ->
            if (index in range) header.copy(numerator = numerator, denominator = denominator) else header
        }
        val tracks = score.tracks.map { track ->
            track.copy(
                measures = track.measures.mapIndexed { index, measure ->
                    if (index in range) Measure(measure.voices.map { fitted(it, headers[index].length) }) else measure
                },
            )
        }
        return changeTo(score.copy(headers = headers, tracks = tracks))
    }

    public fun tempo(beatsPerMinute: Int): ScoreEditing = changeTo(score.copy(tempo = beatsPerMinute.coerceIn(TEMPOS)))

    /** The fret the track's capo is on, 0 for none. */
    public fun capo(fret: Int): ScoreEditing = changeTo(score.withTrack { it.copy(capo = fret.coerceIn(CAPOS)) })

    /**
     * The track strung as [strings] (MIDI notes from the first string): every note stays on its string at its fret, and those of a
     * string the new tuning has not are lost.
     */
    public fun retune(strings: List<Int>): ScoreEditing {
        if (strings.size !in STRING_COUNTS) return this
        val changed = score.withTrack { track ->
            track.copy(
                strings = strings,
                // A guitar restrung as a bass sounds as one, unless another sound was picked for it.
                sound = if (track.sound == TrackSound.of(track.strings)) TrackSound.of(strings) else track.sound,
                measures = track.measures.map { measure ->
                    Measure(
                        measure.voices.map { voice ->
                            voice.map { beat ->
                                val notes = beat.notes.filter { it.string <= strings.size }
                                if (notes.size == beat.notes.size) {
                                    beat
                                } else {
                                    beat.copy(status = if (notes.isEmpty()) BeatStatus.REST else beat.status, notes = notes)
                                }
                            }
                        },
                    )
                },
            )
        }
        return changeTo(changed)
    }

    public fun undo(): ScoreEditing {
        val step = past.lastOrNull() ?: return this
        return copy(score = step.score, cursor = step.cursor, track = step.track, past = past.dropLast(1), future = future + Step(score, cursor, track))
    }

    public fun redo(): ScoreEditing {
        val step = future.lastOrNull() ?: return this
        return copy(score = step.score, cursor = step.cursor, track = step.track, past = past + Step(score, cursor, track), future = future.dropLast(1))
    }

    /** A measure after the cursor's in every track, each holding what [measureOf] answers for it. */
    private fun insertMeasure(measureOf: (Track) -> Measure): ScoreEditing {
        val at = cursor.measure + 1
        // A copy has the signature and the key of its original, never its repeats nor its marker.
        val source = score.headers[cursor.measure]
        val header = source.copy(isRepeatOpen = false, repeatClose = -1, repeatAlternative = 0, marker = null, keyChange = null, hasDoubleBar = false)
        val changed = score.copy(
            headers = score.headers.take(at) + header + score.headers.drop(at),
            tracks = score.tracks.map { held -> held.copy(measures = held.measures.take(at) + measureOf(held) + held.measures.drop(at)) },
        )
        return changeTo(changed, cursor.copy(measure = at, beat = 0))
    }

    private fun changeHeader(change: (MeasureHeader) -> MeasureHeader): ScoreEditing =
        changeTo(score.copy(headers = score.headers.mapIndexed { index, header -> if (index == cursor.measure) change(header) else header }))

    internal fun changeBeat(change: (Beat) -> Beat): ScoreEditing {
        val beats = beatsOf(cursor.measure).mapIndexed { index, beat -> if (index == cursor.beat) change(beat) else beat }
        return changeTo(score.withBeats(cursor.measure, beats))
    }

    private fun changeTo(changed: Score, target: EditCursor = cursor, targetTrack: Int = track): ScoreEditing {
        val timed = changed.withTiesHeld(targetTrack).timed()
        if (timed == score) return this
        return copy(
            score = timed,
            cursor = within(timed, target, targetTrack),
            track = targetTrack,
            past = (past + Step(score, cursor, track)).takeLast(HISTORY_SIZE),
            future = emptyList(),
        )
    }

    private fun within(score: Score, target: EditCursor, trackIndex: Int): EditCursor {
        val measure = target.measure.coerceIn(0, score.headers.lastIndex)
        val written = score.tracks[trackIndex]
        val beats = written.measures[measure].voices.first()
        return EditCursor(measure, target.beat.coerceIn(0, beats.lastIndex), target.string.coerceIn(1, written.strings.size))
    }

    private fun Score.withBeats(measure: Int, beats: List<Beat>) = withTrack { track ->
        track.copy(
            measures = track.measures.mapIndexed { index, held -> if (index == measure) Measure(listOf(beats) + held.voices.drop(1)) else held },
        )
    }

    /** The score with the track being written changed. */
    private fun Score.withTrack(change: (Track) -> Track) =
        copy(tracks = tracks.mapIndexed { index, held -> if (index == track) change(held) else held })

    public companion object {
        public const val MAX_FRET: Int = 24
        public const val MAX_NUMERATOR: Int = 16
        public const val MAX_TRACKS: Int = 8
        public val DENOMINATORS: List<Int> = listOf(2, 4, 8, 16)
        public val TEMPOS: IntRange = 30..300
        public val CAPOS: IntRange = 0..12
        public val REPEAT_TIMES: IntRange = 2..8
        public val STRING_COUNTS: IntRange = 1..7
        private const val HISTORY_SIZE = 100
    }
}
