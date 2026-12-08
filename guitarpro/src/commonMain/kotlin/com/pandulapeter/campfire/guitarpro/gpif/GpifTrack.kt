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

import com.pandulapeter.campfire.guitarpro.model.ChordShape

/**
 * A track of a `score.gpif`, as far as its beats need it: its tuning, its capo, the chords it names and, for drums, what each of its
 * articulations sounds. Guitar Pro 6 keeps the properties on the track, and 7 and 8 on its staff, of which the first is read.
 */
internal class GpifTrack(node: XmlNode) {

    val name: String = node.childText("Name")

    /** How many staves it has, each with a bar of its own in every measure. */
    val staves: Int = node.child("Staves")?.all("Staff")?.size?.coerceAtLeast(1) ?: 1

    private val properties: List<XmlNode> =
        (node.child("Staves")?.child("Staff")?.child("Properties") ?: node.child("Properties"))?.all("Property").orEmpty()

    val isPercussion: Boolean = node.child("InstrumentSet")?.childText("Type") == "drumKit" ||
        node.child("GeneralMidi")?.attributes?.get("table") == "Percussion" ||
        node.child("Instrument")?.attributes?.get("ref").orEmpty().startsWith("drm")

    /** The tuning from the lowest string, as the file counts its strings, or empty for an instrument that has none. */
    val tuning: List<Int> = if (isPercussion) emptyList() else property("Tuning")?.words("Pitches").orEmpty().mapNotNull { it.toIntOrNull() }

    /** The General MIDI program it is played with, where the file says: on its first sound since Guitar Pro 7, on itself before. */
    val program: Int? = (node.child("Sounds")?.child("Sound")?.child("MIDI") ?: node.child("GeneralMidi"))?.childText("Program")?.toIntOrNull()

    val capo: Int = property("CapoFret")?.childText("Fret")?.toIntOrNull() ?: 0

    /** The name and the diagram of every chord, by the number a beat names it with. */
    val chords: Map<String, Pair<String, ChordShape?>> = listOf("ChordCollection", "DiagramCollection")
        .flatMap { property(it)?.child("Items")?.all("Item").orEmpty() }
        .mapNotNull { item ->
            val id = item.attributes["id"] ?: return@mapNotNull null
            id to (item.attributes["name"].orEmpty() to item.child("Diagram")?.let(::shape))
        }
        .toMap()

    /** The drum each articulation of the instrument plays, in the order a note counts them. */
    val articulations: List<Int> = node.child("InstrumentSet")?.child("Elements")?.all("Element").orEmpty()
        .flatMap { it.child("Articulations")?.all("Articulation").orEmpty() }
        .map { it.childText("OutputMidiNumber").toIntOrNull() ?: 0 }

    private fun property(name: String) = properties.firstOrNull { it.attributes["name"] == name }

    private fun shape(diagram: XmlNode): ChordShape? {
        val count = diagram.attributes["stringCount"]?.toIntOrNull() ?: return null
        if (count !in 1..MAX_CHORD_STRINGS) return null
        val base = diagram.attributes["baseFret"]?.toIntOrNull() ?: 0
        val frets = IntArray(count) { -1 }
        for (fret in diagram.all("Fret")) {
            val string = fret.attributes["string"]?.toIntOrNull() ?: continue
            val value = fret.attributes["fret"]?.toIntOrNull() ?: continue
            if (string in 0 until count) frets[count - 1 - string] = if (value > 0) base + value else value
        }
        return ChordShape(firstFret = base + 1, frets = frets.toList())
    }

    private companion object {
        const val MAX_CHORD_STRINGS = 7
    }
}
