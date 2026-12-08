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

import com.pandulapeter.campfire.guitarpro.editing.silentMeasure
import com.pandulapeter.campfire.guitarpro.editing.timed
import com.pandulapeter.campfire.guitarpro.model.Beat
import com.pandulapeter.campfire.guitarpro.model.BeatStatus
import com.pandulapeter.campfire.guitarpro.model.Duration
import com.pandulapeter.campfire.guitarpro.model.Measure
import com.pandulapeter.campfire.guitarpro.model.MeasureHeader
import com.pandulapeter.campfire.guitarpro.model.Score
import com.pandulapeter.campfire.guitarpro.model.Track
import com.pandulapeter.campfire.guitarpro.model.TrackSound
import com.pandulapeter.campfire.guitarpro.reader.GuitarProException
import kotlin.math.roundToInt

/** The score of the XML under [root]: its info, the headers of its measures and the beats of every track. */
internal class GpifScore(private val root: XmlNode) {
    private val bars = byId("Bars")
    private val voices = byId("Voices")
    private val beats = byId("Beats")
    private val notes = byId("Notes")
    private val rhythms = byId("Rhythms").mapValues { duration(it.value) }
    private val masterBars = root.child("MasterBars")?.all("MasterBar").orEmpty()
    private var written = 0

    fun score(): Score {
        val tracks = tracks()
        if (masterBars.isEmpty() || tracks.isEmpty() || masterBars.size > MAX_MEASURES) corrupt()
        val keys = masterBars.map { it.child("Key")?.childText("AccidentalCount")?.toIntOrNull() ?: 0 }
        val headers = masterBars.mapIndexed { index, bar -> header(bar, keys[index].takeIf { index > 0 && it != keys[index - 1] }) }
        val tempos = tempos()
        val start = tempos.firstOrNull { it.bar == 0 && it.position == 0f }
        val info = root.child("Score")
        fun info(name: String) = info?.childText(name).orEmpty()
        // Where each track's first staff is among the bars of a measure.
        val staffAt = tracks.runningFold(0) { at, track -> at + track.staves }
        return Score(
            title = info("Title"),
            subtitle = info("SubTitle"),
            artist = info("Artist"),
            album = info("Album"),
            words = info("Words"),
            music = info("Music"),
            copyright = info("Copyright"),
            tabbedBy = info("Tabber"),
            tempo = start?.beatsPerMinute ?: DEFAULT_TEMPO,
            key = keys.first(),
            headers = headers,
            tracks = tracks.mapIndexed { index, track ->
                trackOf(track, staffAt[index], headers, tempos = if (index == 0) tempos - listOfNotNull(start).toSet() else emptyList())
            },
        ).timed()
    }

    private fun byId(list: String): Map<String, XmlNode> =
        root.child(list)?.children.orEmpty().mapNotNull { node -> node.attributes["id"]?.let { it to node } }.toMap()

    private fun tracks(): List<GpifTrack> {
        val nodes = byId("Tracks")
        val order = root.child("MasterTrack")?.words("Tracks").orEmpty()
        return order.ifEmpty { nodes.keys.toList() }.mapNotNull { nodes[it] }.take(MAX_TRACKS).map(::GpifTrack)
    }

    private fun header(bar: XmlNode, keyChange: Int?): MeasureHeader {
        val time = bar.childText("Time").split('/')
        val repeat = bar.child("Repeat")
        val section = bar.child("Section")
        return MeasureHeader(
            numerator = time.getOrNull(0)?.toIntOrNull()?.coerceIn(1, MAX_NUMERATOR) ?: 4,
            denominator = time.getOrNull(1)?.toIntOrNull()?.takeIf { it in DENOMINATORS } ?: 4,
            isRepeatOpen = repeat?.attributes?.get("start") == "true",
            repeatClose = if (repeat?.attributes?.get("end") == "true") {
                repeat.attributes["count"]?.toIntOrNull()?.coerceIn(2, MAX_REPEATS) ?: 2
            } else {
                -1
            },
            repeatAlternative = bar.words("AlternateEndings")
                .mapNotNull { it.toIntOrNull() }
                .filter { it in 1..MAX_ENDINGS }
                .fold(0) { bits, ending -> bits or (1 shl (ending - 1)) },
            marker = section
                ?.let { listOf(it.childText("Letter"), it.childText("Text")).filter(String::isNotEmpty).joinToString(" ") }
                ?.takeIf { it.isNotEmpty() },
            keyChange = keyChange,
            hasDoubleBar = bar.child("DoubleBar") != null,
        )
    }

    /** The changes of tempo, in quarters a minute: a file may count them in another figure, which it names after the number. */
    private fun tempos(): List<Tempo> = root.child("MasterTrack")?.child("Automations")?.all("Automation").orEmpty()
        .filter { it.childText("Type") == "Tempo" }
        .mapNotNull { automation ->
            val value = automation.words("Value")
            val count = value.firstOrNull()?.toFloatOrNull() ?: return@mapNotNull null
            val quarters = when (value.getOrNull(1)) {
                "1" -> 0.5f
                "3" -> 1.5f
                "4" -> 2f
                "5" -> 3f
                else -> 1f
            }
            Tempo(
                bar = automation.childText("Bar").toIntOrNull() ?: 0,
                position = automation.childText("Position").toFloatOrNull() ?: 0f,
                beatsPerMinute = (count * quarters).roundToInt().coerceIn(1, MAX_TEMPO),
            )
        }

