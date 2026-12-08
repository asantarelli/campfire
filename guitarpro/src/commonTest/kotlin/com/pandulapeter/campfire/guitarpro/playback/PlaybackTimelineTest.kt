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

import com.pandulapeter.campfire.guitarpro.model.Beat
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.MeasureHeader
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteEffects
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.Slide
import com.pandulapeter.campfire.guitarpro.model.QUARTER_TICKS
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.model.Track
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlaybackTimelineTest {

    private fun header(start: Int, open: Boolean = false, close: Int = -1, endings: Int = 0) =
        MeasureHeader(4, 4, isRepeatOpen = open, repeatClose = close, repeatAlternative = endings, start = start)

    private fun headers(vararg shape: MeasureHeader) = shape.toList()

    private fun note(string: Int = 1, fret: Int = 0, kind: NoteKind = NoteKind.NORMAL, effects: NoteEffects = NoteEffects()) =
        Note(string, fret, kind, effects)

    private fun beat(start: Int, vararg notes: Note, tempo: Int? = null, value: Int = 4) =
        Beat(start, Duration(value), if (notes.isEmpty()) BeatStatus.REST else BeatStatus.NORMAL, notes.toList(), tempo = tempo)

    /** A measure of four quarter notes on the first string; the ones in [changes] carry a tempo. */
    private fun measure(start: Int, fret: Int = 0, changes: Map<Int, Int> = emptyMap()) =
        Measure(listOf(List(4) { beat(start + it * QUARTER_TICKS, note(fret = fret), tempo = changes[it]) }))

    private fun scoreOf(headers: List<MeasureHeader>, measures: List<Measure>, tempo: Int = 120, capo: Int = 0) = Score(
        tempo = tempo,
        headers = headers,
        tracks = listOf(Track("Guitar", listOf(64, 59, 55, 50, 45, 40), capo, false, measures)),
    )

    @Test
    fun `a measure with no repeat is played once and in order`() {
        assertEquals(listOf(0, 1, 2), PlayOrder.of(headers(header(0), header(3840), header(7680))))
    }

    @Test
    fun `a repeat is played as many times as its closing measure says`() {
        val order = PlayOrder.of(headers(header(0), header(3840, open = true), header(7680, close = 3), header(11520)))
        assertEquals(listOf(0, 1, 2, 1, 2, 1, 2, 3), order)
    }

    @Test
    fun `a repeat with no opening goes back to the start`() {
        assertEquals(listOf(0, 1, 0, 1, 2), PlayOrder.of(headers(header(0), header(3840, close = 2), header(7680))))
    }

    @Test
    fun `the endings are played on their own passes`() {
        val order = PlayOrder.of(
            headers(header(0, open = true), header(3840, close = 2, endings = 1), header(7680, endings = 2), header(11520)),
        )
        assertEquals(listOf(0, 1, 0, 2, 3), order)
    }

    @Test
    fun `a damaged file cannot make the order endless`() {
        val order = PlayOrder.of(List(40) { header(it * 3840, open = true, close = 127) })
        assertTrue(order.size <= 20_000)
    }

    @Test
    fun `the notes sound at the pitch of the string, the capo and the fret`() {
        val playback = PlaybackTimeline.build(scoreOf(headers(header(0)), listOf(measure(0, fret = 3)), capo = 2), 0)
        assertEquals(64 + 2 + 3, playback.notes.first().pitch)
        assertEquals(4, playback.notes.size)
    }

    @Test
    fun `a quarter note lasts half a second at 120 beats a minute`() {
        val playback = PlaybackTimeline.build(scoreOf(headers(header(0)), listOf(measure(0))), 0)
        assertEquals(500.0, playback.notes[1].startMs, 0.001)
        assertEquals(500.0, playback.notes[0].durationMs, 0.001)
        assertEquals(2000.0, playback.durationMs, 0.001)
    }

    @Test
    fun `a tempo that changes inside a measure speeds up what follows it`() {
        val playback = PlaybackTimeline.build(scoreOf(headers(header(0)), listOf(measure(0, changes = mapOf(2 to 240)))), 0)
        assertEquals(1000.0, playback.notes[2].startMs, 0.001)
        assertEquals(1250.0, playback.notes[3].startMs, 0.001)
        assertEquals(1500.0, playback.durationMs, 0.001)
    }

    @Test
    fun `the tempo a measure changes to is kept for the measures after it`() {
        val playback = PlaybackTimeline.build(
            scoreOf(headers(header(0), header(3840)), listOf(measure(0, changes = mapOf(0 to 60)), measure(3840))),
            0,
        )
        assertEquals(4000.0, playback.measures[1].startMs, 0.001)
        assertEquals(60, playback.measures[1].bpm)
    }

    @Test
    fun `a tied note lengthens the note before it instead of sounding again`() {
        val tied = Measure(listOf(listOf(beat(0, note(fret = 5)), beat(QUARTER_TICKS, note(fret = 5, kind = NoteKind.TIE)))))
        val playback = PlaybackTimeline.build(scoreOf(headers(header(0)), listOf(tied)), 0)
        assertEquals(1, playback.notes.size)
        assertEquals(1000.0, playback.notes.single().durationMs, 0.001)
    }

    @Test
    fun `a rest is silent and a dead note is a short muted click`() {
        val played = notesOf(beat(0), beat(QUARTER_TICKS, note(kind = NoteKind.DEAD))).single()
        assertEquals(Muting.DEAD, played.muting)
        assertTrue(played.durationMs < 100.0)
    }

    @Test
    fun `a hammer-on goes on with the string it starts on instead of striking the next note`() {
        val played = notesOf(beat(0, note(fret = 5, effects = NoteEffects(hammer = true))), beat(QUARTER_TICKS, note(fret = 7))).single()
        assertEquals(1000.0, played.durationMs, 0.001)
        assertEquals(0.0, played.slides.first().semitones, 0.001)
        assertEquals(2.0, played.slides.last().semitones, 0.001)
        assertTrue(played.slides.last().ms >= 500.0)
    }

    @Test
    fun `a shift slide ends the note on the way to the next, which is struck`() {
        val notes = notesOf(beat(0, note(fret = 5, effects = NoteEffects(slide = Slide.SHIFT))), beat(QUARTER_TICKS, note(fret = 8)))
        assertEquals(listOf(69, 72), notes.map { it.pitch })
        assertEquals(500.0, notes.first().slides.last().ms, 0.001)
        assertEquals(3.0, notes.first().slides.last().semitones, 0.001)
    }

    @Test
    fun `a rest between two notes keeps the first from joining the second`() {
        val notes = notesOf(beat(0, note(effects = NoteEffects(hammer = true))), beat(QUARTER_TICKS), beat(2 * QUARTER_TICKS, note(fret = 2)))
        assertEquals(2, notes.size)
    }

    @Test
    fun `palm mute, a ghost note, an accent, let ring and vibrato change how a note sounds`() {
        fun played(effects: NoteEffects) = notesOf(beat(0, note(effects = effects))).single()
        assertEquals(Muting.PALM, played(NoteEffects(palmMute = true)).muting)
        assertTrue(played(NoteEffects(ghost = true)).gain < 1f)
        assertTrue(played(NoteEffects(accent = true)).gain > 1f)
        assertTrue(played(NoteEffects(letRing = true)).durationMs > 500.0)
        assertEquals(500.0, played(NoteEffects(vibrato = true)).vibratos.single().toMs, 0.001)
    }

    private fun notesOf(vararg beats: Beat) = PlaybackTimeline.build(scoreOf(headers(header(0)), listOf(Measure(listOf(beats.toList())))), 0).notes

    @Test
    fun `a repeated measure is played again further along in time`() {
        val playback = PlaybackTimeline.build(
            scoreOf(headers(header(0, open = true), header(3840, close = 2)), listOf(measure(0, 1), measure(3840, 2))),
            0,
        )
        assertEquals(listOf(0, 1, 0, 1), playback.measures.map { it.index })
        assertEquals(listOf(1, 1, 1, 1, 2, 2, 2, 2, 1, 1, 1, 1, 2, 2, 2, 2), playback.notes.map { it.pitch - 64 })
        assertEquals(8000.0, playback.durationMs, 0.001)
    }

    @Test
    fun `a percussion track and a missing track make no notes`() {
        val drums = scoreOf(headers(header(0)), listOf(measure(0))).let { it.copy(tracks = it.tracks.map { track -> track.copy(isPercussion = true) }) }
        assertTrue(PlaybackTimeline.build(drums, 0).notes.isEmpty())
        assertTrue(PlaybackTimeline.build(drums, 5).notes.isEmpty())
        assertEquals(2000.0, PlaybackTimeline.build(drums, 5).durationMs, 0.001)
    }

    @Test
    fun `the notes of a percussion track are strokes of the drums their frets name`() {
        val drums = scoreOf(headers(header(0)), listOf(measure(0, fret = 38)))
            .let { it.copy(tracks = it.tracks.map { track -> track.copy(isPercussion = true) }) }
        val hits = PlaybackTimeline.build(drums, 0).hits
        assertEquals(listOf(0, 500, 1000, 1500), hits.map { it.startMs.roundToInt() })
        assertTrue(hits.all { it.drum == Drum.SNARE })
    }

    @Test
    fun `the drum machine goes round under every measure at its tempo`() {
        val score = scoreOf(headers(header(0), header(3840)), listOf(measure(0, changes = mapOf(0 to 120)), measure(3840, changes = mapOf(0 to 60))))
        assertTrue(PlaybackTimeline.build(score, 0).hits.isEmpty())
        val kicks = PlaybackTimeline.build(score, 0, rhythm = DrumRhythm.POP).hits.filter { it.drum == Drum.KICK }
        assertEquals(listOf(0, 500, 1000, 1500, 2000, 3000, 4000, 5000), kicks.map { it.startMs.roundToInt() })
    }

    @Test
    fun `every rhythm of the drum machine stays inside a measure of any length`() {
        for (rhythm in DrumRhythm.entries) {
            for (length in listOf(QUARTER_TICKS * 2, QUARTER_TICKS * 3, QUARTER_TICKS * 4, QUARTER_TICKS * 7)) {
                val strokes = rhythm.strokes(length)
                assertTrue(strokes.isNotEmpty() && strokes.all { it.tick < length }, "${rhythm.name} in $length")
            }
        }
    }

    @Test
    fun `the cursor is the measure of the score being played, also when it is a repeat`() {
        val playback = PlaybackTimeline.build(
            scoreOf(headers(header(0, open = true), header(3840, close = 2)), listOf(measure(0), measure(3840))),
            0,
        )
        val cursor = checkNotNull(playback.cursorAt(5000.0))
        assertEquals(0, cursor.measure)
        assertEquals(0.5, cursor.fraction, 0.001)
    }

    @Test
    fun `the cursor in ticks follows the beats, also where the tempo changes inside the measure`() {
        val playback = PlaybackTimeline.build(scoreOf(headers(header(0)), listOf(measure(0, changes = mapOf(2 to 240)))), 0)
        // The third beat starts at 1000 ms and the fourth at 1250 ms: a quarter of a second after the third is a beat further.
        assertEquals(1920.0, checkNotNull(playback.cursorAt(1000.0)).tick, 0.001)
        assertEquals(2400.0, checkNotNull(playback.cursorAt(1125.0)).tick, 0.001)
        assertEquals(2880.0, checkNotNull(playback.cursorAt(1250.0)).tick, 0.001)
        assertEquals(480.0, checkNotNull(playback.cursorAt(250.0)).tick, 0.001)
    }

    @Test
    fun `a metronome counting the score clicks on every beat of every pass, the first of each measure accented, at the tempo of the moment`() {
        val playback = PlaybackTimeline.build(
            scoreOf(headers(header(0, open = true), header(3840, close = 2)), listOf(measure(0, changes = mapOf(2 to 240)), measure(3840))),
            0,
        )
        assertEquals(16, playback.clicks.size)
        assertEquals(listOf(true, false, false, false), playback.clicks.take(4).map { it.isAccent })
        assertEquals(listOf(0L, 500L, 1000L, 1250L), playback.clicks.take(4).map { it.startMs.roundToLong() })
        assertEquals(4, playback.clicks.count { it.isAccent })
    }

    @Test
    fun `the pass and the place in it are found from the time`() {
        val playback = PlaybackTimeline.build(scoreOf(headers(header(0), header(3840)), listOf(measure(0), measure(3840))), 0)
        assertEquals(1, playback.positionAt(2500.0))
        assertEquals(0.25, playback.fractionAt(2500.0), 0.001)
        assertEquals(0, playback.positionAt(-5.0))
        assertEquals(1, playback.positionAt(99_000.0))
    }
}
