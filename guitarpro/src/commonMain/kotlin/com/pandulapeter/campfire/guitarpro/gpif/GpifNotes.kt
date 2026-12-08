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

import com.pandulapeter.campfire.guitarpro.model.Bend
import com.pandulapeter.campfire.guitarpro.model.BendPoint
import com.pandulapeter.campfire.guitarpro.model.Note
import com.pandulapeter.campfire.guitarpro.model.NoteEffects
import com.pandulapeter.campfire.guitarpro.model.NoteKind
import com.pandulapeter.campfire.guitarpro.model.Slide
import kotlin.math.roundToInt

/**
 * The notes of one beat of [track] on the strings of the score. A fretted instrument says the string and the fret of each; drums and
 * instruments with no neck say only a pitch, which is set on six strings: a drum as its number on a string of its own, a pitch where a
 * guitar in standard tuning would play it, an octave up while it is under its lowest string.
 */
internal class GpifNotes(private val track: GpifTrack) {

    /** The open notes of the score's track, from the highest string. */
    val strings: List<Int> = when {
        track.isPercussion -> List(PLACED_STRINGS) { 0 }
        track.tuning.isEmpty() -> STANDARD_TUNING
        else -> track.tuning.reversed().take(MAX_STRINGS)
    }

    fun of(nodes: List<XmlNode>): List<Note> = when {
        track.isPercussion -> nodes.mapNotNull(::drum).take(PLACED_STRINGS)
            .mapIndexed { index, (fret, node) -> note(node, string = index + 1, fret = fret) }
        track.tuning.isEmpty() -> placed(nodes)
        else -> nodes.mapNotNull(::fretted).distinctBy { it.string }.sortedBy { it.string }
    }

    private fun fretted(node: XmlNode): Note? {
        val fret = node.property("Fret")?.childText("Fret")?.toIntOrNull() ?: return null
        val fromLowest = node.property("String")?.childText("String")?.toIntOrNull() ?: return null
        // A string past the seventh of the highest has no place in the score.
        val string = track.tuning.size - fromLowest
        return if (string in 1..strings.size && fret in 0..MAX_FRET) note(node, string, fret) else null
    }

    private fun drum(node: XmlNode): Pair<Int, XmlNode>? {
        val articulation = node.childText("InstrumentArticulation").toIntOrNull()
        val midi = track.articulations.getOrNull(articulation ?: -1)?.takeIf { it > 0 }
            ?: node.midi()
            ?: articulation
            ?: return null
        return midi.coerceIn(0, MAX_FRET) to node
    }

    private fun placed(nodes: List<XmlNode>): List<Note> {
        val taken = mutableSetOf<Int>()
        return nodes.mapNotNull { node -> node.midi()?.let { it to node } }
            .sortedByDescending { (midi) -> midi }
            .mapNotNull { (midi, node) ->
                var pitch = midi.coerceIn(0, 127)
                while (pitch < STANDARD_TUNING.last()) pitch += 12
                val index = STANDARD_TUNING.indices.firstOrNull { it + 1 !in taken && pitch >= STANDARD_TUNING[it] } ?: return@mapNotNull null
                taken += index + 1
                note(node, string = index + 1, fret = (pitch - STANDARD_TUNING[index]).coerceAtMost(MAX_FRET))
            }
            .sortedBy { it.string }
    }

    private fun XmlNode.midi() = property("Midi")?.childText("Number")?.toIntOrNull()

    private fun XmlNode.property(name: String) = child("Properties")?.all("Property")?.firstOrNull { it.attributes["name"] == name }

    private fun XmlNode.isOn(name: String) = property(name)?.child("Enable") != null

    private fun note(node: XmlNode, string: Int, fret: Int): Note {
        val accent = node.childText("Accent").toIntOrNull() ?: 0
        val slide = node.property("Slide")?.childText("Flags")?.toIntOrNull() ?: 0
        return Note(
            string = string,
            fret = fret,
            kind = when {
                node.child("Tie")?.attributes?.get("destination") == "true" -> NoteKind.TIE
                node.isOn("Muted") -> NoteKind.DEAD
                else -> NoteKind.NORMAL
            },
            effects = NoteEffects(
                hammer = node.isOn("HopoOrigin"),
                slide = SLIDES.firstOrNull { (bit) -> slide and bit != 0 }?.second,
                bend = if (node.isOn("Bended")) bend(node) else null,
                harmonic = node.isOn("Harmonic") || node.property("HarmonicType") != null,
                vibrato = node.child("Vibrato") != null,
                palmMute = node.isOn("PalmMuted"),
                letRing = node.child("LetRing") != null,
                ghost = node.child("AntiAccent") != null,
                accent = accent and ACCENT != 0,
                heavyAccent = accent and HEAVY_ACCENT != 0,
                trill = node.child("Trill") != null,
            ),
        )
    }

    /** A bend is written as where it starts, up to two places in its middle and where it ends, 100 being its length and a whole tone. */
    private fun bend(node: XmlNode): Bend {
        fun value(name: String) = node.property(name)?.childText("Float")?.toFloatOrNull()
        fun point(offset: Float, height: Float) = BendPoint(
            position = (offset * POSITIONS / 100f).roundToInt().coerceIn(0, POSITIONS),
            height = (height / HEIGHT_PER_QUARTER_TONE).roundToInt().coerceIn(0, MAX_HEIGHT),
        )
        val middle = value("BendMiddleValue")
        return Bend(
            listOfNotNull(
                point(value("BendOriginOffset") ?: 0f, value("BendOriginValue") ?: 0f),
                middle?.let { point(value("BendMiddleOffset1") ?: 50f, it) },
                middle?.let { point(value("BendMiddleOffset2") ?: 50f, it) },
                point(value("BendDestinationOffset") ?: 100f, value("BendDestinationValue") ?: 0f),
            ).distinct(),
        )
    }

    private companion object {
        val STANDARD_TUNING = listOf(64, 59, 55, 50, 45, 40)
        val SLIDES = listOf(
            1 to Slide.SHIFT,
            2 to Slide.LEGATO,
            4 to Slide.OUT_DOWN,
            8 to Slide.OUT_UP,
            16 to Slide.IN_FROM_BELOW,
            32 to Slide.IN_FROM_ABOVE,
        )
        const val MAX_STRINGS = 7
        const val PLACED_STRINGS = 6
        const val MAX_FRET = 99
        const val HEAVY_ACCENT = 4
        const val ACCENT = 8
        const val POSITIONS = 12
        const val HEIGHT_PER_QUARTER_TONE = 25f
        const val MAX_HEIGHT = 24
    }
}