    private fun trackOf(track: GpifTrack, staffAt: Int, headers: List<MeasureHeader>, tempos: List<Tempo>): Track {
        val reader = GpifNotes(track)
        val measures = mutableListOf<Measure>()
        masterBars.forEachIndexed { index, masterBar ->
            val bar = masterBar.words("Bars").getOrNull(staffAt)?.let { bars[it] }
            val copied = when (bar?.childText("SimileMark")) {
                "Simple" -> measures.getOrNull(index - 1)
                "FirstOfDouble", "SecondOfDouble" -> measures.getOrNull(index - 2)
                else -> null
            }
            var measure = copied ?: measureOf(bar, track, reader, headers[index].length)
            tempos.filter { it.bar == index }.forEach { measure = measure.with(it, headers[index].length) }
            // Measures name their voices and beats by number, so a small file could ask for the same ones over and over.
            written += measure.voices.sumOf { it.size }
            if (written > MAX_WRITTEN_BEATS) corrupt()
            measures += measure
        }
        return Track(
            name = track.name,
            strings = reader.strings,
            capo = track.capo.coerceIn(0, MAX_CAPO),
            isPercussion = track.isPercussion,
            measures = measures,
            sound = track.program?.let { TrackSound.ofMidi(it) } ?: TrackSound.of(reader.strings),
        )
    }

    private fun measureOf(bar: XmlNode?, track: GpifTrack, reader: GpifNotes, length: Int): Measure {
        val read = bar?.words("Voices").orEmpty()
            .mapNotNull { voices[it] }
            .map { voiceOf(it, track, reader) }
            .filter { it.isNotEmpty() }
        return if (read.isEmpty()) silentMeasure(length) else Measure(listOf(read[0], read.getOrNull(1).orEmpty()))
    }

    /** A grace note takes no time of its own: it is the fret the next note of its string is reached from. */
    private fun voiceOf(voice: XmlNode, track: GpifTrack, reader: GpifNotes): List<Beat> {
        val result = mutableListOf<Beat>()
        var graces = emptyMap<Int, Int>()
        for (id in voice.words("Beats")) {
            val beat = beats[id] ?: continue
            var played = reader.of(beat.words("Notes").mapNotNull { notes[it] })
            if (beat.child("GraceNotes") != null) {
                graces = graces + played.associate { it.string to it.fret }
                continue
            }
            if (graces.isNotEmpty()) {
                played = played.map { note -> graces[note.string]?.let { note.copy(effects = note.effects.copy(grace = it)) } ?: note }
                graces = emptyMap()
            }
            val chord = beat.child("Chord")?.text?.let { track.chords[it] }
            result += Beat(
                start = 0,
                duration = rhythms[beat.child("Rhythm")?.attributes?.get("ref")] ?: Duration(value = 4),
                status = if (played.isEmpty()) BeatStatus.REST else BeatStatus.NORMAL,
                notes = played,
                text = beat.childText("FreeText").takeIf { it.isNotEmpty() },
                chord = chord?.first,
                chordShape = chord?.second,
            )
            if (result.size > MAX_BEATS) corrupt()
        }
        return result
    }

    /** The beat a change of tempo is set on: the first that starts at or after its place in the measure. */
    private fun Measure.with(tempo: Tempo, length: Int): Measure {
        val first = voices.firstOrNull().orEmpty()
        if (first.isEmpty()) return this
        val at = tempo.position.coerceIn(0f, 1f) * length
        val starts = first.runningFold(0) { start, beat -> start + beat.duration.ticks }
        val index = first.indices.firstOrNull { starts[it] >= at - 1 } ?: first.lastIndex
        val changed = first.mapIndexed { position, beat -> if (position == index) beat.copy(tempo = tempo.beatsPerMinute) else beat }
        return copy(voices = listOf(changed) + voices.drop(1))
    }

    private fun duration(rhythm: XmlNode): Duration {
        val enters = rhythm.child("PrimaryTuplet")?.attributes?.get("num")?.toIntOrNull() ?: 1
        // The tuplets a Guitar Pro 5 file can hold; any other is read as plain figures.
        val times = when (enters) {
            3 -> 2
            5, 6, 7 -> 4
            in 9..13 -> 8
            else -> null
        }
        return Duration(
            value = NOTE_VALUES[rhythm.childText("NoteValue")] ?: 4,
            isDotted = rhythm.child("AugmentationDot") != null,
            enters = if (times == null) 1 else enters,
            times = times ?: 1,
        )
    }

    private fun corrupt(): Nothing = throw GuitarProException(GuitarProException.Reason.CORRUPT)

    private data class Tempo(val bar: Int, val position: Float, val beatsPerMinute: Int)

    private companion object {
        val NOTE_VALUES = mapOf(
            "Whole" to 1,
            "Half" to 2,
            "Quarter" to 4,
            "Eighth" to 8,
            "16th" to 16,
            "32nd" to 32,
            "64th" to 64,
            "128th" to 128,
        )
        val DENOMINATORS = listOf(1, 2, 4, 8, 16, 32, 64)
        const val MAX_MEASURES = 2_000
        const val MAX_TRACKS = 30
        const val MAX_BEATS = 256
        const val MAX_WRITTEN_BEATS = 400_000
        const val MAX_NUMERATOR = 64
        const val MAX_REPEATS = 100
        const val MAX_ENDINGS = 8
        const val MAX_TEMPO = 1_000
        const val MAX_CAPO = 24
        const val DEFAULT_TEMPO = 120
    }
}
