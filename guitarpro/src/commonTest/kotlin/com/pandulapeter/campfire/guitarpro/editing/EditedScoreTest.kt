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

import com.pandulapeter.campfire.guitarpro.layout.LayoutOptions
import com.pandulapeter.campfire.guitarpro.layout.ScoreLayouter
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.playback.PlaybackTimeline
import com.pandulapeter.campfire.guitarpro.song.ScoreSongText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EditedScoreTest {

    private val blank = ScoreEditing(NewScore.of("Guitarra", listOf(64, 59, 55, 50, 45, 40)))

    @Test
    fun `a new tuning keeps the notes on their strings and loses those of the strings it has not`() {
        val written = blank.write(3).at(EditCursor(string = 6)).write(1)
        val bass = written.retune(listOf(43, 38, 33, 28))
        assertEquals(listOf(1 to 3), bass.beat.notes.map { it.string to it.fret })
        assertEquals(4, bass.cursor.string)
        assertEquals(BeatStatus.REST, blank.at(EditCursor(string = 6)).write(1).retune(listOf(43, 38, 33, 28)).beat.status)
    }

    @Test
    fun `the capo is kept within the frets that take one`() {
        assertEquals(2, blank.capo(2).score.tracks.first().capo)
        assertEquals(12, blank.capo(40).score.tracks.first().capo)
    }

    @Test
    fun `a measure on its own plays over and over at the tempo reached there`() {
        val edited = blank.write(1).tempo(60).right().write(2)
        val loop = edited.score.measureLoop(index = 1, times = 3)
        val playback = PlaybackTimeline.build(loop, 0)
        assertEquals(3, playback.measures.size)
        assertEquals(listOf(66, 66, 66), playback.notes.map { it.pitch })
        assertEquals(12_000.0, playback.durationMs, absoluteTolerance = 0.5)
    }

    @Test
    fun `playing can start at any beat`() {
        val edited = blank.tempo(60).lasting(Duration(4)).write(1).right().write(2)
        val playback = PlaybackTimeline.build(edited.score, 0)
        assertEquals(1_000.0, playback.millisOf(index = 0, tick = edited.beat.start - edited.score.headers.first().start), absoluteTolerance = 0.5)
    }

    @Test
    fun `a tablature says where its strings are`() {
        val system = ScoreLayouter.layout(blank.score, 0, LayoutOptions(showNotation = false)).systems.first()
        assertEquals(6, system.stringYs.size)
        assertEquals(system.stringYs.sorted(), system.stringYs)
    }

    @Test
    fun `the editor marks what it wrote and writes over it keeping the other lines`() {
        val first = ScoreSongText.encode(title = "Mine", artist = "", bytes = byteArrayOf(1, 2, 3), isEditorMade = true)
        val tagged = first + "{meta: tags practice}\n"
        val next = ScoreSongText.replacingScore(tagged, title = "Ours", artist = "Us", bytes = byteArrayOf(4, 5))
        assertTrue("{meta: tags practice}" in next)
        assertFalse("Mine" in next)
        val custom = next.lines().mapNotNull { Regex("""\{meta: (\S+) (.+)\}""").matchEntire(it) }.groupBy({ it.groupValues[1] }, { it.groupValues[2] })
        assertTrue(ScoreSongText.isEditorMade(custom))
        assertContentEquals(byteArrayOf(4, 5), ScoreSongText.bytesOf(custom))
        assertEquals(next, ScoreSongText.replacingScore(next, title = "Ours", artist = "Us", bytes = byteArrayOf(4, 5)))
    }

    @Test
    fun `the figure of a written note goes on into the silence after it`() {
        val blank = ScoreEditing(NewScore.of("Guitar", listOf(64, 59, 55, 50, 45, 40))).lasting(Duration(8))
        val next = blank.write(3).right()
        assertEquals(Duration(8), next.beat.duration)
        assertEquals(Duration(8), next.write(5).right().beat.duration)
    }
}
