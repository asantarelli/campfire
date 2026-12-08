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

import com.pandulapeter.campfire.guitarpro.editing.writable
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.ChordShape
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.Slide
import com.pandulapeter.campfire.guitarpro.reader.GuitarProException
import com.pandulapeter.campfire.guitarpro.reader.GuitarProReader
import com.pandulapeter.campfire.guitarpro.song.ScoreSongText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GpifReaderTest {

    private val score = GpifReader.read(SCORE.encodeToByteArray())

    @Test
    fun `the info, the tempo and the headers of the measures are read`() {
        assertEquals("Study & more", score.title)
        assertEquals("Somebody", score.artist)
        assertEquals(100, score.tempo)
        assertEquals(-1, score.key)
        assertEquals(listOf(3 to 4, 3 to 4), score.headers.map { it.numerator to it.denominator })
        assertTrue(score.headers[0].isRepeatOpen)
        assertEquals("A Verse", score.headers[0].marker)
        assertEquals(3, score.headers[1].repeatClose)
    }

    @Test
    fun `strings are counted from the highest and beats carry their figures and effects`() {
        val track = score.tracks.single()
        assertEquals(listOf(64, 59, 55, 50, 45, 40), track.strings)
        assertEquals(2, track.capo)
        val beats = track.measures[0].voices[0]
        assertEquals(listOf(Duration(4), Duration(8, enters = 3, times = 2)), beats.map { it.duration }.take(2))
        val note = beats[0].notes.single()
        assertEquals(5 to 3, note.string to note.fret)
        assertTrue(note.effects.hammer)
        assertEquals(Slide.LEGATO, note.effects.slide)
        assertEquals("C", beats[0].chord)
        assertEquals(ChordShape(firstFret = 1, frets = listOf(0, 1, 0, 2, 3, -1)), beats[0].chordShape)
        assertEquals(BeatStatus.REST, beats[2].status)
        assertEquals(NoteKind.TIE, beats[1].notes.single().kind)
    }

    @Test
    fun `a measure marked as the one before it again repeats it, and a later tempo is set on its beat`() {
        val measures = score.tracks.single().measures
        assertEquals(measures[0].voices[0].map { it.notes }, measures[1].voices[0].map { it.notes })
        assertNull(measures[0].voices[0][0].tempo)
        assertEquals(60, measures[1].voices[0][0].tempo)
    }

    @Test
    fun `a score made elsewhere has every measure filled before the editor writes in it`() {
        // Two figures of the three quarters of each measure: a quarter and a triplet eighth.
        val writable = score.writable()
        writable.tracks.single().measures.forEachIndexed { index, measure ->
            assertEquals(2, measure.voices.size)
            val filled = measure.voices[0].sumOf { it.duration.ticks }
            assertTrue(filled <= writable.headers[index].length && filled > writable.headers[index].length - 64)
        }
        assertEquals(score.tracks.single().measures[0].voices[0].map { it.notes }, writable.tracks.single().measures[0].voices[0].take(3).map { it.notes })
    }

    @Test
    fun `a guitar pro 6 container is read through to its score`() {
        assertEquals(score, GpifReader.read(container(SCORE.encodeToByteArray())))
    }

    @Test
    fun `a song keeps such a score as a guitar pro 5 file`() {
        val text = ScoreSongText.of(SCORE.encodeToByteArray(), fallbackTitle = "study")!!
        val data = Regex("""\{meta: score-data (\S+)}""").findAll(text).map { it.groupValues[1] }.toList()
        val bytes = ScoreSongText.bytesOf(mapOf(ScoreSongText.MARKER_NAME to listOf("guitarpro"), ScoreSongText.DATA_NAME to data))!!
        assertEquals(score.headers, GuitarProReader.read(bytes).headers)
        assertTrue("{title: Study & more}" in text)
    }

    @Test
    fun `what is damaged or is not a score is refused`() {
        listOf("<GPIF><Score>", "<GPIF/>", "<!DOCTYPE x><GPIF/>", "<other/>", "BCFZ", "BCFSxxxx").forEach {
            assertFailsWith<GuitarProException>(it) { GpifReader.read(it.encodeToByteArray()) }
        }
    }

    /** An unpacked container of one file: its entry in the second sector and its bytes from the third. */
    private fun container(content: ByteArray): ByteArray {
        val sectors = (content.size + SECTOR - 1) / SECTOR
        val bytes = ByteArray(SECTOR * (2 + sectors))
        fun put(at: Int, value: Int) = repeat(4) { bytes[at + it] = (value shr (8 * it)).toByte() }
        put(SECTOR, 2)
        "score.gpif".encodeToByteArray().copyInto(bytes, SECTOR + 4)
        put(SECTOR + 0x8C, content.size)
        repeat(sectors) { put(SECTOR + 0x94 + 4 * it, 2 + it) }
        content.copyInto(bytes, 2 * SECTOR)
        return "BCFS".encodeToByteArray() + bytes
    }

    private companion object {
        const val SECTOR = 0x1000
        const val SCORE = """<?xml version="1.0" encoding="utf-8"?>
<GPIF>
  <Score><Title><![CDATA[Study & more]]></Title><Artist>Somebody</Artist></Score>
  <MasterTrack>
    <Tracks>0</Tracks>
    <Automations>
      <Automation><Type>Tempo</Type><Bar>0</Bar><Position>0</Position><Value>100 2</Value></Automation>
      <Automation><Type>Tempo</Type><Bar>1</Bar><Position>0</Position><Value>120 1</Value></Automation>
    </Automations>
  </MasterTrack>
  <Tracks>
    <Track id="0">
      <Name>Guitar</Name>
      <Staves><Staff><Properties>
        <Property name="Tuning"><Pitches>40 45 50 55 59 64</Pitches></Property>
        <Property name="CapoFret"><Fret>2</Fret></Property>
        <Property name="DiagramCollection"><Items><Item id="7" name="C">
          <Diagram stringCount="6" baseFret="0">
            <Fret string="1" fret="3"/><Fret string="2" fret="2"/><Fret string="3" fret="0"/>
            <Fret string="4" fret="1"/><Fret string="5" fret="0"/>
          </Diagram>
        </Item></Items></Property>
      </Properties></Staff></Staves>
    </Track>
  </Tracks>
  <MasterBars>
    <MasterBar>
      <Key><AccidentalCount>-1</AccidentalCount></Key><Time>3/4</Time>
      <Repeat start="true" end="false" count="0"/><Section><Letter>A</Letter><Text>Verse</Text></Section><Bars>0</Bars>
    </MasterBar>
    <MasterBar>
      <Key><AccidentalCount>-1</AccidentalCount></Key><Time>3/4</Time><Repeat start="false" end="true" count="3"/><Bars>1</Bars>
    </MasterBar>
  </MasterBars>
  <Bars>
    <Bar id="0"><Voices>0 -1 -1 -1</Voices></Bar>
    <Bar id="1"><Voices>-1 -1 -1 -1</Voices><SimileMark>Simple</SimileMark></Bar>
  </Bars>
  <Voices><Voice id="0"><Beats>0 1 2</Beats></Voice></Voices>
  <Beats>
    <Beat id="0"><Rhythm ref="0"/><Chord>7</Chord><Notes>0</Notes></Beat>
    <Beat id="1"><Rhythm ref="1"/><Notes>1</Notes></Beat>
    <Beat id="2"><Rhythm ref="0"/></Beat>
  </Beats>
  <Notes>
    <Note id="0"><Properties>
      <Property name="Fret"><Fret>3</Fret></Property><Property name="String"><String>1</String></Property>
      <Property name="HopoOrigin"><Enable/></Property><Property name="Slide"><Flags>2</Flags></Property>
    </Properties></Note>
    <Note id="1"><Tie origin="false" destination="true"/><Properties>
      <Property name="Fret"><Fret>3</Fret></Property><Property name="String"><String>1</String></Property>
    </Properties></Note>
  </Notes>
  <Rhythms>
    <Rhythm id="0"><NoteValue>Quarter</NoteValue></Rhythm>
    <Rhythm id="1"><NoteValue>Eighth</NoteValue><PrimaryTuplet num="3" den="2"/></Rhythm>
  </Rhythms>
</GPIF>"""
    }
}
